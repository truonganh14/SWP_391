package com.dineaura.plan;

import com.dineaura.common.ApiException;
import com.dineaura.common.StarterSubscription;
import com.dineaura.restaurant.Restaurant;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

/** WF1 - Admin tao, sua, xoa, xem goi dich vu. */
@Service
@RequiredArgsConstructor
public class PlanService {
    private final MongoTemplate mongo;

    public List<Map<String, Object>> list() {
        List<Plan> plans = mongo.find(query(new Criteria()).with(Sort.by("order", "createdAt")), Plan.class);
        return plans.stream().map(p -> view(p, restaurantsUsing(p.getId()))).toList();
    }

    public OwnerPlans forOwner(String subscriptionId) {
        Plan current = subscriptionId != null && ObjectId.isValid(subscriptionId)
                ? mongo.findById(subscriptionId, Plan.class) : null;
        boolean trial = StarterSubscription.PLAN_ID.toHexString().equals(subscriptionId) || isLegacyTrial(current);
        List<OwnerPlan> available = mongo.find(query(where("_id").ne(StarterSubscription.PLAN_ID).and("isActive").ne(false))
                        .with(Sort.by("order", "createdAt", "_id")), Plan.class).stream()
                .filter(plan -> !plan.getId().equals(subscriptionId) && !isLegacyTrial(plan))
                .map(PlanService::ownerView).toList();
        return new OwnerPlans(current == null ? null : ownerView(current), trial, available);
    }

    public boolean isTrialPlan(String id) {
        return StarterSubscription.PLAN_ID.toHexString().equals(id)
                || (id != null && ObjectId.isValid(id) && isLegacyTrial(mongo.findById(id, Plan.class)));
    }

    private static boolean isLegacyTrial(Plan plan) {
        return plan != null && "Trial".equalsIgnoreCase(plan.getName())
                && (plan.getPrice() == null || plan.getPrice().stream()
                        .noneMatch(price -> price.getPrice() != null && price.getPrice() > 0));
    }

    private static OwnerPlan ownerView(Plan plan) {
        var features = plan.getAllowedRightKeys() == null ? List.<String>of() : plan.getAllowedRightKeys().stream()
                .map(PlanService::featureLabel).distinct().toList();
        boolean trial = StarterSubscription.PLAN_ID.toHexString().equals(plan.getId()) || isLegacyTrial(plan);
        String description = trial ? StarterSubscription.DESCRIPTION : plan.getDescription();
        return new OwnerPlan(plan.getId(), plan.getName(), description, plan.getNumberOfBranch(), features,
                plan.getPrice() == null ? List.of() : plan.getPrice());
    }

    private static String featureLabel(String key) {
        return switch (key) {
            case "manage_staff" -> "Quản lý nhân sự";
            case "manage_category" -> "Quản lý danh mục món";
            case "manage_report" -> Plan.RIGHTS.get("view_report");
            default -> Plan.RIGHTS.getOrDefault(key, key);
        };
    }

    public record OwnerPlans(OwnerPlan current, boolean trial, List<OwnerPlan> available) {}

    public record OwnerPlan(String id, String name, String description, Integer branchLimit, List<String> features,
                            List<Plan.Price> price) {}

    public Plan require(String id) {
        Plan plan = ObjectId.isValid(id) ? mongo.findById(id, Plan.class) : null;
        if (plan == null) throw ApiException.notFound("PLAN_NOT_FOUND", "Khong tim thay goi dich vu.");
        return plan;
    }

    public Map<String, Object> get(String id) {
        return view(require(id), restaurantsUsing(id));
    }

    public Map<String, Object> create(PlanRequest req) {
        Plan plan = new Plan();
        apply(plan, req, null);
        return view(mongo.insert(plan), 0);
    }

    public Map<String, Object> update(String id, PlanRequest req) {
        Plan plan = require(id);
        apply(plan, req, id);
        return view(mongo.save(plan), restaurantsUsing(id));
    }

    /** Khong xoa goi dang co nha hang dung: chuyen sang "ngung ban" (isActive=false) thay vi xoa. */
    public void delete(String id) {
        require(id);
        long using = restaurantsUsing(id);
        if (using > 0) {
            throw ApiException.conflict("PLAN_IN_USE", "Goi dang duoc " + using
                    + " nha hang su dung. Hay chuyen sang ngung ban thay vi xoa.");
        }
        if (mongo.exists(query(where("subscriptionCheckout.planId").is(id)), Restaurant.class)) {
            throw ApiException.conflict("PLAN_IN_USE", "Gói đang có yêu cầu chuyển khoản chờ xác nhận.");
        }
        mongo.remove(query(where("id").is(id)), Plan.class);
    }

    public long restaurantsUsing(String planId) {
        return mongo.count(query(where("subscriptionId").is(planId)), Restaurant.class);
    }

    private void apply(Plan plan, PlanRequest req, String selfId) {
        String name = req.name().strip();
        var sameName = where("name").regex("^" + Pattern.quote(name) + "$", "i");
        if (selfId != null) sameName = sameName.and("id").ne(selfId);
        if (mongo.exists(query(sameName), Plan.class)) {
            throw ApiException.conflict("PLAN_NAME_EXISTS", "Ten goi da ton tai.");
        }
        var unknown = req.allowedRightKeys().stream().filter(r -> !Plan.RIGHTS.containsKey(r)).toList();
        if (!unknown.isEmpty()) {
            throw ApiException.badRequest("INVALID_RIGHT", "Quyen khong hop le: " + String.join(", ", unknown));
        }
        var months = new HashSet<Integer>();
        for (var item : req.price()) {
            if (!months.add(item.numberOfMonths())) {
                throw ApiException.badRequest("DUPLICATE_PRICE", "Moi so thang chi co mot muc gia.");
            }
        }
        plan.setName(name);
        plan.setDescription(req.description() == null ? null : req.description().strip());
        plan.setOrder(req.order() == null ? 0 : req.order());
        plan.setAllowedRightKeys(req.allowedRightKeys().stream().distinct().toList());
        plan.setNumberOfBranch(req.numberOfBranch());
        plan.setPrice(req.price().stream()
                .sorted(Comparator.comparing(PlanRequest.PriceItem::numberOfMonths))
                .map(i -> {
                    var p = new Plan.Price();
                    p.setNumberOfMonths(i.numberOfMonths());
                    p.setPrice(i.price());
                    return p;
                }).toList());
        plan.setIsActive(req.isActive() == null || req.isActive());
    }

    static Map<String, Object> view(Plan p, long restaurantCount) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("_id", p.getId());
        m.put("id", p.getId());
        m.put("name", p.getName());
        m.put("description", p.getDescription());
        m.put("order", p.getOrder());
        m.put("allowedRightKeys", p.getAllowedRightKeys());
        m.put("numberOfBranch", p.getNumberOfBranch());
        m.put("price", p.getPrice());
        m.put("isActive", !Boolean.FALSE.equals(p.getIsActive()));
        m.put("restaurantCount", restaurantCount);
        m.put("createdAt", p.getCreatedAt());
        m.put("updatedAt", p.getUpdatedAt());
        return m;
    }
}
