package com.dineaura.payment;

import com.dineaura.branch.Branch;
import com.dineaura.branch.BranchRepository;
import com.dineaura.common.BankAccount;
import com.dineaura.restaurant.DefaultBankAccount;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantRepository;
import com.dineaura.security.CassoTokenEncryptionService;
import org.junit.jupiter.api.Test;

import java.net.URI;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class PaymentBankServiceTest {
    private final RestaurantRepository restaurants = mock(RestaurantRepository.class);
    private final BranchRepository branches = mock(BranchRepository.class);
    private final PaymentBankService service = new PaymentBankService(restaurants, branches,
            mock(CassoTokenEncryptionService.class));

    @Test
    void prefersBranchBankAndBuildsVietQrWithTheInvoiceAmount() {
        Payment payment = new Payment();
        payment.setRestaurantId("tenant");
        payment.setBranchId("branch");
        payment.setAmount(99_000d);
        payment.setOnlineBankingDescription("DAABCDEF1234");

        Restaurant restaurant = new Restaurant();
        restaurant.setDefaultBankAccount(account("111111"));
        Branch branch = new Branch();
        branch.setRestaurantId("tenant");
        branch.setCustomBankAccount(account("222222"));
        when(branches.findById("branch")).thenReturn(Optional.of(branch));
        when(restaurants.findById("tenant")).thenReturn(Optional.of(restaurant));

        URI qr = URI.create(service.qr(payment, service.receivingAccount(payment)));
        assertThat(qr.getPath()).isEqualTo("/image/970436-222222-compact2.svg");
        assertThat(qr.getQuery()).contains("amount=99000", "addInfo=DAABCDEF1234");
        branch.setCustomBankAccount(null);
        assertThat(service.receivingAccount(payment).getAccountNumber()).isEqualTo("111111");
    }

    private static DefaultBankAccount account(String number) {
        var account = new DefaultBankAccount();
        account.setBankPin("970436");
        account.setAccountNumber(number);
        return account;
    }
}
