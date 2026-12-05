package com.example.product_services.repository;

import com.example.product_services.document.SkuSpecificationDocument;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface SkuSpecificationRepository
    extends MongoRepository<SkuSpecificationDocument, String> {}
