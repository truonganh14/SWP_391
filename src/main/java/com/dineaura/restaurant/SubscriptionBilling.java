package com.dineaura.restaurant;

import com.dineaura.branch.Branch;
import com.dineaura.common.ApiException;
import com.dineaura.plan.Plan;
import com.dineaura.plan.PlanService;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;
import org.springframework.web.util.UriComponentsBuilder;

import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@Service
@RequiredArgsConstructor
public class SubscriptionBilling {
    private final MongoTemplate mongo;
    private final PlanService plans;
    private final PlatformBillingConfig platform;


    public record Pending(String code, String planId, String planName, int months, long amount, Instant createdAt,
                          String bankBin, String accountNumber, String accountName) {}
    public record Paid(String code, String planName, int months, long amount, Instant paidAt, Instant expiresAt,
                       long gatewayId) {}
    public record Checkout(String code, String planName, int months, long amount, String qrUrl) {}
    public record View(Checkout pending, List<Paid> history) {}

    View view(Restaurant restaurant) {
        var history = restaurant.getSubscriptionPayments();
        return new View(checkout(restaurant.getSubscriptionCheckout()), history == null ? List.of() : history);
    }

    Checkout begin(Restaurant restaurant, String planId, int months) {
        if (!restaurant.active()) throw ApiException.forbidden("Nhà hàng đang bị khóa.");
        var pending = restaurant.getSubscriptionCheckout();
        if (pending != null) return existing(pending, planId, months);
        var account = platform.effective();
        if (!account.configured()) {
            throw ApiException.conflict("BILLING_NOT_CONFIGURED", "Nền tảng chưa cấu hình tài khoản nhận tiền. Vui lòng liên hệ quản trị viên.");
        }
        String current = restaurant.getSubscriptionId();
        boolean renewal = planId.equals(current);
        if (plans.isTrialPlan(planId) || (!renewal && current != null && !plans.isTrialPlan(current))) {
            throw ApiException.conflict("PLAN_NOT_AVAILABLE", "Chỉ có thể gia hạn gói đã đăng ký.");
        }
        Plan plan = plans.require(planId);
        if (Boolean.FALSE.equals(plan.getIsActive()) && !renewal) {
            throw ApiException.conflict("PLAN_NOT_AVAILABLE", "Gói này đã ngừng bán.");
        }
        var prices = plan.getPrice() == null ? List.<Plan.Price>of() : plan.getPrice();
        long amount = prices.stream()
                .filter(price -> Objects.equals(price.getNumberOfMonths(), months))
                .map(Plan.Price::getPrice).filter(Objects::nonNull).findFirst().orElse(0L);
        if (amount <= 0) throw ApiException.badRequest("INVALID_PLAN_TERM", "Kỳ thanh toán đã chọn không có mức giá hợp lệ.");
        long branches = mongo.count(query(where("restaurantId").is(restaurant.getId()).and("isDeleted").ne(true)), Branch.class);
        if (plan.getNumberOfBranch() != null && branches > plan.getNumberOfBranch()) {
            throw ApiException.conflict("PLAN_BRANCH_LIMIT", "Số chi nhánh hiện tại vượt hạn mức của gói.");
        }
        var order = new Pending("SUB" + new ObjectId().toHexString().toUpperCase(Locale.ROOT),
                planId, plan.getName(), months, amount, Instant.now(), account.bankBin(), account.accountNumber(), account.accountName());
        var filter = query(where("id").is(restaurant.getId()).and("ownerId").is(restaurant.getOwnerId())
                .and("status").is("active").and("subscriptionId").is(current).and("subscriptionCheckout").isNull());
        var updated = mongo.findAndModify(filter, Update.update("subscriptionCheckout", order).currentDate("updatedAt"),
                FindAndModifyOptions.options().returnNew(true), Restaurant.class);
        if (updated != null) return checkout(order);
        var latest = mongo.findById(restaurant.getId(), Restaurant.class);
        if (latest != null && latest.active() && latest.getSubscriptionCheckout() != null) {
            return existing(latest.getSubscriptionCheckout(), planId, months);
        }
        throw ApiException.conflict("PLAN_CHANGED", "Thông tin gói đã thay đổi. Hãy tải lại trang.");
    }

