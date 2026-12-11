package com.dineaura.payment;

import com.dineaura.common.GlobalExceptionHandler;
import com.dineaura.customer.GuestPrincipal;
import com.dineaura.customer.GuestTokenService;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.util.Optional;

import static org.mockito.Mockito.*;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

class GuestPaymentStatusTest {
    @Test
    void guestSeesSettledStatusAndCannotReadAnotherSessionsPayment() throws Exception {
        var tokens = mock(GuestTokenService.class);
        var payments = mock(PaymentRepository.class);
        var queries = new PaymentQueryService(null, null, payments, null);
        var mvc = MockMvcBuilders.standaloneSetup(new GuestPaymentController(tokens, queries))
                .setControllerAdvice(new GlobalExceptionHandler()).build();
        var attempt = new Payment();
        attempt.setSessionId("session");
        var paid = new Payment();
        paid.setPaymentSuccess(true);
        paid.setAmount(99_000d);

        when(tokens.parse("guest-token")).thenReturn(new GuestPrincipal("guest", "Demo", "session", false));
        when(tokens.parse("other-token")).thenReturn(new GuestPrincipal("other", "Other", "another-session", false));
        when(payments.findById("transfer")).thenReturn(Optional.of(attempt));
        when(payments.findFirstBySessionIdAndPaymentSuccessTrueOrderByPaidAtDesc("session"))
                .thenReturn(Optional.of(paid));

        mvc.perform(get("/api/customer/checkout/transfer").header("Authorization", "Bearer guest-token"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.paymentSuccess").value(true))
                .andExpect(jsonPath("$.data.amount").value(99_000));
        mvc.perform(get("/api/customer/checkout/transfer").header("Authorization", "Bearer other-token"))
                .andExpect(status().isNotFound());
    }
}
