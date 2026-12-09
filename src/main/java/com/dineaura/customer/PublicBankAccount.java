package com.dineaura.customer;

import com.dineaura.common.BankAccount;

/**
 * Tai khoan nhan tien hien cho khach (de tao ma VietQR). common.BankAccount an accountNumber (WRITE_ONLY)
 * va token Casso, nen API phia khach tra ban rut gon nay: co so tai khoan, khong co token.
 */
public record PublicBankAccount(String bankPin, String bankName, String accountName, String accountNumber) {
    public static PublicBankAccount of(BankAccount account) {
        return account == null ? null : new PublicBankAccount(account.getBankPin(), account.getBankName(),
                account.getAccountName(), account.getAccountNumber());
    }
}
