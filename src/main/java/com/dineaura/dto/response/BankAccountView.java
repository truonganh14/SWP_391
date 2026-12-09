package com.dineaura.dto.response;

import com.dineaura.model.BankAccount;

/**
 * Tai khoan ngan hang tra ve cho frontend. Khong bao gio tra token Casso that: neu da cau hinh thi tra
 * "cassoSecretToken": "********" de frontend biet la "da cau hinh" (frontend kiem tra truong nay).
 */
public record BankAccountView(
        String bankName,
        String bankPin,
        String accountName,
        String accountNumber,
        boolean cassoConfigured,
        String cassoSecretToken
) {
    public static final String MASK = "********";

    /** null neu chua co tai khoan nao. */
    public static BankAccountView from(BankAccount b) {
        if (b == null) return null;
        boolean configured = b.getCassoSecretToken() != null && !b.getCassoSecretToken().isBlank();
        return new BankAccountView(b.getBankName(), b.getBankPin(), b.getAccountName(), b.getAccountNumber(),
                configured, configured ? MASK : null);
    }
}
