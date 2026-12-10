package com.dineaura.payment;

import org.springframework.data.mongodb.repository.MongoRepository;

import java.util.List;
import java.util.Optional;

public interface PaymentRepository extends MongoRepository<Payment, String>, PaymentIndexes {
    Optional<Payment> findFirstBySessionIdAndPaymentSuccessTrueOrderByPaidAtDesc(String sessionId);

    boolean existsBySessionIdAndPaymentSuccessTrue(String sessionId);

    Optional<Payment> findFirstByOnlineBankingDescription(String code);

    List<Payment> findTop50ByPaymentTypeAndHandoffPendingTrueOrderByPaidAtAsc(String paymentType);
}
