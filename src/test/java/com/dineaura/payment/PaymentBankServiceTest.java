package com.dineaura.payment;

import com.dineaura.branch.BankAccountSource;
import com.dineaura.branch.BranchBankAccountService;
import com.dineaura.common.ApiException;
import com.dineaura.common.BankAccount;
import com.dineaura.security.CassoTokenEncryptionService;
import org.junit.jupiter.api.Test;

import java.net.URI;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatExceptionOfType;
import static org.mockito.Mockito.*;

class PaymentBankServiceTest {
    private final BranchBankAccountService banks = mock(BranchBankAccountService.class);
    private final PaymentBankService service = new PaymentBankService(banks, mock(CassoTokenEncryptionService.class));

    @Test
    void usesEffectiveAccountAndBuildsVietQrWithTheInvoiceAmount() {
        Payment payment = new Payment();
        payment.setRestaurantId("tenant");
        payment.setBranchId("branch");
        payment.setAmount(99_000d);
        payment.setOnlineBankingDescription("DAABCDEF1234");

        var account = new BankAccount();
        account.setBankPin("970436");
        account.setAccountNumber("222222");
        when(banks.resolveEffective("tenant", "branch")).thenReturn(
                new BranchBankAccountService.EffectiveBankAccount("tenant", "branch", BankAccountSource.CUSTOM, account));

        URI qr = URI.create(service.qr(payment, service.receivingAccount(payment)));
        assertThat(qr.getPath()).isEqualTo("/image/970436-222222-compact2.svg");
        assertThat(qr.getQuery()).contains("amount=99000", "addInfo=DAABCDEF1234");
    }

    @Test
    void failsWhenBranchHasNoReceivingAccount() {
        Payment payment = new Payment();
        payment.setRestaurantId("tenant");
        payment.setBranchId("branch");
        when(banks.resolveEffective("tenant", "branch")).thenReturn(
                new BranchBankAccountService.EffectiveBankAccount("tenant", "branch", BankAccountSource.NONE, null));

        assertThatExceptionOfType(ApiException.class)
                .isThrownBy(() -> service.receivingAccount(payment))
                .extracting(ApiException::getErrorCode).isEqualTo("BANK_NOT_CONFIGURED");
    }
}
