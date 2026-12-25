package com.dineaura.branch;

import com.dineaura.activity.AuditLogWriter;
import com.dineaura.common.ApiException;
import com.dineaura.common.BankAccount;
import com.dineaura.common.Ids;
import com.dineaura.common.tenant.TenantContext;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.security.CassoTokenEncryptionService;
import com.dineaura.user.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.bson.Document;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.AggregationUpdate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@Service
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class BranchBankAccountService {
    private final MongoTemplate mongo;
    private final TenantService tenants;
    private final CassoTokenEncryptionService casso;
    private final AuditLogWriter auditLogs;

    BranchBankAccountService(MongoTemplate mongo, TenantService tenants, CassoTokenEncryptionService casso) {
        this(mongo, tenants, casso, new AuditLogWriter(null));
    }

    // Lấy cấu hình tài khoản ngân hàng của chi nhánh và tài khoản mặc định nhà hàng
    public BranchBankAccountResponse get(String branchId) {
        TenantContext tenant = tenants.currentContext();
        if (tenant.role() != Role.OWNER && tenant.role() != Role.MANAGER) {
            throw ApiException.forbidden("Only an owner or assigned manager can view a branch bank account.");
        }
        Branch branch = requireBranch(branchId);
        Restaurant restaurant = loadRestaurantBank(branch.getRestaurantId());
        return BranchBankAccountResponse.of(branch.getId(), branch.getCustomBankAccount(),
                restaurant.getDefaultBankAccount());
    }

    // Cập nhật tài khoản ngân hàng riêng của chi nhánh và mã hóa token Casso nếu có
    public BranchBankAccountResponse update(String branchId, BranchBankAccountRequest request) {
        TenantContext tenant = requireOwner();
        Branch branch = requireBranch(branchId);
        Map<String, Object> before = bankSnapshot(branch.getCustomBankAccount());
        Document bank = new Document("bankName", request.bankName())
                .append("accountName", request.accountName())
                .append("accountNumber", request.accountNumber());
        if (request.bankPin() != null) {
            bank.append("bankPin", request.bankPin());
        }
        if (request.cassoSecretToken() != null) {
            var encrypted = casso.encrypt(request.cassoSecretToken());
            bank.append("cassoSecretToken", encrypted.ciphertext())
                    .append("iv", encrypted.iv())
                    .append("authTag", encrypted.authTag())
                    .append("cassoEncryptionVersion", CassoTokenEncryptionService.FORMAT_VERSION);
        }

        // Merge atomically so omitted optional fields (bankPin, encrypted Casso metadata) are preserved.
        Document fields = new Document("updatedAt", "$$NOW")
                .append("customBankAccount", new Document("$mergeObjects",
                        List.of("$customBankAccount", new Document("$literal", bank))));
        var update = AggregationUpdate.from(List.of(context -> new Document("$set", fields)));
        Branch updated = modifyBranch(tenant, branch.getId(), update);
        Map<String, Object> after = bankSnapshot(updated.getCustomBankAccount());
        auditLogs.record(tenant, updated, "settings", "BRANCH_BANK_ACCOUNT_UPDATED",
                "Cập nhật tài khoản ngân hàng của chi nhánh.", "branch_bank_account", updated.getId(), updated.getName(), before, after);
        Restaurant restaurant = loadRestaurantBank(updated.getRestaurantId());
        return BranchBankAccountResponse.of(updated.getId(), updated.getCustomBankAccount(),
                restaurant.getDefaultBankAccount());
    }

    // Xóa tài khoản ngân hàng riêng của chi nhánh để quay về dùng tài khoản mặc định
    public BranchBankAccountResponse clear(String branchId) {
        TenantContext tenant = requireOwner();
        Branch branch = requireBranch(branchId);
        Map<String, Object> before = bankSnapshot(branch.getCustomBankAccount());
        Document fields = new Document("updatedAt", "$$NOW").append("customBankAccount", null);
        var update = AggregationUpdate.from(List.of(context -> new Document("$set", fields)));
        Branch updated = modifyBranch(tenant, branch.getId(), update);
        auditLogs.record(tenant, updated, "settings", "BRANCH_BANK_ACCOUNT_CLEARED",
                "Xóa cấu hình tài khoản ngân hàng riêng của chi nhánh.", "branch_bank_account", updated.getId(), updated.getName(),
                before, bankSnapshot(updated.getCustomBankAccount()));
        Restaurant restaurant = loadRestaurantBank(updated.getRestaurantId());
        return BranchBankAccountResponse.of(updated.getId(), updated.getCustomBankAccount(),
                restaurant.getDefaultBankAccount());
    }

    /**
     * Internal backend handoff for WF5 payment flows.
     * Verifies the Restaurant -> Branch relationship and resolves the effective bank account
     * without decrypting any Casso token.
     */
    // Xác định tài khoản ngân hàng thực tế đang áp dụng cho chi nhánh khi thanh toán
    public EffectiveBankAccount resolveEffective(String restaurantId, String branchId) {
        String validRestaurantId = Ids.require(restaurantId, "restaurantId");
        String validBranchId = Ids.require(branchId, "branchId");
        Branch branch = mongo.findOne(query(where("id").is(validBranchId)
                .and("restaurantId").is(validRestaurantId)
                .and("isDeleted").ne(true)), Branch.class);
        if (branch == null) {
            throw branchNotFound();
        }
        Restaurant restaurant = loadRestaurantBank(validRestaurantId);
        if (isConfigured(branch.getCustomBankAccount())) {
            return new EffectiveBankAccount(validRestaurantId, validBranchId,
                    BankAccountSource.CUSTOM, branch.getCustomBankAccount());
        }
        if (isConfigured(restaurant.getDefaultBankAccount())) {
            return new EffectiveBankAccount(validRestaurantId, validBranchId,
                    BankAccountSource.INHERITED, restaurant.getDefaultBankAccount());
        }
        return new EffectiveBankAccount(validRestaurantId, validBranchId, BankAccountSource.NONE, null);
    }

    /**
     * Internal backend handoff for WF5. Decrypts the Casso token only when payment integration requires it.
     * Never expose the returned value via API responses, DTOs, or logs.
     */
    // Giải mã token Casso từ tài khoản ngân hàng hiệu lực để đối soát thanh toán
    public Optional<String> decryptEffectiveCassoToken(EffectiveBankAccount effective) {
        if (effective == null || effective.account() == null
                || !CassoTokenEncryptionService.hasEncryptedToken(effective.account())) {
            return Optional.empty();
        }
        return Optional.of(casso.decrypt(effective.account()));
    }

    // Kiểm tra tài khoản ngân hàng đã được cấu hình tối thiểu một trường thông tin chưa
    public static boolean isConfigured(BankAccount account) {
        return account != null && (hasText(account.getBankName()) || hasText(account.getAccountName())
                || hasText(account.getAccountNumber()) || hasText(account.getBankPin()));
    }

    // Xác thực người gọi có vai trò chủ nhà hàng OWNER
    private TenantContext requireOwner() {
        TenantContext tenant = tenants.currentContext();
        if (tenant.role() != Role.OWNER) {
            throw ApiException.forbidden("Only an owner can configure a branch bank account.");
        }
        return tenant;
    }

    // Xác thực chi nhánh hợp lệ thuộc phạm vi quản lý của người dùng
    private Branch requireBranch(String branchId) {
        String validId = Ids.require(branchId, "branchId");
        try {
            return tenants.requireBranch(validId);
        } catch (ApiException failure) {
            if (failure.getStatus() == HttpStatus.FORBIDDEN) {
                throw branchNotFound();
            }
            throw failure;
        }
    }

    // Cập nhật thông tin tài khoản ngân hàng trên document chi nhánh theo phạm vi tenant
    private Branch modifyBranch(TenantContext tenant, String branchId, AggregationUpdate update) {
        Query scope = query(where("id").is(branchId)
                .and("restaurantId").is(tenant.restaurantId())
                .and("isDeleted").ne(true));
        Branch updated = mongo.findAndModify(scope, update,
                FindAndModifyOptions.options().returnNew(true), Branch.class);
        if (updated == null) {
            throw branchNotFound();
        }
        return updated;
    }

    // Tải tài khoản ngân hàng mặc định từ document nhà hàng
    private Restaurant loadRestaurantBank(String restaurantId) {
        Query filter = query(where("id").is(restaurantId));
        filter.fields().include("defaultBankAccount");
        Restaurant restaurant = mongo.findOne(filter, Restaurant.class);
        if (restaurant == null) {
            throw ApiException.notFound("RESTAURANT_NOT_FOUND", "The restaurant was not found.");
        }
        return restaurant;
    }

    // Kiểm tra chuỗi khác null và không chỉ chứa khoảng trắng
    private static boolean hasText(String value) {
        return value != null && !value.isBlank();
    }

    // Tạo bản chụp thông tin tài khoản đã che số để ghi nhật ký hoạt động
    static Map<String, Object> bankSnapshot(BankAccount account) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("Ngân hàng", account == null ? null : account.getBankName());
        snapshot.put("Chủ tài khoản", account == null ? null : account.getAccountName());
        snapshot.put("Số tài khoản", maskedAccountNumber(account == null ? null : account.getAccountNumber()));
        snapshot.put("Đã cấu hình mã PIN", account != null && hasText(account.getBankPin()));
        snapshot.put("Đã cấu hình Casso", account != null && CassoTokenEncryptionService.hasEncryptedToken(account));
        return snapshot;
    }

    // Che số tài khoản chỉ giữ lại 4 chữ số cuối
    private static String maskedAccountNumber(String number) {
        if (number == null || number.isBlank()) return null;
        String digits = number.replaceAll("\\s+", "");
        return "••••" + digits.substring(Math.max(0, digits.length() - 4));
    }

    // Tạo ngoại lệ không tìm thấy chi nhánh
    private static ApiException branchNotFound() {
        return ApiException.notFound("BRANCH_NOT_FOUND", "The branch was not found.");
    }

    public record EffectiveBankAccount(String restaurantId, String branchId, BankAccountSource source,
                                       BankAccount account) {
        // Trả về chuỗi mô tả thông tin ngân hàng hiệu lực mà không lộ dữ liệu nhạy cảm
        @Override
        public String toString() {
            return "EffectiveBankAccount[restaurantId=" + restaurantId + ", branchId=" + branchId
                    + ", source=" + source + "]";
        }
    }
}
