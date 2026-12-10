package com.dineaura.customer;

import com.dineaura.common.ApiException;
import com.dineaura.customer.dto.PayOnlineRequest;
import com.dineaura.payment.PaymentLifecycleService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class CustomerPaymentService {
    private final GuestSessionRepository sessionRepository;
    private final PaymentLifecycleService payments;

    public Map<String, Object> payOnline(GuestPrincipal guest, PayOnlineRequest req) {
        GuestSession session = sessionRepository.findById(guest.sessionId())
                .filter(s -> req.restaurantId().equals(s.getRestaurantId())
                        && req.branchId().equals(s.getBranchId())
                        && req.tableId().equals(s.getTableId()))
                .orElseThrow(() -> ApiException.notFound("SESSION_NOT_FOUND", "Session not found"));
        var checkout = payments.orderCheckout(session);
        Map<String, Object> data = new LinkedHashMap<>();
        data.put("payment", checkout.payment());
        data.put("bankAccount", checkout.bankAccount());
        data.put("qrUrl", checkout.qrUrl());
        return data;
    }
}
