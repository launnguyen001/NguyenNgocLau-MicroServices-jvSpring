package com.example.user_service.service;

import com.example.user_service.event.outbox.UserDomainEventOutbox;

import com.example.user_service.dto.*;
import com.example.user_service.entity.SellerPayoutAccountEntity;
import com.example.user_service.enums.PayoutVerificationStatus;
import com.example.user_service.exception.ResourceNotFoundException;
import com.example.user_service.mapper.PayoutAccountMapper;
import com.example.user_service.repository.*;
import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.security.SecureRandom;
import java.time.Instant;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

@Service
@Transactional
public class PayoutAccountService {

  private final SellerProfileRepository sellers;
  private final SellerPayoutAccountRepository accounts;
  private final PayoutAccountMapper mapper;
  private final UserDomainEventOutbox eventOutbox;
  private final String encodedKey, keyVersion;
  private final SecureRandom random = new SecureRandom();

  public PayoutAccountService(
    SellerProfileRepository s,
    SellerPayoutAccountRepository a,
    PayoutAccountMapper m,
    UserDomainEventOutbox eventOutbox,
    @Value("${USER_PAYOUT_ENCRYPTION_KEY_BASE64:}") String k,
    @Value("${USER_PAYOUT_ENCRYPTION_KEY_VERSION:v1}") String v
  ) {
    sellers = s;
    accounts = a;
    mapper = m;
    this.eventOutbox = eventOutbox;
    encodedKey = k;
    keyVersion = v;
  }

  public List<PayoutAccountResponse> list(UUID sellerId) {
    requireSeller(sellerId);
    return accounts
      .findAllBySellerProfile_Id(sellerId)
      .stream()
      .map(mapper::toResponse)
      .toList();
  }

  public PayoutAccountResponse get(UUID sellerId, UUID id) {
    return mapper.toResponse(
      accounts
        .findByIdAndSellerProfile_Id(id, sellerId)
        .orElseThrow(() ->
          new ResourceNotFoundException("Payout account not found: " + id)
        )
    );
  }

  public PayoutAccountResponse create(UUID sellerId, PayoutAccountRequest r) {
    var seller = requireSeller(sellerId);
    var e = new SellerPayoutAccountEntity();
    e.setSellerProfile(seller);
    e.setProviderCode(r.providerCode().trim().toUpperCase());
    e.setAccountHolderName(r.accountHolderName().trim());
    e.setAccountReferenceCiphertext(encrypt(r.accountReference()));
    e.setAccountReferenceLast4(last4(r.accountReference()));
    e.setEncryptionKeyVersion(keyVersion);
    e.setVerificationStatus(PayoutVerificationStatus.PENDING);
    clearReview(e);
    e.setDefaultAccount(false);
    return mapper.toResponse(accounts.save(e));
  }

  public PayoutAccountResponse update(
    UUID sellerId,
    UUID id,
    PayoutAccountRequest r
  ) {
    var e = accounts
      .findByIdAndSellerProfile_Id(id, sellerId)
      .orElseThrow(() ->
        new ResourceNotFoundException("Payout account not found: " + id)
      );
    e.setProviderCode(r.providerCode().trim().toUpperCase());
    e.setAccountHolderName(r.accountHolderName().trim());
    e.setAccountReferenceCiphertext(encrypt(r.accountReference()));
    e.setAccountReferenceLast4(last4(r.accountReference()));
    e.setEncryptionKeyVersion(keyVersion);
    e.setVerificationStatus(PayoutVerificationStatus.PENDING);
    clearReview(e);
    e.setDefaultAccount(false);
    return mapper.toResponse(accounts.save(e));
  }

  public void delete(UUID sellerId, UUID id) {
    accounts.delete(
      accounts
        .findByIdAndSellerProfile_Id(id, sellerId)
        .orElseThrow(() ->
          new ResourceNotFoundException("Payout account not found: " + id)
        )
    );
  }

