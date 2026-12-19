package com.example.user_service.controller;

import com.example.user_service.dto.UserDirectoryDtos;
import com.example.user_service.service.UserDirectoryService;
import com.example.user_service.repository.SellerAddressRepository;
import com.example.user_service.enums.SellerAddressType;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/internal")
public class InternalDirectoryController {
  private final UserDirectoryService directory;
  private final String internalToken;
  private final SellerAddressRepository sellerAddresses;

  public InternalDirectoryController(UserDirectoryService directory, SellerAddressRepository sellerAddresses,
      @Value("${services.internal.token:}") String internalToken) {
    this.directory = directory;
    this.sellerAddresses = sellerAddresses;
    this.internalToken = internalToken;
  }

  @GetMapping("/users/{userId}/directory")
  public UserDirectoryDtos.User getUser(@RequestHeader(value="X-Internal-Service-Token", required=false) String token,
      @PathVariable UUID userId) {
    authorize(token);
    UserDirectoryDtos.User user = directory.getActiveUser(userId);
    if (user == null) throw new ResponseStatusException(HttpStatus.NOT_FOUND, "Active user not found.");
    return user;
  }

  @GetMapping("/users/directory/search")
  public List<UserDirectoryDtos.User> search(@RequestHeader(value="X-Internal-Service-Token", required=false) String token,
      @RequestParam String q, @RequestParam(defaultValue="20") int limit) {
    authorize(token);
    return directory.search(q, limit);
  }

  @GetMapping("/sellers/{sellerId}/notification-recipients")
  public List<UserDirectoryDtos.SellerRecipient> sellerRecipients(
      @RequestHeader(value="X-Internal-Service-Token", required=false) String token,
      @PathVariable UUID sellerId) {
    authorize(token);
    return directory.sellerNotificationRecipients(sellerId);
  }

  @GetMapping("/admins/notification-recipients")
  public List<UserDirectoryDtos.User> adminRecipients(
      @RequestHeader(value="X-Internal-Service-Token", required=false) String token) {
    authorize(token);
    return directory.adminNotificationRecipients();
  }

  @GetMapping("/sellers/{sellerId}/pickup-addresses/{addressId}")
  public UserDirectoryDtos.SellerPickupAddress sellerPickupAddress(
      @RequestHeader(value="X-Internal-Service-Token", required=false) String token,
      @PathVariable UUID sellerId, @PathVariable UUID addressId) {
    authorize(token);
    var address = sellerAddresses.findByIdAndSellerProfile_Id(addressId, sellerId)
      .filter(a -> a.getAddressType() == SellerAddressType.WAREHOUSE || a.getAddressType() == SellerAddressType.BUSINESS)
      .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Seller pickup address not found."));
    return new UserDirectoryDtos.SellerPickupAddress(address.getId(), address.getSellerId(),
      address.getContactName(), address.getContactPhoneE164(), address.getCountryCode(),
      address.getPostalCode(), address.getRegion(), address.getCity(), address.getDistrict(),
      address.getWard(), address.getAddressLine1(), address.getAddressLine2());
  }

  private void authorize(String supplied) {
    if (internalToken == null || internalToken.isBlank() || supplied == null ||
        !MessageDigest.isEqual(internalToken.getBytes(StandardCharsets.UTF_8),
          supplied.getBytes(StandardCharsets.UTF_8))) {
      throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Invalid internal service credentials.");
    }
  }
}
