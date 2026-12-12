package com.example.product_services.service;

import com.example.product_services.dto.ListingHighlightDtos;
import com.example.product_services.entity.*;
import com.example.product_services.mapper.ListingHighlightMapper;
import com.example.product_services.repository.*;
import java.util.*;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class ListingHighlightService {

  private final ListingHighlightRepository highlights;
  private final ProductListingRepository listings;
  private final ListingHighlightMapper mapper;
  private final SellerOwnershipGuard sellerOwnershipGuard;

  public ListingHighlightService(
    ListingHighlightRepository h,
    ProductListingRepository l,
    ListingHighlightMapper m,
    SellerOwnershipGuard guard
  ) {
    highlights = h;
    listings = l;
    mapper = m;
    sellerOwnershipGuard = guard;
  }

  public ListingHighlightDtos.Response create(
    ListingHighlightDtos.CreateRequest r
  ) {
    ensureEditable(r.listingId());
    return mapper.toResponse(highlights.save(mapper.toEntity(r)));
  }

  @Transactional(readOnly = true)
  public ListingHighlightDtos.Response get(UUID id) {
    ListingHighlightEntity entity = find(id);
    sellerOwnershipGuard.requireCanViewListing(ensureExists(entity.getListingId()));
    return mapper.toResponse(entity);
  }

  @Transactional(readOnly = true)
  public List<ListingHighlightDtos.Response> list(UUID listingId) {
    sellerOwnershipGuard.requireCanViewListing(ensureExists(listingId));
    return highlights
      .findByListingIdOrderByDisplayOrderAsc(listingId)
      .stream()
      .map(mapper::toResponse)
      .toList();
  }

  public ListingHighlightDtos.Response update(
    UUID id,
    ListingHighlightDtos.UpdateRequest r
  ) {
    ListingHighlightEntity e = find(id);
    ensureEditable(e.getListingId());
    mapper.update(e, r);
    return mapper.toResponse(highlights.save(e));
  }

  public void delete(UUID id) {
    ListingHighlightEntity e = find(id);
    ensureEditable(e.getListingId());
    highlights.delete(e);
  }

  private void ensureEditable(UUID id) {
    ProductListingEntity l = ensureExists(id);
    sellerOwnershipGuard.requireActiveMembership(l.getSellerId());
    if (!sellerOwnershipGuard.isAdministrator() && (
      !"DRAFT".equals(l.getListingStatus()) &&
      !"REJECTED".equals(l.getListingStatus())
    )) throw new ResponseStatusException(
      HttpStatus.CONFLICT,
      "Highlights can only be changed on draft or rejected listings"
    );
  }

  private ProductListingEntity ensureExists(UUID id) {
    return listings
      .findById(id)
      .orElseThrow(() ->
        new ResponseStatusException(
          HttpStatus.NOT_FOUND,
          "Listing not found: " + id
        )
      );
  }

  private ListingHighlightEntity find(UUID id) {
    return highlights
      .findById(id)
      .orElseThrow(() ->
        new ResponseStatusException(
          HttpStatus.NOT_FOUND,
          "Listing highlight not found: " + id
        )
      );
  }
}
