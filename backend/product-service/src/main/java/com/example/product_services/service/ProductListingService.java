package com.example.product_services.service;

import com.example.product_services.client.UserServiceClient;
import com.example.product_services.client.UserServiceClient.SellerSnapshot;
import com.example.product_services.dto.ProductListingDtos;
import com.example.product_services.entity.ProductEntity;
import com.example.product_services.entity.ProductListingEntity;
import com.example.product_services.mapper.ProductListingMapper;
import com.example.product_services.repository.ProductListingRepository;
import com.example.product_services.repository.ProductRepository;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class ProductListingService {
  private final ProductListingRepository listings;
  private final ProductRepository products;
  private final ProductListingMapper mapper;
  private final UserServiceClient userServiceClient;

  public ProductListingService(
      ProductListingRepository listings,
      ProductRepository products,
      ProductListingMapper mapper,
      UserServiceClient userServiceClient) {
    this.listings = listings;
    this.products = products;
    this.mapper = mapper;
    this.userServiceClient = userServiceClient;
  }

  public ProductListingDtos.Response create(ProductListingDtos.CreateRequest request) {
    // PostgreSQL remains the source of truth for catalog approval.
    ProductEntity product =
        products.findById(request.productId())
            .orElseThrow(() -> new ResponseStatusException(
                HttpStatus.NOT_FOUND, "Product not found: " + request.productId()));

    if (!"APPROVED".equals(product.getApprovalStatus())) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Only approved products can be listed by sellers");
    }

    // Seller lifecycle is owned by User Service; do not duplicate seller data locally.
    SellerSnapshot seller = userServiceClient.getSeller(request.sellerId());
    if (!"ACTIVE".equals(seller.accountStatus())
        || !"VERIFIED".equals(seller.verificationStatus())) {
      throw new ResponseStatusException(
          HttpStatus.FORBIDDEN, "Seller must be ACTIVE and VERIFIED before creating a listing");
    }

    var authentication = SecurityContextHolder.getContext().getAuthentication();
    if (!(authentication instanceof JwtAuthenticationToken jwtAuthentication)) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Authenticated user is required");
    }
    UUID callerUserId = UUID.fromString(jwtAuthentication.getToken().getSubject());
    if (!userServiceClient.isActiveSellerMember(request.sellerId(), callerUserId)) {
      throw new ResponseStatusException(
          HttpStatus.FORBIDDEN, "The authenticated user is not an active member of this seller");
    }

    if (listings.existsByProductIdAndSellerId(request.productId(), request.sellerId())) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Seller already has a listing for this product");
    }

    return mapper.toResponse(listings.save(mapper.toEntity(request)));
  }

  @Transactional(readOnly = true)
  public ProductListingDtos.Response get(UUID id) {
    return mapper.toResponse(find(id));
  }

  @Transactional(readOnly = true)
  public Page<ProductListingDtos.Response> list(Pageable pageable) {
    return listings.findAll(pageable).map(mapper::toResponse);
  }

  public ProductListingDtos.Response update(UUID id, ProductListingDtos.UpdateRequest request) {
    ProductListingEntity entity = find(id);
    if (!"DRAFT".equals(entity.getListingStatus())
        && !"REJECTED".equals(entity.getListingStatus())) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Only draft or rejected listings can be edited");
    }
    mapper.update(entity, request);
    return mapper.toResponse(listings.save(entity));
  }

  public void delete(UUID id) {
    ProductListingEntity entity = find(id);
    if (!"DRAFT".equals(entity.getListingStatus())
        && !"REJECTED".equals(entity.getListingStatus())) {
      throw new ResponseStatusException(
          HttpStatus.CONFLICT, "Only draft or rejected listings can be deleted");
    }
    listings.delete(entity);
  }

  private ProductListingEntity find(UUID id) {
    return listings.findById(id)
        .orElseThrow(() -> new ResponseStatusException(
            HttpStatus.NOT_FOUND, "Listing not found: " + id));
  }
}