    boolean confirm(String code, long gatewayId, long amount, String account) {
        var restaurant = mongo.findOne(query(where("subscriptionCheckout.code").is(code)), Restaurant.class);
        if (restaurant == null) return wasPaid(code, gatewayId);
        Pending pending = restaurant.getSubscriptionCheckout();
        if (pending.amount() != amount || !pending.accountNumber().equals(account)) {
            throw ApiException.conflict("SUBSCRIPTION_PAYMENT_MISMATCH", "Số tiền hoặc tài khoản nhận không khớp yêu cầu.");
        }
        mongo.indexOps(Restaurant.class).ensureIndex(new Index().on("subscriptionPayments.gatewayId", Sort.Direction.ASC)
                .unique().sparse().named("subscription_gateway_unique"));
        Instant now = Instant.now();
        Instant expiry = restaurant.getSubscriptionExpireTime();
        Instant start = pending.planId().equals(restaurant.getSubscriptionId()) && expiry != null && expiry.isAfter(now)
                ? expiry : now;
        Instant end = start.atOffset(ZoneOffset.UTC).plusMonths(pending.months()).toInstant();
        var filter = query(where("id").is(restaurant.getId()).and("subscriptionCheckout.code").is(code)
                .and("subscriptionPayments.gatewayId").ne(gatewayId));
        var update = Update.update("subscriptionId", pending.planId()).set("subscriptionPurchasedDate", now)
                .set("subscriptionExpireTime", end).unset("subscriptionCheckout").unset("waitForSubscription")
                .push("subscriptionPayments", new Paid(code, pending.planName(), pending.months(), amount, now, end, gatewayId))
                .currentDate("updatedAt");
        try {
            if (mongo.updateFirst(filter, update, Restaurant.class).getModifiedCount() == 1) return true;
        } catch (DuplicateKeyException ignored) {
            // A gateway transaction may only settle one checkout, even across different restaurants.
        }
        if (wasPaid(code, gatewayId)) return true;
        throw ApiException.conflict("SUBSCRIPTION_PAYMENT_DUPLICATE", "Giao dịch đã được xử lý cho yêu cầu khác.");
    }

    /** ADMIN xac nhan thu cong da nhan tien (khi chua dung Casso). gatewayId am = giao dich thu cong, khong trung Casso. */
    boolean confirmManual(String code) {
        var restaurant = mongo.findOne(query(where("subscriptionCheckout.code").is(code)), Restaurant.class);
        if (restaurant == null) return false;
        Pending pending = restaurant.getSubscriptionCheckout();
        long gatewayId = -(System.currentTimeMillis() * 1000 + java.util.concurrent.ThreadLocalRandom.current().nextInt(1000));
        return confirm(code, gatewayId, pending.amount(), pending.accountNumber());
    }

    /** ADMIN huy yeu cau chuyen khoan dang cho (khach khong chuyen / sai). Chu nha hang co the tao yeu cau moi. */
    boolean cancelPending(String code) {
        return mongo.updateFirst(query(where("subscriptionCheckout.code").is(code)),
                new Update().unset("subscriptionCheckout").currentDate("updatedAt"), Restaurant.class).getModifiedCount() == 1;
    }

    List<Restaurant> pendingCheckouts() {
        return mongo.find(query(where("subscriptionCheckout").ne(null)).with(Sort.by("subscriptionCheckout.createdAt")), Restaurant.class);
    }

    private boolean wasPaid(String code, long gatewayId) {
        return mongo.exists(query(where("subscriptionPayments").elemMatch(where("code").is(code)
                .and("gatewayId").is(gatewayId))), Restaurant.class);
    }

    private static Checkout existing(Pending pending, String planId, int months) {
        if (pending.planId().equals(planId) && pending.months() == months) return checkout(pending);
        throw ApiException.conflict("SUBSCRIPTION_PAYMENT_PENDING", "Nhà hàng đang có yêu cầu chuyển khoản chờ xác nhận.");
    }

    private static Checkout checkout(Pending order) {
        if (order == null) return null;
        String url = UriComponentsBuilder.fromUriString("https://img.vietqr.io/image")
                .pathSegment(order.bankBin() + "-" + order.accountNumber() + "-compact2.svg")
                .queryParam("amount", order.amount()).queryParam("addInfo", order.code())
                .queryParam("accountName", "{name}").encode().buildAndExpand(order.accountName()).toUriString();
        return new Checkout(order.code(), order.planName(), order.months(), order.amount(), url);
    }
}
