package com.example.user_service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;

import com.example.user_service.dto.AddressRequest;
import com.example.user_service.dto.PayoutAccountRequest;
import com.example.user_service.dto.SellerAddressRequest;
import com.example.user_service.dto.SellerCreateRequest;
import com.example.user_service.dto.SellerUpdateRequest;
import com.example.user_service.dto.UserCreateRequest;
import com.example.user_service.dto.UserProfileRequest;
import com.example.user_service.entity.SellerPayoutAccountEntity;
import com.example.user_service.enums.AccountStatus;
import com.example.user_service.enums.MembershipRole;
import com.example.user_service.enums.MembershipStatus;
import com.example.user_service.enums.PayoutVerificationStatus;
import com.example.user_service.enums.SellerAccountStatus;
import com.example.user_service.enums.SellerAddressType;
import com.example.user_service.enums.SellerVerificationStatus;
import com.example.user_service.repository.SellerMembershipRepository;
import com.example.user_service.repository.SellerPayoutAccountRepository;
import com.example.user_service.repository.UserAddressRepository;
import com.example.user_service.service.PayoutAccountService;
import com.example.user_service.service.SellerAddressService;
import com.example.user_service.service.SellerService;
import com.example.user_service.service.UserAddressService;
import com.example.user_service.service.UserService;
import jakarta.persistence.EntityManager;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.Base64;
import java.util.UUID;
import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest(
  webEnvironment = SpringBootTest.WebEnvironment.MOCK,
  properties = {
    "USER_PAYOUT_ENCRYPTION_KEY_BASE64=MDEyMzQ1Njc4OWFiY2RlZjAxMjM0NTY3ODlhYmNkZWY=",
    "USER_PAYOUT_ENCRYPTION_KEY_VERSION=integration-test",
  }
)
@Transactional
class UserServicePostgresIntegrationTest {

  private static final byte[] TEST_KEY =
    "0123456789abcdef0123456789abcdef".getBytes(StandardCharsets.UTF_8);

  @Autowired
  private UserService users;

  @Autowired
  private UserAddressService userAddresses;

  @Autowired
  private SellerService sellers;

  @Autowired
  private SellerAddressService sellerAddresses;

  @Autowired
  private PayoutAccountService payoutAccounts;

  @Autowired
  private SellerMembershipRepository sellerMembershipRepository;

  @Autowired
  private SellerPayoutAccountRepository payoutAccountRepository;

  @Autowired
  private UserAddressRepository userAddressRepository;

  @Autowired
  private JdbcTemplate jdbcTemplate;

  @Autowired
  private EntityManager entityManager;

  @Test
  void userCrudPersistsProfileAndLifecycleFields() {
    var created = createUser();
    assertThat(created.id()).isNotNull();
    assertThat(created.accountStatus()).isEqualTo(AccountStatus.ACTIVE);
    entityManager.flush();
    entityManager.clear();
    var persisted = users.get(created.id());
    assertThat(persisted.createdAt()).isNotNull();
    assertThat(persisted.updatedAt()).isNotNull();

    var updated = users.updateProfile(
      created.id(),
      new UserProfileRequest("Updated integration user", null)
    );
    assertThat(updated.displayName()).isEqualTo("Updated integration user");
    assertThat(users.get(created.id()).displayName()).isEqualTo(
      "Updated integration user"
    );

    users.close(created.id());
    assertThat(users.get(created.id()).accountStatus()).isEqualTo(
      AccountStatus.CLOSED
    );
  }

  @Test
  void addressCrudPersistsAndDeletesAddress() {
    var user = createUser();
    var created = userAddresses.create(
      user.id(),
      addressRequest("Hanoi", false, false)
    );
    assertThat(created.id()).isNotNull();
    assertThat(created.userId()).isEqualTo(user.id());
    assertThat(userAddresses.get(user.id(), created.id()).city()).isEqualTo(
      "Hanoi"
    );

    var updated = userAddresses.update(
      user.id(),
      created.id(),
      addressRequest("Da Nang", true, true)
    );
    assertThat(updated.city()).isEqualTo("Da Nang");
    assertThat(updated.defaultShipping()).isTrue();
    assertThat(updated.defaultBilling()).isTrue();

    userAddresses.delete(user.id(), created.id());
    assertThat(userAddressRepository.findById(created.id())).isEmpty();
  }

