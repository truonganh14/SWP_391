package com.dineaura.branch;

import com.dineaura.common.ApiException;
import com.dineaura.common.BankAccount;
import com.dineaura.common.tenant.TenantContext;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.restaurant.DefaultBankAccount;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.security.CassoTokenEncryptionService;
import com.dineaura.user.Role;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

@ExtendWith(OutputCaptureExtension.class)
class BranchBankAccountServiceTest {
    private static final String RESTAURANT_ID = "6748762d9758a962e4dfbd80";
    private static final String BRANCH_ID = "6748762d9758a962e4dfbd81";
    private static final String USER_ID = "6748762d9758a962e4dfbd82";

    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final TenantService tenants = mock(TenantService.class);
    private final CassoTokenEncryptionService casso = mock(CassoTokenEncryptionService.class);
    private final BranchBankAccountService service = new BranchBankAccountService(mongo, tenants, casso);

    @Test
    void resolvesCustomInheritedAndNoneWithoutDecryptingCassoToken() {
        var restaurant = new Restaurant();
        restaurant.setId(RESTAURANT_ID);
        restaurant.setDefaultBankAccount(defaultBank("Default Bank", "DEFAULT OWNER", "0011223344", "970400"));

        var customBranch = branch(customBank("Branch Bank", "BRANCH OWNER", "0099887766", "970415"));
        when(mongo.findOne(any(Query.class), eq(Branch.class))).thenReturn(customBranch);
        when(mongo.findOne(any(Query.class), eq(Restaurant.class))).thenReturn(restaurant);

        var custom = service.resolveEffective(RESTAURANT_ID, BRANCH_ID);
        assertThat(custom.source()).isEqualTo(BankAccountSource.CUSTOM);
        assertThat(custom.account().getBankName()).isEqualTo("Branch Bank");
        assertThat(custom.toString()).doesNotContain("0099887766");

        var inheritedBranch = branch(null);
        when(mongo.findOne(any(Query.class), eq(Branch.class))).thenReturn(inheritedBranch);
        var inherited = service.resolveEffective(RESTAURANT_ID, BRANCH_ID);
        assertThat(inherited.source()).isEqualTo(BankAccountSource.INHERITED);
        assertThat(inherited.account().getBankName()).isEqualTo("Default Bank");

        // Empty legacy BankAccount object must also fall back rather than masquerading as custom.
        when(mongo.findOne(any(Query.class), eq(Branch.class))).thenReturn(branch(new BankAccount()));
        restaurant.setDefaultBankAccount(null);
        var none = service.resolveEffective(RESTAURANT_ID, BRANCH_ID);
        assertThat(none.source()).isEqualTo(BankAccountSource.NONE);
        assertThat(none.account()).isNull();

        verifyNoInteractions(casso);
    }

