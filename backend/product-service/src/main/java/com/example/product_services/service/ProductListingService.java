package com.example.product_services.service;
import com.example.product_services.dto.ProductListingDtos;
import com.example.product_services.entity.*;
import com.example.product_services.mapper.ProductListingMapper;
import com.example.product_services.repository.*;
import java.util.UUID;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
@Service @Transactional public class ProductListingService {
 private final ProductListingRepository listings; private final ProductRepository products; private final ProductListingMapper mapper;
 public ProductListingService(ProductListingRepository l,ProductRepository p,ProductListingMapper m){listings=l;products=p;mapper=m;}
 public ProductListingDtos.Response create(ProductListingDtos.CreateRequest r){ProductEntity product=products.findById(r.productId()).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Product not found: "+r.productId()));if(!"APPROVED".equals(product.getApprovalStatus()))throw new ResponseStatusException(HttpStatus.CONFLICT,"Only approved products can be listed by sellers");if(listings.existsByProductIdAndSellerId(r.productId(),r.sellerId()))throw new ResponseStatusException(HttpStatus.CONFLICT,"Seller already has a listing for this product");return mapper.toResponse(listings.save(mapper.toEntity(r)));}
 @Transactional(readOnly=true) public ProductListingDtos.Response get(UUID id){return mapper.toResponse(find(id));}
 @Transactional(readOnly=true) public Page<ProductListingDtos.Response> list(Pageable p){return listings.findAll(p).map(mapper::toResponse);}
 public ProductListingDtos.Response update(UUID id,ProductListingDtos.UpdateRequest r){ProductListingEntity e=find(id);if(!"DRAFT".equals(e.getListingStatus())&&!"REJECTED".equals(e.getListingStatus()))throw new ResponseStatusException(HttpStatus.CONFLICT,"Only draft or rejected listings can be edited");mapper.update(e,r);return mapper.toResponse(listings.save(e));}
 public void delete(UUID id){ProductListingEntity e=find(id);if(!"DRAFT".equals(e.getListingStatus())&&!"REJECTED".equals(e.getListingStatus()))throw new ResponseStatusException(HttpStatus.CONFLICT,"Only draft or rejected listings can be deleted");listings.delete(e);}
 private ProductListingEntity find(UUID id){return listings.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Listing not found: "+id));}
}