  @Test
  void sellerCrudCreatesOwnerMembershipAndClosesSeller() {
    var owner = createUser();
    var created = sellers.create(
      new SellerCreateRequest(
        "seller-" + UUID.randomUUID(),
        "Integration shop",
        "Integration legal entity",
        owner.id()
      )
    );
    assertThat(created.id()).isNotNull();
    assertThat(created.accountStatus()).isEqualTo(SellerAccountStatus.PENDING);
    assertThat(created.verificationStatus()).isEqualTo(
      SellerVerificationStatus.DRAFT
    );

    var memberships = sellerMembershipRepository.findAllByUser_Id(owner.id());
    assertThat(memberships).hasSize(1);
    assertThat(memberships.get(0).getSellerProfile().getId()).isEqualTo(
      created.id()
    );
    assertThat(memberships.get(0).getMemberRole()).isEqualTo(
      MembershipRole.OWNER
    );
    assertThat(memberships.get(0).getMembershipStatus()).isEqualTo(
      MembershipStatus.ACTIVE
    );

    var updated = sellers.update(
      created.id(),
      new SellerUpdateRequest(
        "Updated integration shop",
        "Updated legal entity",
        SellerAccountStatus.ACTIVE,
        SellerVerificationStatus.VERIFIED
      )
    );
    assertThat(updated.displayName()).isEqualTo("Updated integration shop");
    assertThat(updated.accountStatus()).isEqualTo(SellerAccountStatus.ACTIVE);
    assertThat(sellers.get(created.id()).verificationStatus()).isEqualTo(
      SellerVerificationStatus.VERIFIED
    );

    sellers.close(created.id());
    assertThat(sellers.get(created.id()).accountStatus()).isEqualTo(
      SellerAccountStatus.CLOSED
    );
  }

  @Test
  void payoutCrudStoresAuthenticatedCiphertextAndOnlyReturnsMaskedReference()
    throws Exception {
    var seller = createSeller();
    String accountReference = "1234567890123456";
    var created = payoutAccounts.create(
      seller.id(),
      new PayoutAccountRequest("bank", "Test Holder", accountReference)
    );

    assertThat(created.id()).isNotNull();
    assertThat(created.providerCode()).isEqualTo("BANK");
    assertThat(created.accountReferenceLast4()).isEqualTo("3456");
    assertThat(created.verificationStatus()).isEqualTo(
      PayoutVerificationStatus.PENDING
    );

    SellerPayoutAccountEntity stored = payoutAccountRepository
      .findById(created.id())
      .orElseThrow();
    assertThat(stored.getAccountReferenceCiphertext()).doesNotContain(
      accountReference
    );
    assertThat(stored.getEncryptionKeyVersion()).isEqualTo("integration-test");
    assertThat(decrypt(stored.getAccountReferenceCiphertext())).isEqualTo(
      accountReference
    );
    assertThat(
      payoutAccounts.get(seller.id(), created.id()).accountReferenceLast4()
    ).isEqualTo("3456");

    String updatedReference = "9876543210987654";
    var updated = payoutAccounts.update(
      seller.id(),
      created.id(),
      new PayoutAccountRequest("bank", "Updated Holder", updatedReference)
    );
    assertThat(updated.accountHolderName()).isEqualTo("Updated Holder");
    assertThat(updated.accountReferenceLast4()).isEqualTo("7654");
    SellerPayoutAccountEntity updatedStored = payoutAccountRepository
      .findById(created.id())
      .orElseThrow();
    assertThat(updatedStored.getAccountReferenceCiphertext()).doesNotContain(
      updatedReference
    );
    assertThat(
      decrypt(updatedStored.getAccountReferenceCiphertext())
    ).isEqualTo(updatedReference);

    payoutAccounts.delete(seller.id(), created.id());
    assertThat(payoutAccountRepository.findById(created.id())).isEmpty();
  }

