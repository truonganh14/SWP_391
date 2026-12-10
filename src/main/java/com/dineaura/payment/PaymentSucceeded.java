package com.dineaura.payment;

import java.time.Instant;

/** Kết quả thanh toán bàn cho WF2 và WF4. */
public record PaymentSucceeded(String paymentId, String paymentType, String restaurantId,
                               String branchId, String sessionId,
                               long amount, Instant paidAt, Invoice invoice) {}
