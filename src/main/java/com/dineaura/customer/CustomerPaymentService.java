package com.dineaura.customer;

import com.dineaura.branch.Branch;
import com.dineaura.branch.BranchRepository;
import com.dineaura.common.ApiException;
import com.dineaura.customer.dto.PayOnlineRequest;
import com.dineaura.order.OrderRepository;
import com.dineaura.payment.Payment;
import com.dineaura.payment.PaymentRepository;
import com.dineaura.common.BankAccount;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.util.HexFormat;
import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Khach thanh toan online: tao Payment (chua thanh cong) voi noi dung chuyen khoan rieng,
 * tra ve tai khoan nhan tien de frontend hien VietQR. Doi soat (Casso webhook) thuoc WF5.
 */
@Service
@RequiredArgsConstructor
public class CustomerPaymentService {
    private static final SecureRandom RANDOM = new SecureRandom();

    private final GuestSessionRepository sessionRepository;
    private final OrderRepository orderRepository;
    private final PaymentRepository paymentRepository;
    private final RestaurantRepository restaurantRepository;
    private final BranchRepository branchRepository;

    public Map<String, Object> payOnline(GuestPrincipal guest, PayOnlineRequest req) {
        GuestSession session = sessionRepository.findById(guest.sessionId())
                .filter(s -> req.restaurantId().equals(s.getRestaurantId())
                        && req.branchId().equals(s.getBranchId())
                        && req.tableId().equals(s.getTableId()))
                .orElseThrow(() -> ApiException.notFound("SESSION_NOT_FOUND", "Session not found"));

        double amount = orderRepository.findByGuestSessionIdAndIsPaidFalse(session.getId()).stream()
                .mapToDouble(o -> o.getTotal() == null ? 0 : o.getTotal()).sum();
        if (amount <= 0) {
            throw ApiException.badRequest("ORDER_ITEM_NOT_FOUND", "No order found");
        }

        Payment payment = new Payment();
        payment.setRestaurantId(session.getRestaurantId());
        payment.setBranchId(session.getBranchId());
        payment.setSessionId(session.getId());
        payment.setMethod(Payment.METHOD_ONLINE);
        payment.setPaymentSuccess(false);
        payment.setAmount(amount);
        payment.setOnlineBankingDescription(transferCode());
        payment = paymentRepository.save(payment);

        BankAccount branchAccount = branchRepository.findById(session.getBranchId())
                .map(Branch::getCustomBankAccount).orElse(null);
        BankAccount account = branchAccount != null && branchAccount.hasBankPin() ? branchAccount
                : restaurantRepository.findById(session.getRestaurantId())
                .map(Restaurant::getDefaultBankAccount).orElse(null);

        Map<String, Object> bankInfo = null;
        if (account != null) {
            bankInfo = new LinkedHashMap<>();
            bankInfo.put("bankPin", account.getBankPin());
            bankInfo.put("bankName", account.getBankName());
            bankInfo.put("accountName", account.getAccountName());
            bankInfo.put("accountNumber", account.getAccountNumber());
        }

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("payment", payment);
        data.put("bankAccount", bankInfo);
        return data;
    }

    /** "DA" + 10 ky tu hex in hoa, giong generateTransferCode cua backend cu. */
    static String transferCode() {
        byte[] bytes = new byte[5];
        RANDOM.nextBytes(bytes);
        return "DA" + HexFormat.of().withUpperCase().formatHex(bytes);
    }
}
