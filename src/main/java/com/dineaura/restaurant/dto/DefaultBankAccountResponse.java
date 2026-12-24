package com.dineaura.restaurant.dto;

import com.dineaura.restaurant.DefaultBankAccount;
import com.dineaura.security.CassoTokenEncryptionService;
import io.swagger.v3.oas.annotations.media.Schema;

public record DefaultBankAccountResponse(String bankName, String accountName, String bankPin,
        @Schema(example = "****7890") String maskedAccountNumber,
        @Schema(description = "Recognized encrypted token is present. Does not validate the token with Casso.")
        boolean cassoConfigured) {

    // Chuyển tài khoản ngân hàng mặc định sang phản hồi đã che số tài khoản và ẩn token Casso
    public static DefaultBankAccountResponse from(DefaultBankAccount account) {
        if (account == null) return null;
        String number = account.getAccountNumber();
        String masked = number == null || number.isBlank() ? null : "****";
        if (number != null && number.matches("[0-9]{6,20}")) masked += number.substring(number.length() - 4);
        String bin = account.getBankPin();
        return new DefaultBankAccountResponse(account.getBankName(), account.getAccountName(),
                bin != null && bin.matches("[0-9]{6}") ? bin : null,
                masked, CassoTokenEncryptionService.hasEncryptedToken(account));
    }
}
