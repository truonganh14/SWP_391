package com.dineaura.payment;

import com.dineaura.branch.Branch;
import com.dineaura.branch.BranchRepository;
import com.dineaura.common.ApiException;
import com.dineaura.restaurant.BankAccount;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantRepository;
import com.dineaura.security.AuthUser;
import com.dineaura.user.Role;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

import javax.crypto.Cipher;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.SecureRandom;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.Objects;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@Service
@RequiredArgsConstructor
class PaymentBankService {
    private static final HexFormat HEX = HexFormat.of();
    private static final SecureRandom RANDOM = new SecureRandom();
    private final PaymentAccess access;
    private final RestaurantRepository restaurants;
    private final BranchRepository branches;
    private final MongoTemplate mongo;

    @Value("${CASSO_MASTER_KEY:}")
    private String masterKey;

    record Input(@NotBlank @Pattern(regexp = "[a-zA-Z0-9]{2,20}") String bankPin,
                 @NotBlank @Size(max = 100) String bankName,
                 @NotBlank @Size(max = 100) String accountName,
                 @NotBlank @Pattern(regexp = "[0-9]{3,19}") String accountNumber,
                 @Size(max = 512) String cassoToken) {}

    record Config(BankAccount configured, BankAccount effective, boolean hasCassoToken) {}

    Config read(AuthUser user, String branchId) {
        requireConfigurationRole(user, branchId);
        Restaurant restaurant = access.restaurant(user);
        BankAccount configured = branchId == null ? restaurant.getDefaultBankAccount()
                : access.branch(user, branchId).getCustomBankAccount();
        BankAccount effective = configured != null && configured.hasBankPin()
                ? configured : restaurant.getDefaultBankAccount();
        return new Config(configured, effective, effective != null && effective.getCassoSecretToken() != null);
    }

    Config save(AuthUser user, String branchId, Input input) {
        Config config = read(user, branchId);
        BankAccount previous = config.configured();
        BankAccount next = new BankAccount();
        next.setBankPin(input.bankPin());
        next.setBankName(input.bankName());
        next.setAccountName(input.accountName());
        next.setAccountNumber(input.accountNumber());
        if (input.cassoToken() != null && !input.cassoToken().isBlank()) {
            cryptToken(next, input.cassoToken().trim());
        } else if (previous != null && input.bankPin().equalsIgnoreCase(previous.getBankPin())
                && Objects.equals(previous.getAccountNumber(), input.accountNumber())) {
            next.setCassoSecretToken(previous.getCassoSecretToken());
            next.setIv(previous.getIv());
            next.setAuthTag(previous.getAuthTag());
        }
        if (branchId == null) {
            mongo.updateFirst(query(where("id").is(user.restaurantId())),
                    new Update().set("defaultBankAccount", next), Restaurant.class);
        } else {
            mongo.updateFirst(query(where("id").is(branchId)),
                    new Update().set("customBankAccount", next), Branch.class);
        }
        return read(user, branchId);
    }

    Config reset(AuthUser user, String branchId) {
        requireConfigurationRole(user, branchId);
        access.branch(user, branchId);
        mongo.updateFirst(query(where("id").is(branchId)),
                new Update().unset("customBankAccount"), Branch.class);
        return read(user, branchId);
    }

    BankAccount receivingAccount(Payment payment) {
        BankAccount custom = payment.getBranchId() == null ? null : branches.findById(payment.getBranchId())
                .filter(branch -> payment.getRestaurantId().equals(branch.getRestaurantId()))
                .map(Branch::getCustomBankAccount).orElse(null);
        return validAccount(custom != null && custom.hasBankPin() ? custom :
                restaurants.findById(payment.getRestaurantId()).map(Restaurant::getDefaultBankAccount).orElse(null));
    }

    String secret(BankAccount account) {
        try {
            byte[] encrypted = HEX.parseHex(account.getCassoSecretToken() == null ? "" : account.getCassoSecretToken());
            byte[] tag = HEX.parseHex(account.getAuthTag() == null ? "" : account.getAuthTag());
            byte[] message = Arrays.copyOf(encrypted, encrypted.length + tag.length);
            System.arraycopy(tag, 0, message, encrypted.length, tag.length);
            return new String(cipher(Cipher.DECRYPT_MODE, HEX.parseHex(account.getIv() == null ? "" : account.getIv()))
                    .doFinal(message), StandardCharsets.UTF_8);
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw ApiException.conflict("CASSO_NOT_CONFIGURED", "Tài khoản chưa có khóa Casso hợp lệ.");
        }
    }

    String qr(Payment payment, BankAccount account) {
        return UriComponentsBuilder.fromUriString("https://img.vietqr.io/image")
                .pathSegment(account.getBankPin() + "-" + account.getAccountNumber() + "-compact2.svg")
                .queryParam("amount", payment.getAmount().longValue())
                .queryParam("addInfo", payment.getOnlineBankingDescription())
                .queryParam("accountName", "{name}").encode()
                .buildAndExpand(account.getAccountName() == null ? "" : account.getAccountName()).toUriString();
    }

    private static BankAccount validAccount(BankAccount account) {
        if (account == null || !account.hasBankPin() || !account.getBankPin().matches("[a-zA-Z0-9]{2,20}")
                || account.getAccountNumber() == null || !account.getAccountNumber().matches("[0-9]{3,19}")) {
            throw ApiException.conflict("BANK_NOT_CONFIGURED", "Chưa cấu hình tài khoản nhận chuyển khoản.");
        }
        return account;
    }

    private void cryptToken(BankAccount account, String token) {
        byte[] iv = new byte[12];
        RANDOM.nextBytes(iv);
        try {
            byte[] encrypted = cipher(Cipher.ENCRYPT_MODE, iv).doFinal(token.getBytes(StandardCharsets.UTF_8));
            int tagStart = encrypted.length - 16;
            account.setCassoSecretToken(HEX.formatHex(encrypted, 0, tagStart));
            account.setIv(HEX.formatHex(iv));
            account.setAuthTag(HEX.formatHex(encrypted, tagStart, encrypted.length));
        } catch (GeneralSecurityException | IllegalArgumentException e) {
            throw ApiException.conflict("CASSO_KEY_MISSING", "Cần CASSO_MASTER_KEY gồm 64 ký tự hex.");
        }
    }

    private Cipher cipher(int mode, byte[] iv) throws GeneralSecurityException {
        if (masterKey.length() != 64) throw new IllegalArgumentException("Invalid master key");
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(mode, new SecretKeySpec(HEX.parseHex(masterKey), "AES"), new GCMParameterSpec(128, iv));
        return cipher;
    }

    private static void requireConfigurationRole(AuthUser user, String branchId) {
        if (!user.is(Role.OWNER) && (branchId == null || !user.is(Role.MANAGER))) {
            throw ApiException.forbidden("Chỉ chủ nhà hàng hoặc quản lý chi nhánh được cấu hình ngân hàng.");
        }
    }
}
