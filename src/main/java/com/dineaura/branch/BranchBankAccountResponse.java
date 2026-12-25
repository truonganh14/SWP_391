package com.dineaura.branch;

import com.dineaura.common.BankAccount;
import com.dineaura.security.CassoTokenEncryptionService;
import io.swagger.v3.oas.annotations.media.Schema;

public record BranchBankAccountResponse(
        @Schema(example = "6748762d9758a962e4dfbd81") String branchId,
        BankAccountSource source,
        boolean hasCustomBankAccount,
        boolean usingDefaultBankAccount,
        boolean configured,
        AccountSummary effectiveAccount,
        AccountSummary customAccount,
        AccountSummary defaultAccount) {

    // Tạo phản hồi tổng hợp tài khoản riêng, mặc định và nguồn áp dụng cho chi nhánh
    public static BranchBankAccountResponse of(String branchId, BankAccount custom, BankAccount restaurantDefault) {
        AccountSummary customSummary = AccountSummary.from(custom);
        AccountSummary defaultSummary = AccountSummary.from(restaurantDefault);
        boolean hasCustom = customSummary != null;
        BankAccountSource source;
        AccountSummary effective;
        if (hasCustom) {
            source = BankAccountSource.CUSTOM;
            effective = customSummary;
        } else if (defaultSummary != null) {
            source = BankAccountSource.INHERITED;
            effective = defaultSummary;
        } else {
            source = BankAccountSource.NONE;
            effective = null;
        }
        return new BranchBankAccountResponse(branchId, source, hasCustom,
                source == BankAccountSource.INHERITED, source != BankAccountSource.NONE,
                effective, customSummary, defaultSummary);
    }

    public record AccountSummary(
            @Schema(example = "Ngân hàng chi nhánh mẫu") String bankName,
            @Schema(example = "NGUYEN VAN B") String accountName,
            @Schema(example = "970415") String bankPin,
            @Schema(example = "****3210") String maskedAccountNumber,
            @Schema(description = "Recognized encrypted Casso token is present. Does not validate with Casso.")
            boolean cassoConfigured) {

        // Chuyển tài khoản ngân hàng sang bản tóm tắt đã che số tài khoản và ẩn token Casso
        static AccountSummary from(BankAccount account) {
            if (!BranchBankAccountService.isConfigured(account)) {
                return null;
            }
            String number = account.getAccountNumber();
            String masked = number == null || number.isBlank() ? null : "****";
            if (number != null && number.matches("[0-9]{6,20}")) {
                masked += number.substring(number.length() - 4);
            }
            String bin = account.getBankPin();
            return new AccountSummary(account.getBankName(), account.getAccountName(),
                    bin != null && bin.matches("[0-9]{6}") ? bin : null,
                    masked, CassoTokenEncryptionService.hasEncryptedToken(account));
        }
    }
}
