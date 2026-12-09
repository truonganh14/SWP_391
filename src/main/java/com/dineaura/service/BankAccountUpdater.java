package com.dineaura.service;

import com.dineaura.dto.request.BranchPayload;
import com.dineaura.dto.response.BankAccountView;
import com.dineaura.model.BankAccount;
import com.dineaura.security.SecretCipher;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Ghi tai khoan ngan hang cua nha hang / chi nhanh: truong nao gui len thi doi, truong vang mat giu nguyen;
 * token webhook Casso duoc ma hoa (AES-GCM, giong backend Express cu) truoc khi luu va khong bao gio tra lai.
 */
@Component
@RequiredArgsConstructor
public class BankAccountUpdater {
    private final SecretCipher cipher;

    /** Tra ve tai khoan sau khi ap dung {@code bp} (tao moi neu {@code existing} la null). */
    public BankAccount apply(BankAccount existing, BranchPayload.BankPayload bp) {
        BankAccount account = existing != null ? existing : new BankAccount();
        if (bp.bankName() != null) account.setBankName(bp.bankName());
        if (bp.bankPin() != null) account.setBankPin(bp.bankPin());
        if (bp.accountName() != null) account.setAccountName(bp.accountName());
        if (bp.accountNumber() != null) account.setAccountNumber(bp.accountNumber());
        // Frontend co the gui lai gia tri che "********" da doc ve: khong ma hoa de len token that.
        if (bp.cassoSecretToken() != null && !BankAccountView.MASK.equals(bp.cassoSecretToken())) {
            SecretCipher.Sealed sealed = cipher.encrypt(bp.cassoSecretToken());
            account.setCassoSecretToken(sealed.encrypted());
            account.setIv(sealed.iv());
            account.setAuthTag(sealed.tag());
        }
        return account;
    }
}
