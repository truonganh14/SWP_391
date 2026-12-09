package com.dineaura.service;

import com.dineaura.dto.response.DashboardView;
import com.dineaura.model.Branch;
import com.dineaura.model.Plan;
import com.dineaura.model.PlanPayment;
import com.dineaura.model.PlanRegistration;
import com.dineaura.model.Restaurant;
import com.dineaura.model.Subscription;
import com.dineaura.model.User;
import com.dineaura.model.enums.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.Aggregation;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.YearMonth;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/** Muc 16: so lieu tong quan cho Super Admin (nha hang, tai khoan, goi, doanh thu, yeu cau cho duyet). */
@Service
@RequiredArgsConstructor
public class DashboardService {
    static final int EXPIRING_WITHIN_DAYS = 7;
    private static final int MONTHS = 6;
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final MongoTemplate mongo;
    private final PlanPaymentService paymentService;
    private final PlanRegistrationService registrationService;

    public DashboardView overview() {
        Instant now = Instant.now();

        long restaurantTotal = mongo.count(new Query(), Restaurant.class);
        long restaurantActive = count(Restaurant.class, Criteria.where("status").is(Restaurant.STATUS_ACTIVE));
        Criteria liveSubscription = Criteria.where("status").is(Subscription.STATUS_ACTIVE).and("endDate").gt(now);
        List<Subscription> activeSubs = findActiveSubscriptions(liveSubscription);
        long restaurantsWithPlan = activeSubs.stream().map(Subscription::getRestaurantId).distinct().count();

        long branchTotal = count(Branch.class, Criteria.where("isDeleted").ne(true));
        long branchActive = count(Branch.class, Criteria.where("isDeleted").ne(true).and("isActive").is(true));

        Map<String, Long> byRole = new LinkedHashMap<>();
        for (Role role : Role.values()) {
            byRole.put(role.name(), count(User.class, Criteria.where("role").is(role.name())));
        }

        Instant soon = now.plus(EXPIRING_WITHIN_DAYS, ChronoUnit.DAYS);
        long expiringSoon = activeSubs.stream().filter(s -> !s.getEndDate().isAfter(soon)).count();
        Map<String, Long> perPlan = new TreeMap<>();
        for (Subscription s : activeSubs) {
            perPlan.merge(s.getPlan() == null || s.getPlan().getName() == null ? "(khong ro)" : s.getPlan().getName(),
                    1L, Long::sum);
        }
        List<DashboardView.PlanCount> byPlan = perPlan.entrySet().stream()
                .map(e -> new DashboardView.PlanCount(e.getKey(), e.getValue())).toList();

        return new DashboardView(
                now,
                new DashboardView.Restaurants(restaurantTotal, restaurantActive, restaurantTotal - restaurantActive,
                        Math.max(0, restaurantTotal - restaurantsWithPlan)),
                new DashboardView.Branches(branchTotal, branchActive, branchTotal - branchActive),
                new DashboardView.Users(byRole.values().stream().mapToLong(Long::longValue).sum(), byRole,
                        count(User.class, Criteria.where("status").is(User.STATUS_BANNED)),
                        count(User.class, Criteria.where("isVerified").ne(true))),
                new DashboardView.Plans(count(Plan.class, Criteria.where("isDeleted").ne(true)),
                        count(Plan.class, Criteria.where("isDeleted").ne(true).and("isActive").is(true))),
                new DashboardView.Subscriptions(activeSubs.size(), expiringSoon, EXPIRING_WITHIN_DAYS, byPlan),
                new DashboardView.Registrations(
                        registrations(PlanRegistration.STATUS_PENDING), registrations(PlanRegistration.STATUS_APPROVED),
                        registrations(PlanRegistration.STATUS_REJECTED),
                        registrations(PlanRegistration.STATUS_CANCELLED)),
                revenue(now),
                paymentService.adminPage(null, null, null, null, 1, 5).items(),
                registrationService.adminPage(PlanRegistration.STATUS_PENDING, null, 1, 5).items());
    }

    // ---- noi bo ----

    private long registrations(String status) {
        return count(PlanRegistration.class, Criteria.where("status").is(status));
    }

    private long count(Class<?> type, Criteria criteria) {
        return mongo.count(new Query(criteria), type);
    }

    /** Chi can restaurantId, endDate va ten goi de thong ke. */
    private List<Subscription> findActiveSubscriptions(Criteria criteria) {
        Query query = new Query(criteria);
        query.fields().include("restaurantId", "endDate", "plan.name");
        return mongo.find(query, Subscription.class);
    }

    /**
     * Tong doanh thu (gom nhom tren DB), con so lieu thang / 30 ngay / 6 thang gan nhat tinh tu cac thanh toan trong
     * cua so 6 thang (so luong nho: moi thanh toan tuong ung mot lan duyet goi).
     */
    private DashboardView.Revenue revenue(Instant now) {
        Map<String, Long> total = new LinkedHashMap<>();
        var aggregation = Aggregation.newAggregation(
                Aggregation.group("currency").sum("amount").as("total"));
        for (var row : mongo.aggregate(aggregation, PlanPayment.class, org.bson.Document.class)
                .getMappedResults()) {
            Object currency = row.get("_id");
            Number sum = (Number) row.get("total");
            if (currency != null && sum != null) total.put(currency.toString(), sum.longValue());
        }

        YearMonth current = YearMonth.from(now.atZone(ZONE));
        YearMonth first = current.minusMonths(MONTHS - 1L);
        Instant windowStart = first.atDay(1).atStartOfDay(ZONE).toInstant();
        Instant last30Start = now.minus(30, ChronoUnit.DAYS);

        Query query = new Query(Criteria.where("paidAt").gte(windowStart));
        query.fields().include("amount", "currency", "paidAt");

        Map<YearMonth, Map<String, Long>> months = new LinkedHashMap<>();
        for (int i = 0; i < MONTHS; i++) months.put(first.plusMonths(i), new LinkedHashMap<>());
        Map<String, Long> thisMonth = new LinkedHashMap<>();
        Map<String, Long> last30 = new LinkedHashMap<>();

        for (PlanPayment p : mongo.find(query, PlanPayment.class)) {
            if (p.getPaidAt() == null || p.getCurrency() == null) continue;
            YearMonth ym = YearMonth.from(p.getPaidAt().atZone(ZONE));
            Map<String, Long> bucket = months.get(ym);
            if (bucket != null) bucket.merge(p.getCurrency(), p.getAmount(), Long::sum);
            if (ym.equals(current)) thisMonth.merge(p.getCurrency(), p.getAmount(), Long::sum);
            if (!p.getPaidAt().isBefore(last30Start)) last30.merge(p.getCurrency(), p.getAmount(), Long::sum);
        }
        List<DashboardView.MonthRevenue> monthly = new ArrayList<>();
        months.forEach((ym, totals) -> monthly.add(new DashboardView.MonthRevenue(ym.toString(), totals)));
        return new DashboardView.Revenue(total, thisMonth, last30, monthly);
    }
}
