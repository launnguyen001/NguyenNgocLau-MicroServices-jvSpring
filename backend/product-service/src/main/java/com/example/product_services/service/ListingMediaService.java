package com.example.product_services.service;

import com.example.product_services.dto.ListingMediaDtos;
import com.example.product_services.entity.*;
import com.example.product_services.mapper.ListingMediaMapper;
import com.example.product_services.repository.*;
import java.util.*;
import java.util.stream.Collectors;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class ListingMediaService {

  private final ListingMediaRepository media;
  private final ProductListingRepository listings;
  private final ListingMediaMapper mapper;
  private final SellerOwnershipGuard sellerOwnershipGuard;
  private final ListingSearchService listingSearch;

  public ListingMediaService(
    ListingMediaRepository m,
    ProductListingRepository l,
    ListingMediaMapper mapper,
    SellerOwnershipGuard guard,
    ListingSearchService listingSearch
  ) {
    media = m;
    listings = l;
    this.mapper = mapper;
    this.sellerOwnershipGuard = guard;
    this.listingSearch = listingSearch;
  }

  public ListingMediaDtos.Response create(ListingMediaDtos.CreateRequest r) {
    ensureEditable(r.listingId());
    ListingMediaEntity saved = media.save(mapper.toEntity(r));
    afterCommit(() -> listingSearch.index(r.listingId()));
    return mapper.toResponse(saved);
  }

  @Transactional(readOnly = true)
  public ListingMediaDtos.Response get(UUID id) {
    ListingMediaEntity entity = find(id);
    sellerOwnershipGuard.requireCanViewListing(ensureListingExists(entity.getListingId()));
    return mapper.toResponse(entity);
  }

  @Transactional(readOnly = true)
  public List<ListingMediaDtos.Response> list(UUID listingId) {
    sellerOwnershipGuard.requireCanViewListing(ensureListingExists(listingId));
    return media
      .findByListingIdOrderByDisplayOrderAsc(listingId)
      .stream()
      .map(mapper::toResponse)
      .toList();
  }

  public ListingMediaDtos.Response update(
    UUID id,
    ListingMediaDtos.UpdateRequest r
  ) {
    ListingMediaEntity e = find(id);
    ensureEditable(e.getListingId());
    mapper.update(e, r);
    ListingMediaEntity saved = media.save(e);
    afterCommit(() -> listingSearch.index(e.getListingId()));
    return mapper.toResponse(saved);
  }

  public void delete(UUID id) {
    ListingMediaEntity e = find(id);
    ensureEditable(e.getListingId());
    media.delete(e);
    afterCommit(() -> listingSearch.index(e.getListingId()));
  }

  private void afterCommit(Runnable action) {
    if (!org.springframework.transaction.support.TransactionSynchronizationManager.isSynchronizationActive()) {
      action.run();
      return;
    }
    org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
      new org.springframework.transaction.support.TransactionSynchronization() {
        @Override public void afterCommit() { action.run(); }
      });
  }

  private void ensureEditable(UUID id) {
    ProductListingEntity l = ensureListingExists(id);
    sellerOwnershipGuard.requireActiveMembership(l.getSellerId());
    if (!sellerOwnershipGuard.isAdministrator() && (
      !"DRAFT".equals(l.getListingStatus()) &&
      !"REJECTED".equals(l.getListingStatus())
    )) throw new ResponseStatusException(
      HttpStatus.CONFLICT,
      "Media can only be changed on draft or rejected listings"
    );
  }

  private ProductListingEntity ensureListingExists(UUID id) {
    return listings
      .findById(id)
      .orElseThrow(() ->
        new ResponseStatusException(
          HttpStatus.NOT_FOUND,
          "Listing not found: " + id
        )
      );
  }

  private ListingMediaEntity find(UUID id) {
    return media
      .findById(id)
      .orElseThrow(() ->
        new ResponseStatusException(
          HttpStatus.NOT_FOUND,
          "Listing media not found: " + id
        )
      );
  }
}