  @Transactional(readOnly = true)
  public List<PayoutAccountResponse> listForAdmin(PayoutVerificationStatus status) {
    return accounts.findAllByVerificationStatusOrderByCreatedAtAsc(status)
      .stream().map(mapper::toResponse).toList();
  }

  public PayoutAccountResponse review(UUID id, PayoutVerificationStatus status,
      String note, UUID reviewerId) {
    if (status != PayoutVerificationStatus.VERIFIED && status != PayoutVerificationStatus.REJECTED) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
        "Payout review status must be VERIFIED or REJECTED.");
    }
    if (status == PayoutVerificationStatus.REJECTED && (note == null || note.isBlank())) {
      throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
        "A rejection reason is required.");
    }
    var account = accounts.findById(id).orElseThrow(() ->
      new ResourceNotFoundException("Payout account not found: " + id));
    account.setVerificationStatus(status);
    account.setVerificationNote(note == null || note.isBlank() ? null : note.trim());
    account.setReviewedAt(Instant.now());
    account.setReviewedBy(reviewerId);
    SellerPayoutAccountEntity saved = accounts.save(account);
    String eventType = status == PayoutVerificationStatus.VERIFIED
      ? "seller.payout.verified.v1" : "seller.payout.rejected.v1";
    Map<String, Object> payload = new LinkedHashMap<>();
    payload.put("sellerId", saved.getSellerId());
    payload.put("payoutAccountId", saved.getId());
    payload.put("providerCode", saved.getProviderCode());
    payload.put("accountHolderName", saved.getAccountHolderName());
    payload.put("accountReferenceLast4", saved.getAccountReferenceLast4());
    payload.put("verificationStatus", status.name());
    payload.put("reviewedAt", saved.getReviewedAt());
    if (saved.getVerificationNote() != null) {
      payload.put("note", saved.getVerificationNote());
      payload.put("reason", saved.getVerificationNote());
    }
    eventOutbox.enqueue(eventType, "SELLER", saved.getSellerId(), payload,
      Map.of("type", "SELLER_MEMBERS", "sellerId", saved.getSellerId()));
    return mapper.toResponse(saved);
  }

  private void clearReview(SellerPayoutAccountEntity account) {
    account.setVerificationNote(null);
    account.setReviewedAt(null);
    account.setReviewedBy(null);
  }

  private com.example.user_service.entity.SellerProfileEntity requireSeller(
    UUID id
  ) {
    return sellers
      .findById(id)
      .orElseThrow(() ->
        new ResourceNotFoundException("Seller not found: " + id)
      );
  }

  private String encrypt(String plain) {
    try {
      byte[] key = Base64.getDecoder().decode(encodedKey);
      if (key.length != 32) throw new IllegalStateException(
        "USER_PAYOUT_ENCRYPTION_KEY_BASE64 must decode to 32 bytes."
      );
      byte[] iv = new byte[12];
      random.nextBytes(iv);
      Cipher c = Cipher.getInstance("AES/GCM/NoPadding");
      c.init(
        Cipher.ENCRYPT_MODE,
        new SecretKeySpec(key, "AES"),
        new GCMParameterSpec(128, iv)
      );
      byte[] out = c.doFinal(plain.getBytes(StandardCharsets.UTF_8));
      return Base64.getEncoder()
        .encodeToString(
          ByteBuffer.allocate(iv.length + out.length).put(iv).put(out).array()
        );
    } catch (IllegalArgumentException e) {
      throw new IllegalStateException(
        "Configure USER_PAYOUT_ENCRYPTION_KEY_BASE64 with a Base64-encoded 32-byte key.",
        e
      );
    } catch (Exception e) {
      throw new IllegalStateException("Unable to encrypt payout reference.", e);
    }
  }

  private String last4(String s) {
    String v = s.replaceAll("\\s+", "");
    return v.length() <= 4 ? v : v.substring(v.length() - 4);
  }
}