    @Test
    void rejectsCrossTenantOrMissingBranchDuringEffectiveResolution() {
        when(mongo.findOne(any(Query.class), eq(Branch.class))).thenReturn(null);
        assertThatThrownBy(() -> service.resolveEffective(RESTAURANT_ID, BRANCH_ID))
                .isInstanceOfSatisfying(ApiException.class, failure -> {
                    assertThat(failure.getStatus()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(failure.getErrorCode()).isEqualTo("BRANCH_NOT_FOUND");
                });
        assertThatThrownBy(() -> service.resolveEffective("invalid", BRANCH_ID))
                .isInstanceOfSatisfying(ApiException.class, failure ->
                        assertThat(failure.getErrorCode()).isEqualTo("INVALID_ID"));
    }

    @Test
    void decryptsEffectiveCassoTokenSafelyAndRejectsWrongKeyOrTamperedTag(CapturedOutput output) {
        String key = newKey();
        String wrongKey = newKey();
        String token = "branch-casso-secret-value";
        var realCrypto = new CassoTokenEncryptionService(key);
        var realService = new BranchBankAccountService(mongo, tenants, realCrypto);

        var encrypted = realCrypto.encrypt(token);
        var bank = customBank("Branch Bank", "BRANCH OWNER", "0099887766", "970415");
        bank.setCassoSecretToken(encrypted.ciphertext());
        bank.setIv(encrypted.iv());
        bank.setAuthTag(encrypted.authTag());
        bank.setCassoEncryptionVersion(1);

        var effective = new BranchBankAccountService.EffectiveBankAccount(
                RESTAURANT_ID, BRANCH_ID, BankAccountSource.CUSTOM, bank);
        assertThat(realService.decryptEffectiveCassoToken(effective)).contains(token);

        var wrongService = new BranchBankAccountService(mongo, tenants, new CassoTokenEncryptionService(wrongKey));
        assertThatThrownBy(() -> wrongService.decryptEffectiveCassoToken(effective))
                .isInstanceOfSatisfying(ApiException.class, failure ->
                        assertThat(failure.getErrorCode()).isEqualTo("CASSO_TOKEN_CRYPTO_ERROR"));

        bank.setAuthTag((encrypted.authTag().charAt(0) == '0' ? "1" : "0") + encrypted.authTag().substring(1));
        assertThatThrownBy(() -> realService.decryptEffectiveCassoToken(effective))
                .isInstanceOfSatisfying(ApiException.class, failure ->
                        assertThat(failure.getErrorCode()).isEqualTo("CASSO_TOKEN_CRYPTO_ERROR"));

        assertThat(realService.decryptEffectiveCassoToken(new BranchBankAccountService.EffectiveBankAccount(
                RESTAURANT_ID, BRANCH_ID, BankAccountSource.NONE, null))).isEmpty();
        assertThat(output.getAll()).doesNotContain(token, key, wrongKey, encrypted.ciphertext(), encrypted.iv(),
                encrypted.authTag());
    }

    @Test
    void enforcesRoleAuthorizationInsideService() {
        var manager = new TenantContext(USER_ID, Role.MANAGER, TenantContext.Scope.ASSIGNED_BRANCHES,
                RESTAURANT_ID, Set.of(BRANCH_ID));
        when(tenants.currentContext()).thenReturn(manager);
        var request = new BranchBankAccountRequest("Bank", "Owner Name", "01234567", "970400", null);
        assertThat(request.toString()).isEqualTo("BranchBankAccountRequest[redacted]");

        assertThatThrownBy(() -> service.update(BRANCH_ID, request))
                .isInstanceOfSatisfying(ApiException.class, failure ->
                        assertThat(failure.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
        assertThatThrownBy(() -> service.clear(BRANCH_ID))
                .isInstanceOfSatisfying(ApiException.class, failure ->
                        assertThat(failure.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));

        var staff = new TenantContext(USER_ID, Role.STAFF, TenantContext.Scope.ASSIGNED_BRANCHES,
                RESTAURANT_ID, Set.of(BRANCH_ID));
        when(tenants.currentContext()).thenReturn(staff);
        assertThatThrownBy(() -> service.get(BRANCH_ID))
                .isInstanceOfSatisfying(ApiException.class, failure ->
                        assertThat(failure.getStatus()).isEqualTo(HttpStatus.FORBIDDEN));
    }

    @Test
    void masksAccountNumbersAndTrimsInputsSafely() {
        var req = new BranchBankAccountRequest("  Vietcombank  ", "  NGUYEN VAN B  ", " 0012345678 ", " 970436 ", " tok ");
        assertThat(req.bankName()).isEqualTo("Vietcombank");
        assertThat(req.accountName()).isEqualTo("NGUYEN VAN B");
        assertThat(req.accountNumber()).isEqualTo("0012345678");
        assertThat(req.bankPin()).isEqualTo("970436");
        assertThat(req.cassoSecretToken()).isEqualTo("tok");

        var legacyShort = customBank("Legacy", "OWNER", "1234", "bad-pin");
        var response = BranchBankAccountResponse.of(BRANCH_ID, legacyShort, null);
        assertThat(response.source()).isEqualTo(BankAccountSource.CUSTOM);
        assertThat(response.effectiveAccount().maskedAccountNumber()).isEqualTo("****");
        assertThat(response.effectiveAccount().bankPin()).isNull();
        assertThat(response.effectiveAccount().cassoConfigured()).isFalse();
    }

    private static Branch branch(BankAccount bank) {
        var b = new Branch();
        b.setId(BRANCH_ID);
        b.setRestaurantId(RESTAURANT_ID);
        b.setName("Main Branch");
        b.setCustomBankAccount(bank);
        return b;
    }

    private static BankAccount customBank(String bankName, String accountName, String number, String pin) {
        var bank = new BankAccount();
        bank.setBankName(bankName);
        bank.setAccountName(accountName);
        bank.setAccountNumber(number);
        bank.setBankPin(pin);
        return bank;
    }

    private static DefaultBankAccount defaultBank(String bankName, String accountName, String number, String pin) {
        var bank = new DefaultBankAccount();
        bank.setBankName(bankName);
        bank.setAccountName(accountName);
        bank.setAccountNumber(number);
        bank.setBankPin(pin);
        return bank;
    }

    private static String newKey() {
        byte[] bytes = new byte[32];
        new SecureRandom().nextBytes(bytes);
        return HexFormat.of().formatHex(bytes);
    }
}