  @Test
  void postgresRejectsMultipleDefaultShippingAddressesForOneUser() {
    var user = createUser();
    userAddresses.create(user.id(), addressRequest("Hanoi", true, false));
    var second = userAddresses.create(
      user.id(),
      addressRequest("Hue", false, false)
    );
    entityManager.flush();

    assertThrows(DataIntegrityViolationException.class, () ->
      jdbcTemplate.update(
        "UPDATE user_addresses SET is_default_shipping = TRUE WHERE id = ?",
        second.id()
      )
    );
  }

  @Test
  void postgresRejectsMultipleDefaultBillingAddressesForOneUser() {
    var user = createUser();
    userAddresses.create(user.id(), addressRequest("Hanoi", false, true));
    var second = userAddresses.create(
      user.id(),
      addressRequest("Hue", false, false)
    );
    entityManager.flush();

    assertThrows(DataIntegrityViolationException.class, () ->
      jdbcTemplate.update(
        "UPDATE user_addresses SET is_default_billing = TRUE WHERE id = ?",
        second.id()
      )
    );
  }

  @Test
  void postgresRejectsMultipleDefaultSellerAddressesOfSameType() {
    var seller = createSeller();
    sellerAddresses.create(
      seller.id(),
      sellerAddressRequest(SellerAddressType.WAREHOUSE, true)
    );
    var second = sellerAddresses.create(
      seller.id(),
      sellerAddressRequest(SellerAddressType.WAREHOUSE, false)
    );
    entityManager.flush();

    assertThrows(DataIntegrityViolationException.class, () ->
      jdbcTemplate.update(
        "UPDATE seller_addresses SET is_default = TRUE WHERE id = ?",
        second.id()
      )
    );
  }

  private com.example.user_service.dto.UserResponse createUser() {
    return users.create(
      new UserCreateRequest(
        "it-" + UUID.randomUUID() + "@example.test",
        null,
        "Integration user"
      )
    );
  }

  private com.example.user_service.dto.SellerResponse createSeller() {
    var owner = createUser();
    return sellers.create(
      new SellerCreateRequest(
        "seller-" + UUID.randomUUID(),
        "Integration shop",
        "Integration legal entity",
        owner.id()
      )
    );
  }

  private AddressRequest addressRequest(
    String city,
    boolean defaultShipping,
    boolean defaultBilling
  ) {
    return new AddressRequest(
      "Home",
      "Test Recipient",
      "+84901234567",
      "VN",
      "700000",
      "HCMC",
      city,
      "District 1",
      "Ward 1",
      "1 Integration Street",
      null,
      defaultShipping,
      defaultBilling
    );
  }

  private SellerAddressRequest sellerAddressRequest(
    SellerAddressType type,
    boolean defaultAddress
  ) {
    return new SellerAddressRequest(
      type,
      "Seller Contact",
      "+84901234567",
      "VN",
      "700000",
      "HCMC",
      "Ho Chi Minh City",
      "District 1",
      "Ward 1",
      "2 Integration Street",
      null,
      defaultAddress
    );
  }

  private String decrypt(String encodedCiphertext) throws Exception {
    byte[] payload = Base64.getDecoder().decode(encodedCiphertext);
    byte[] iv = Arrays.copyOfRange(payload, 0, 12);
    byte[] encrypted = Arrays.copyOfRange(payload, 12, payload.length);
    Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
    cipher.init(
      Cipher.DECRYPT_MODE,
      new SecretKeySpec(TEST_KEY, "AES"),
      new GCMParameterSpec(128, iv)
    );
    return new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8);
  }
}
