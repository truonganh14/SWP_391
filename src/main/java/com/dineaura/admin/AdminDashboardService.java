package com.dineaura.admin;

import com.dineaura.plan.Plan;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantStatus;
import com.dineaura.restaurant.SubscriptionBilling;
import com.dineaura.user.Role;
import com.dineaura.user.User;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

/** WF1 - Vai so lieu tong cho dashboard admin (sheet: "lam gon"). */
@Service
@RequiredArgsConstructor
public class AdminDashboardService {
    /** Ngay doanh thu tinh theo gio Viet Nam de "hom nay" khop voi nguoi dung. */
    static final ZoneId BUSINESS_ZONE = ZoneId.of("Asia/Ho_Chi_Minh");
    private final MongoTemplate mongo;

    public Map<String, Object> summary() {
        Instant now = Instant.now();
        Map<String, Object> restaurants = new LinkedHashMap<>();
        restaurants.put("total", count(new Criteria(), Restaurant.class));
        restaurants.put("active", count(where("status").is(RestaurantStatus.active), Restaurant.class));
        restaurants.put("locked", count(where("status").is(RestaurantStatus.inactive), Restaurant.class));
        restaurants.put("newLast30Days",
                count(where("createdAt").gte(now.minus(Duration.ofDays(30))), Restaurant.class));

        Map<String, Object> plans = new LinkedHashMap<>();
        plans.put("active", count(where("subscriptionExpireTime").gt(now), Restaurant.class));
        plans.put("expiringIn7Days", count(where("subscriptionExpireTime").gt(now)
                .lte(now.plus(Duration.ofDays(7))), Restaurant.class));
        plans.put("expired", count(where("subscriptionExpireTime").lte(now), Restaurant.class));
        plans.put("none", count(where("subscriptionExpireTime").isNull(), Restaurant.class));
        plans.put("byPlan", mongo.find(query(new Criteria()).with(Sort.by("order")), Plan.class).stream()
                .map(p -> Map.<String, Object>of("id", p.getId(), "name", p.getName() == null ? "" : p.getName(),
                        "restaurants", count(where("subscriptionId").is(p.getId())
                                .and("subscriptionExpireTime").gt(now), Restaurant.class),
                        "expired", count(where("subscriptionId").is(p.getId())
                                .and("subscriptionExpireTime").lte(now), Restaurant.class)))
                .toList());

        Map<String, Object> users = new LinkedHashMap<>();
        users.put("total", count(new Criteria(), User.class));
        users.put("active", count(where("status").is(User.STATUS_ACTIVE), User.class));
        users.put("banned", count(where("status").is(User.STATUS_BANNED), User.class));
        users.put("inactive", count(where("status").is(User.STATUS_INACTIVE), User.class));
        Map<String, Long> byRole = new LinkedHashMap<>();
        for (Role role : Role.values()) byRole.put(role.name(), count(where("role").is(role), User.class));
        users.put("byRole", byRole);

        List<Map<String, Object>> expiring = mongo.find(query(where("subscriptionExpireTime").gt(now)
                        .lte(now.plus(Duration.ofDays(7)))).with(Sort.by("subscriptionExpireTime")).limit(5),
                Restaurant.class).stream().map(r -> Map.<String, Object>of("id", r.getId(),
                "name", r.getName() == null ? "" : r.getName(), "subscriptionExpireTime", r.getSubscriptionExpireTime()))
                .toList();

        Map<String, Object> body = new LinkedHashMap<>();
        body.put("restaurants", restaurants);
        body.put("plans", plans);
        body.put("users", users);
        body.put("revenue", revenue(now));
        body.put("expiringSoon", expiring);
        return body;
    }

    /**
     * Doanh thu ban goi dich vu = tong amount cac khoan thanh toan da xac nhan (restaurants.subscriptionPayments)
     * trong hom nay / 7 ngay / 30 ngay gan nhat (tinh ca hom nay, theo gio Viet Nam).
     */
    Map<String, Object> revenue(Instant now) {
        LocalDate today = now.atZone(BUSINESS_ZONE).toLocalDate();
        Instant startToday = today.atStartOfDay(BUSINESS_ZONE).toInstant();
        Instant start7 = today.minusDays(6).atStartOfDay(BUSINESS_ZONE).toInstant();
        Instant start30 = today.minusDays(29).atStartOfDay(BUSINESS_ZONE).toInstant();
        List<SubscriptionBilling.Paid> paid = mongo.find(query(where("subscriptionPayments")
                        .elemMatch(where("paidAt").gte(start30))), Restaurant.class).stream()
                .flatMap(r -> r.getSubscriptionPayments() == null ? java.util.stream.Stream.<SubscriptionBilling.Paid>empty()
                        : r.getSubscriptionPayments().stream())
                .filter(p -> p.paidAt() != null && !p.paidAt().isBefore(start30) && !p.paidAt().isAfter(now))
                .toList();
        Map<String, Object> out = new LinkedHashMap<>();
        out.put("today", total(paid, startToday));
        out.put("last7Days", total(paid, start7));
        out.put("last30Days", total(paid, start30));
        return out;
    }

    private static Map<String, Object> total(List<SubscriptionBilling.Paid> paid, Instant from) {
        var inRange = paid.stream().filter(p -> !p.paidAt().isBefore(from)).toList();
        return Map.of("amount", inRange.stream().mapToLong(SubscriptionBilling.Paid::amount).sum(),
                "payments", (long) inRange.size());
    }

    private long count(Criteria c, Class<?> type) {
        return mongo.count(query(c), type);
    }
}
