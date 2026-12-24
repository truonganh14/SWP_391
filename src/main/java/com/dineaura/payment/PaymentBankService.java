package com.dineaura.payment;

import com.dineaura.branch.BranchBankAccountService;
import com.dineaura.common.ApiException;
import com.dineaura.common.BankAccount;
import com.dineaura.security.CassoTokenEncryptionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

@Service
@RequiredArgsConstructor
class PaymentBankService {
    private final BranchBankAccountService banks;
    private final CassoTokenEncryptionService encryption;

    // Lấy tài khoản nhận tiền hiệu lực của chi nhánh hoặc nhà hàng và kiểm tra hợp lệ
    BankAccount receivingAccount(Payment payment) {
        BankAccount account = banks.resolveEffective(payment.getRestaurantId(), payment.getBranchId()).account();
        if (account == null || !account.hasBankPin() || !account.getBankPin().matches("[a-zA-Z0-9]{2,20}")
                || account.getAccountNumber() == null || !account.getAccountNumber().matches("[0-9]{3,20}")) {
            throw ApiException.conflict("BANK_NOT_CONFIGURED", "Chưa cấu hình tài khoản nhận chuyển khoản.");
        }
        return account;
    }

    // Giải mã khóa bí mật Casso của tài khoản nhận tiền
    String secret(BankAccount account) {
        return encryption.decrypt(account);
    }

    // Tạo đường dẫn ảnh mã VietQR thanh toán theo số tiền và nội dung chuyển khoản
    String qr(Payment payment, BankAccount account) {
        return UriComponentsBuilder.fromUriString("https://img.vietqr.io/image")
                .pathSegment(account.getBankPin() + "-" + account.getAccountNumber() + "-compact2.svg")
                .queryParam("amount", payment.getAmount().longValue())
                .queryParam("addInfo", payment.getOnlineBankingDescription())
                .queryParam("accountName", "{name}").encode()
                .buildAndExpand(account.getAccountName() == null ? "" : account.getAccountName()).toUriString();
    }
}
