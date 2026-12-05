package com.example.product_services.service;
import com.example.product_services.dto.ProductDtos;
import com.example.product_services.entity.ProductEntity;
import com.example.product_services.mapper.ProductMapper;
import com.example.product_services.repository.*;
import java.util.UUID;
import org.springframework.data.domain.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;
@Service @Transactional public class ProductService {
 private final ProductRepository products; private final BrandRepository brands; private final CategoryRepository categories; private final ProductMapper mapper;
 public ProductService(ProductRepository p,BrandRepository b,CategoryRepository c,ProductMapper m){products=p;brands=b;categories=c;mapper=m;}
 public ProductDtos.Response create(ProductDtos.CreateRequest r){validateReferences(r.brandId(),r.categoryId());if(products.existsBySlugIgnoreCase(r.slug().trim()))throw new ResponseStatusException(HttpStatus.CONFLICT,"Product slug already exists");return mapper.toResponse(products.save(mapper.toEntity(r)));}
 @Transactional(readOnly=true) public ProductDtos.Response get(UUID id){return mapper.toResponse(find(id));}
 @Transactional(readOnly=true) public Page<ProductDtos.Response> list(Pageable p){return products.findAll(p).map(mapper::toResponse);}
 public ProductDtos.Response update(UUID id,ProductDtos.UpdateRequest r){ProductEntity e=find(id);validateReferences(r.brandId(),r.categoryId());String slug=r.slug().trim();if(!e.getSlug().equalsIgnoreCase(slug)&&products.existsBySlugIgnoreCase(slug))throw new ResponseStatusException(HttpStatus.CONFLICT,"Product slug already exists");mapper.update(e,r);return mapper.toResponse(products.save(e));}
 public void delete(UUID id){products.delete(find(id));}
 private void validateReferences(UUID brandId,UUID categoryId){if(!brands.existsById(brandId))throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Brand not found: "+brandId);if(!categories.existsById(categoryId))throw new ResponseStatusException(HttpStatus.NOT_FOUND,"Category not found: "+categoryId);}
 private ProductEntity find(UUID id){return products.findById(id).orElseThrow(()->new ResponseStatusException(HttpStatus.NOT_FOUND,"Product not found: "+id));}
}