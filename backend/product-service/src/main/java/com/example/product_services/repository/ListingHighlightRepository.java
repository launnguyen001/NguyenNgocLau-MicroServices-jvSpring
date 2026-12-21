package com.example.product_services.repository;

import com.example.product_services.entity.ListingHighlightEntity;
import java.util.List;
import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ListingHighlightRepository
  extends JpaRepository<ListingHighlightEntity, UUID> {
  List<ListingHighlightEntity> findByListingIdOrderByDisplayOrderAsc(
    UUID listingId
  );
}
