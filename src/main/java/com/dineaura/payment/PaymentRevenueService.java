package com.dineaura.payment;

import com.dineaura.branch.Branch;
import com.dineaura.common.ApiException;
import com.dineaura.menu.MenuSalesSummary;
import com.dineaura.order.Order;
import com.dineaura.order.OrderItemRepository;
import com.dineaura.order.OrderItemStatus;
import com.dineaura.security.AuthUser;
import com.dineaura.user.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@Service
@RequiredArgsConstructor
class PaymentRevenueService {
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final PaymentAccess access;
    private final MongoTemplate mongo;
    private final OrderItemRepository items;

    record Totals(long revenue, long payments, long cash, long online) {
        Totals include(long amount, String method) {
            return new Totals(revenue + amount, payments + 1,
                    cash + (Payment.METHOD_CASH.equals(method) ? amount : 0),
                    online + (Payment.METHOD_ONLINE.equals(method) ? amount : 0));
        }
    }

    Map<String, Object> report(AuthUser user, String branchId, LocalDate from, LocalDate to) {
        if (!user.is(Role.OWNER, Role.MANAGER)) {
            throw ApiException.forbidden("Bạn không có quyền xem báo cáo doanh thu này.");
        }
        String restaurantId = access.restaurant(user).getId();
        String scopedBranch = user.is(Role.MANAGER) && branchId == null ? user.branchId() : branchId;
        if (user.is(Role.MANAGER) && scopedBranch == null) {
            throw ApiException.forbidden("Tài khoản chưa được gán chi nhánh.");
        }
        if (scopedBranch != null) access.branch(user, scopedBranch);
        if (to.isBefore(from) || ChronoUnit.DAYS.between(from, to) > 366) {
            throw ApiException.badRequest("INVALID_REPORT_RANGE", "Chọn khoảng ngày hợp lệ, tối đa 367 ngày.");
        }

        Criteria filter = where("restaurantId").is(restaurantId).and("paymentSuccess").is(true)
                .and("paymentType").ne(Payment.TYPE_SUBSCRIPTION)
                .and("paidAt").gte(from.atStartOfDay(ZONE).toInstant())
                .lt(to.plusDays(1).atStartOfDay(ZONE).toInstant());
        if (scopedBranch != null) filter.and("branchId").is(scopedBranch);

        Totals zero = new Totals(0, 0, 0, 0);
        Totals total = zero;
        Map<String, Totals> daily = new LinkedHashMap<>();
        Map<String, Totals> branchTotals = new LinkedHashMap<>();
        Map<String, String> branchNames = new LinkedHashMap<>();
        for (Branch branch : mongo.find(query(where("restaurantId").is(restaurantId)), Branch.class)) {
            if (scopedBranch != null && !scopedBranch.equals(branch.getId())) continue;
            branchNames.put(branch.getId(), Objects.requireNonNullElse(branch.getName(), branch.getId()));
            branchTotals.put(branch.getId(), zero);
        }
        MenuSalesSummary products = new MenuSalesSummary();
        try (var stream = mongo.stream(query(filter), Payment.class)) {
            for (var iterator = stream.iterator(); iterator.hasNext();) {
                Payment payment = iterator.next();
                long amount = payment.getAmount() == null ? 0 : Math.round(payment.getAmount());
                total = total.include(amount, payment.getMethod());
                String date = payment.getPaidAt().atZone(ZONE).toLocalDate().toString();
                daily.compute(date, (k, value) -> (value == null ? zero : value).include(amount, payment.getMethod()));
                String branch = Objects.requireNonNullElse(payment.getBranchId(), "unknown");
                branchTotals.compute(branch, (k, value) -> (value == null ? zero : value).include(amount, payment.getMethod()));
                addProducts(products, payment);
            }
        }
        var byBranch = branchTotals.entrySet().stream().map(entry -> Map.of(
                "branchId", entry.getKey(), "name", branchNames.getOrDefault(entry.getKey(), entry.getKey()),
                "totals", entry.getValue())).toList();
        return Map.of("totals", total, "branches", byBranch,
                "daily", new java.util.TreeMap<>(daily), "topProducts", products.topProducts());
    }

    private void addProducts(MenuSalesSummary products, Payment payment) {
        Invoice invoice = payment.getInvoice();
        if (invoice != null) {
            invoice.lines().forEach(line -> products.addPaidLine(line.menuItemId(), line.name(), line.quantity(), line.total()));
        } else if (payment.getSessionId() != null) {
            var orders = mongo.find(query(where("guestSessionId").is(payment.getSessionId())
                    .and("restaurantId").is(payment.getRestaurantId()).and("isPaid").is(true)), Order.class);
            if (orders.isEmpty()) return;
            items.findByOrderIdIn(orders.stream().map(Order::getId).toList()).stream()
                    .filter(item -> !OrderItemStatus.CANCELLED.equals(item.getStatus()))
                    .forEach(item -> products.addPaidLine(item.getMenuItemId(), item.getNameSnapshot(),
                            Objects.requireNonNullElse(item.getQuantity(), 0), item.lineSubtotal() + item.lineTax()));
        }
    }

}
