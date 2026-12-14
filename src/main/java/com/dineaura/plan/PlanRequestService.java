package com.dineaura.plan;

import com.dineaura.common.ApiException;
import com.dineaura.common.PageResult;
import com.dineaura.restaurant.Restaurant;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.dao.DuplicateKeyException;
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

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

/** WF1 - OWNER gui yeu cau mua/gia han goi; ADMIN duyet hoac tu choi; lich su kich hoat (BR1-17..BR1-22). */
@Service
@RequiredArgsConstructor
public class PlanRequestService {
    private final MongoTemplate mongo;
    private final PlanActivationService activations;

    // ---------- OWNER ----------

    /** BR1-17, BR1-18: moi nha hang chi co mot yeu cau PENDING; goi phai dang ban va so thang co trong bang gia. */
    public PlanPurchaseRequest create(String ownerId, String restaurantId, String planId, int months, String note) {
        Restaurant restaurant = restaurantId != null && ObjectId.isValid(restaurantId)
                ? mongo.findById(restaurantId, Restaurant.class) : null;
        if (restaurant == null) throw ApiException.notFound("RESTAURANT_NOT_FOUND", "Ban chua co nha hang.");
        Plan plan = planId != null && ObjectId.isValid(planId) ? mongo.findById(planId, Plan.class) : null;
        if (plan == null || Boolean.FALSE.equals(plan.getIsActive())) {
            throw ApiException.notFound("PLAN_NOT_AVAILABLE", "Goi khong ton tai hoac da ngung ban.");
        }
        boolean offered = plan.getPrice() != null && plan.getPrice().stream()
                .anyMatch(p -> p.getNumberOfMonths() != null && p.getNumberOfMonths() == months);
        if (!offered) throw ApiException.badRequest("INVALID_MONTHS", "Goi khong ban theo so thang nay.");
        if (mongo.exists(query(where("restaurantId").is(restaurantId).and("status").is(PlanPurchaseRequest.PENDING)),
                PlanPurchaseRequest.class)) {
            throw pending();
        }
        PlanPurchaseRequest req = new PlanPurchaseRequest();
        req.setRestaurantId(restaurantId);
        req.setRestaurantName(restaurant.getName());
        req.setPlan(PlanSnapshot.of(plan, months));
        req.setRequestedBy(ownerId);
        req.setNote(note == null || note.isBlank() ? null : note.strip());
        try {
            return mongo.insert(req);
        } catch (DuplicateKeyException e) {
            throw pending();
        }
    }

    /** BR1-21: chi tra du lieu cua nha hang cua chinh OWNER. */
    public Map<String, Object> history(String restaurantId) {
        Map<String, Object> m = new LinkedHashMap<>();
        if (restaurantId == null) {
            m.put("requests", List.of());
            m.put("activations", List.of());
            return m;
        }
        Sort newest = Sort.by(Sort.Direction.DESC, "createdAt");
        m.put("requests", mongo.find(query(where("restaurantId").is(restaurantId)).with(newest)
                .limit(100), PlanPurchaseRequest.class));
        m.put("activations", mongo.find(query(where("restaurantId").is(restaurantId)).with(newest)
                .limit(100), PlanActivation.class));
        return m;
    }

    // ---------- ADMIN ----------

    public PageResult<PlanPurchaseRequest> list(String status, String restaurantId, Integer page, Integer limit) {
        int p = PageResult.safePage(page);
        int l = Math.min(PageResult.safeLimit(limit), 100);
        Criteria c = new Criteria();
        if (status != null && !status.isBlank()) {
            String s = status.trim().toUpperCase();
            if (!List.of(PlanPurchaseRequest.PENDING, PlanPurchaseRequest.APPROVED, PlanPurchaseRequest.REJECTED).contains(s)) {
                throw ApiException.badRequest("INVALID_STATUS", "Trang thai phai la PENDING, APPROVED hoac REJECTED.");
            }
            c = c.and("status").is(s);
        }
        if (restaurantId != null && !restaurantId.isBlank()) c = c.and("restaurantId").is(restaurantId);
        Query q = query(c);
        long total = mongo.count(q, PlanPurchaseRequest.class);
        List<PlanPurchaseRequest> items = mongo.find(q.with(Sort.by(Sort.Direction.DESC, "createdAt"))
                .skip((long) (p - 1) * l).limit(l), PlanPurchaseRequest.class);
        return new PageResult<>(items, total, p, l);
    }

    /**
     * BR1-19, BR1-20: duyet = kich hoat goi bang dung quy tac cua kich hoat thu cong. Nhan yeu cau
     * (PENDING -> APPROVED) bang mot lenh nguyen tu truoc khi kich hoat, de hai ADMIN bam cung luc
     * khong cong thoi gian hai lan; kich hoat loi (vd vuot gioi han chi nhanh) thi tra ve PENDING.
     */
    public PlanPurchaseRequest approve(String id, String adminId) {
        PlanPurchaseRequest req = decide(id, adminId, PlanPurchaseRequest.APPROVED, null);
        try {
            activations.activate(req.getRestaurantId(), req.getPlan().getPlanId(), req.getPlan().getNumberOfMonths(),
                    adminId, PlanActivation.REQUEST, req.getId());
        } catch (RuntimeException e) {
            mongo.updateFirst(query(where("id").is(id)), Update.update("status", PlanPurchaseRequest.PENDING)
                    .unset("decidedBy").unset("decidedAt").currentDate("updatedAt"), PlanPurchaseRequest.class);
            throw e;
        }
        return req;
    }

    public PlanPurchaseRequest reject(String id, String adminId, String reason) {
        return decide(id, adminId, PlanPurchaseRequest.REJECTED, reason.strip());
    }

    public PageResult<PlanActivation> activationHistory(String restaurantId, Integer page, Integer limit) {
        int p = PageResult.safePage(page);
        int l = Math.min(PageResult.safeLimit(limit), 100);
        Query q = restaurantId == null || restaurantId.isBlank() ? query(new Criteria())
                : query(where("restaurantId").is(restaurantId));
        long total = mongo.count(q, PlanActivation.class);
        List<PlanActivation> items = mongo.find(q.with(Sort.by(Sort.Direction.DESC, "createdAt"))
                .skip((long) (p - 1) * l).limit(l), PlanActivation.class);
        return new PageResult<>(items, total, p, l);
    }

    private PlanPurchaseRequest decide(String id, String adminId, String status, String reason) {
        if (id == null || !ObjectId.isValid(id) || !mongo.exists(query(where("id").is(id)), PlanPurchaseRequest.class)) {
            throw ApiException.notFound("PLAN_REQUEST_NOT_FOUND", "Khong tim thay yeu cau.");
        }
        Update u = Update.update("status", status).set("decidedBy", adminId).set("decidedAt", Instant.now())
                .currentDate("updatedAt");
        if (reason != null) u.set("rejectReason", reason);
        PlanPurchaseRequest req = mongo.findAndModify(
                query(where("id").is(id).and("status").is(PlanPurchaseRequest.PENDING)), u,
                FindAndModifyOptions.options().returnNew(true), PlanPurchaseRequest.class);
        if (req == null) throw ApiException.conflict("PLAN_REQUEST_CLOSED", "Yeu cau da duoc xu ly.");
        return req;
    }

    private static ApiException pending() {
        return ApiException.conflict("PLAN_REQUEST_PENDING", "Nha hang dang co mot yeu cau cho duyet.");
    }
}
