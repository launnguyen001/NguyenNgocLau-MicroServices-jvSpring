package com.example.product_services.repository;

import com.example.product_services.entity.ListingMediaEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ListingMediaRepository
  extends JpaRepository<ListingMediaEntity, UUID> {
  List<ListingMediaEntity> findByListingIdOrderByDisplayOrderAsc(
    UUID listingId
  );
}
