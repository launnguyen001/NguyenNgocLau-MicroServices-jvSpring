package com.example.product_services.repository;

import com.example.product_services.entity.ListingMediaEntity;
import java.util.*;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ListingMediaRepository
  extends JpaRepository<ListingMediaEntity, UUID> {
  List<ListingMediaEntity> findByListingIdOrderByDisplayOrderAsc(
    UUID listingId
  );
}
