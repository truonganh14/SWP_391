package com.dineaura.payment;

import com.dineaura.branch.Branch;
import com.dineaura.branch.BranchRepository;
import com.dineaura.restaurant.BankAccount;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantRepository;
import com.dineaura.security.AuthUser;
import com.dineaura.user.Role;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.URI;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class PaymentBankServiceTest {
    private final PaymentAccess access = mock(PaymentAccess.class);
    private final RestaurantRepository restaurants = mock(RestaurantRepository.class);
    private final BranchRepository branches = mock(BranchRepository.class);
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final PaymentBankService service = new PaymentBankService(access, restaurants, branches, mongo);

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

    @Test
    void encryptsCassoTokenAndOmitsItFromJson() throws Exception {
        var owner = new AuthUser("owner", "", "", Role.OWNER, "tenant", null);
        when(access.restaurant(owner)).thenReturn(new Restaurant());
        ReflectionTestUtils.setField(service, "masterKey", "ab".repeat(32));

        service.save(owner, null, new PaymentBankService.Input(
                "970436", "Demo bank", "DEMO", "123456", "signed-key"));
        var captured = ArgumentCaptor.forClass(Update.class);
        verify(mongo).updateFirst(any(Query.class), captured.capture(), eq(Restaurant.class));
        BankAccount saved = captured.getValue().getUpdateObject().get("$set", org.bson.Document.class)
                .get("defaultBankAccount", BankAccount.class);
        assertThat(saved.getCassoSecretToken()).isNotBlank().isNotEqualTo("signed-key");
        assertThat(service.secret(saved)).isEqualTo("signed-key");
        assertThat(new ObjectMapper().writeValueAsString(saved))
                .doesNotContain("cassoSecretToken", "authTag", "signed-key", saved.getCassoSecretToken());
    }

    private static BankAccount account(String number) {
        var account = new BankAccount();
        account.setBankPin("970436");
        account.setAccountNumber(number);
        return account;
    }
}
