package com.dineaura.admin;

import com.dineaura.branch.Branch;
import com.dineaura.common.ApiException;
import com.dineaura.common.PageResult;
import com.dineaura.plan.Plan;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantStatus;
import com.dineaura.user.User;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

/** WF1 - Admin: danh sach, chi tiet, khoa / mo nha hang, kich hoat va gia han goi (thu cong). */
@Service
@RequiredArgsConstructor
public class AdminRestaurantService {
    private final MongoTemplate mongo;

    /** planState: active (goi con han), expiring (con han nhung het trong 7 ngay), expired, none (chua co goi). planId: loc theo goi. */
    public PageResult<Map<String, Object>> list(String q, String status, String planState, String planId,
                                                Integer page, Integer limit) {
        int p = PageResult.safePage(page);
        int l = Math.min(PageResult.safeLimit(limit), 100);
        Criteria c = new Criteria();
        if (q != null && !q.isBlank()) {
            String rx = Pattern.quote(q.trim());
            c = c.orOperator(where("name").regex(rx, "i"), where("slug").regex(rx, "i"));
        }
        if (status != null && !status.isBlank()) c = c.and("status").is(parseStatus(status));
        Instant now = Instant.now();
        if ("active".equals(planState)) c = c.and("subscriptionExpireTime").gt(now);
        else if ("expiring".equals(planState)) {
            c = c.and("subscriptionExpireTime").gt(now).lte(now.plus(java.time.Duration.ofDays(7)));
        }
        else if ("expired".equals(planState)) c = c.and("subscriptionExpireTime").lte(now);
        else if ("none".equals(planState)) c = c.and("subscriptionExpireTime").isNull();
        if (planId != null && !planId.isBlank()) {
            if (!ObjectId.isValid(planId)) throw ApiException.badRequest("INVALID_PLAN", "Ma goi khong hop le.");
            c = c.and("subscriptionId").is(new ObjectId(planId));
        }

        Query query = query(c);
        long total = mongo.count(query, Restaurant.class);
        List<Restaurant> items = mongo.find(query.with(Sort.by(Sort.Direction.DESC, "createdAt"))
                .skip((long) (p - 1) * l).limit(l), Restaurant.class);
        Map<String, User> owners = byId(mongo.find(query(where("id").in(
                items.stream().map(Restaurant::getOwnerId).filter(ObjectId::isValid).toList())), User.class), User::getId);
        Map<String, Plan> plans = byId(mongo.find(query(where("id").in(
                items.stream().map(Restaurant::getSubscriptionId).filter(id -> id != null && ObjectId.isValid(id))
                        .distinct().toList())), Plan.class), Plan::getId);
        List<Map<String, Object>> views = items.stream()
                .map(r -> view(r, owners.get(r.getOwnerId()), plans.get(r.getSubscriptionId()))).toList();
        return new PageResult<>(views, total, p, l);
    }

    public Map<String, Object> detail(String id) {
        Restaurant r = require(id);
        User owner = r.getOwnerId() == null ? null : mongo.findById(r.getOwnerId(), User.class);
        Plan plan = r.getSubscriptionId() == null ? null : mongo.findById(r.getSubscriptionId(), Plan.class);
        Map<String, Object> m = view(r, owner, plan);
        List<Branch> branches = mongo.find(query(where("restaurantId").is(id).and("isDeleted").ne(true))
                .with(Sort.by("createdAt")), Branch.class);
        m.put("branches", branches.stream().map(b -> {
            Map<String, Object> bm = new LinkedHashMap<>();
            bm.put("id", b.getId());
            bm.put("name", b.getName());
            bm.put("address", b.getAddress());
            bm.put("isActive", !Boolean.FALSE.equals(b.getIsActive()));
            return bm;
        }).toList());
        m.put("staffCount", mongo.count(query(where("restaurantId").is(id).and("role").ne("OWNER")), User.class));
        m.put("subscriptionPurchasedDate", r.getSubscriptionPurchasedDate());
        m.put("settings", r.getSettings());
        return m;
    }

    /** Khoa (inactive) / mo (active) nha hang. Middleware PlanGuard chan moi API cua nha hang bi khoa. */
    public Map<String, Object> setStatus(String id, String status) {
        require(id);
        Restaurant r = mongo.findAndModify(query(where("id").is(id)),
                Update.update("status", parseStatus(status)).currentDate("updatedAt"),
                FindAndModifyOptions.options().returnNew(true), Restaurant.class);
        return detail(r.getId());
    }

    Restaurant require(String id) {
        Restaurant r = ObjectId.isValid(id) ? mongo.findById(id, Restaurant.class) : null;
        if (r == null) throw ApiException.notFound("RESTAURANT_NOT_FOUND", "Khong tim thay nha hang.");
        return r;
    }

    private Map<String, Object> view(Restaurant r, User owner, Plan plan) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("_id", r.getId());
        m.put("id", r.getId());
        m.put("name", r.getName());
        m.put("slug", r.getSlug());
        m.put("logoLink", r.getLogoLink());
        m.put("status", r.getStatus());
        m.put("owner", owner == null ? null : Map.of("id", owner.getId(), "name", nz(owner.getName()),
                "email", nz(owner.getEmail()), "phone", nz(owner.getPhone())));
        m.put("plan", plan == null ? null : Map.of("id", plan.getId(), "name", nz(plan.getName()),
                "numberOfBranch", plan.getNumberOfBranch() == null ? 0 : plan.getNumberOfBranch()));
        m.put("subscriptionExpireTime", r.getSubscriptionExpireTime());
        m.put("planState", planState(r.getSubscriptionExpireTime()));
        m.put("branchCount", mongo.count(query(where("restaurantId").is(r.getId()).and("isDeleted").ne(true)),
                Branch.class));
        m.put("createdAt", r.getCreatedAt());
        return m;
    }

    static String planState(Instant expiry) {
        if (expiry == null) return "none";
        return expiry.isAfter(Instant.now()) ? "active" : "expired";
    }

    private static RestaurantStatus parseStatus(String status) {
        try {
            return RestaurantStatus.valueOf(status.trim().toLowerCase());
        } catch (RuntimeException e) {
            throw ApiException.badRequest("INVALID_STATUS", "Trang thai chi nhan active hoac inactive.");
        }
    }

    private static <T> Map<String, T> byId(List<T> list, Function<T, String> id) {
        return list.stream().collect(Collectors.toMap(id, Function.identity(), (a, b) -> a));
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
