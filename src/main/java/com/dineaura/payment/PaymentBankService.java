package com.dineaura.payment;

import com.dineaura.branch.Branch;
import com.dineaura.branch.BranchRepository;
import com.dineaura.common.ApiException;
import com.dineaura.common.BankAccount;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantRepository;
import com.dineaura.security.CassoTokenEncryptionService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

@Service
@RequiredArgsConstructor
class PaymentBankService {
    private final RestaurantRepository restaurants;
    private final BranchRepository branches;
    private final CassoTokenEncryptionService encryption;

    BankAccount receivingAccount(Payment payment) {
        BankAccount account = branches.findById(payment.getBranchId())
                .filter(branch -> payment.getRestaurantId().equals(branch.getRestaurantId()))
                .map(Branch::getCustomBankAccount).orElse(null);
        if (account == null || !account.hasBankPin()) {
            account = restaurants.findById(payment.getRestaurantId())
                    .map(Restaurant::getDefaultBankAccount).orElse(null);
        }
        if (account == null || !account.hasBankPin() || !account.getBankPin().matches("[a-zA-Z0-9]{2,20}")
                || account.getAccountNumber() == null || !account.getAccountNumber().matches("[0-9]{3,20}")) {
            throw ApiException.conflict("BANK_NOT_CONFIGURED", "Chưa cấu hình tài khoản nhận chuyển khoản.");
        }
        return account;
    }

    String secret(BankAccount account) {
        return encryption.decrypt(account);
    }

    String qr(Payment payment, BankAccount account) {
        return UriComponentsBuilder.fromUriString("https://img.vietqr.io/image")
                .pathSegment(account.getBankPin() + "-" + account.getAccountNumber() + "-compact2.svg")
                .queryParam("amount", payment.getAmount().longValue())
                .queryParam("addInfo", payment.getOnlineBankingDescription())
                .queryParam("accountName", "{name}").encode()
                .buildAndExpand(account.getAccountName() == null ? "" : account.getAccountName()).toUriString();
    }
}
