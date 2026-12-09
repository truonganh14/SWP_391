package com.dineaura.service;

import com.dineaura.dto.request.RegisterPlanRequest;
import com.dineaura.dto.request.ReviewRequest;
import com.dineaura.dto.response.PageResult;
import com.dineaura.dto.response.RegistrationView;
import com.dineaura.exception.ApiException;
import com.dineaura.model.Plan;
import com.dineaura.model.PlanRegistration;
import com.dineaura.model.PlanSnapshot;
import com.dineaura.model.Restaurant;
import com.dineaura.model.Subscription;
import com.dineaura.model.User;
import com.dineaura.model.enums.Role;
import com.dineaura.realtime.RealtimeNotifier;
import com.dineaura.realtime.SocketEvents;
import com.dineaura.realtime.SocketRooms;
import com.dineaura.repository.PlanRegistrationRepository;
import com.dineaura.repository.RestaurantRepository;
import com.dineaura.repository.UserRepository;
import com.dineaura.security.AuthUser;
import com.dineaura.util.Ids;
import com.dineaura.util.MongoPaging;
import com.dineaura.util.PlanPricing;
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
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * WF1 buoc 3 + 4: Owner gui yeu cau dang ky goi, Super Admin duyet / tu choi.
 * Duyet = he thong kich hoat goi (tao Subscription + ghi nhan thanh toan).
 */
@Service
@RequiredArgsConstructor
public class PlanRegistrationService {
    private static final Set<String> ALL_STATUSES = Set.of(PlanRegistration.STATUS_PENDING,
            PlanRegistration.STATUS_APPROVED, PlanRegistration.STATUS_REJECTED, PlanRegistration.STATUS_CANCELLED);

    private final PlanRegistrationRepository registrationRepository;
    private final RestaurantRepository restaurantRepository;
    private final UserRepository userRepository;
    private final PlanService planService;
    private final BranchService branchService;
    private final SubscriptionService subscriptionService;
    private final PlanPaymentService paymentService;
    private final MongoTemplate mongoTemplate;
    private final RealtimeNotifier notifier;

    // ---- Owner (buoc 3) ----

    public RegistrationView submit(AuthUser me, RegisterPlanRequest req) {
        return submit(me, req, null);
    }

    /**
     * {@code months} != null: Owner mua theo so thang (frontend: 1 / 3 / 6 / 12). Ban chup goi duoc nhan gia va thoi
     * han len tuong ung nen duyet xong goi co hieu luc dung so thang da tra tien.
     */
    public RegistrationView submit(AuthUser me, RegisterPlanRequest req, Integer months) {
        if (Ids.blank(me.restaurantId())) {
            throw ApiException.badRequest("RESTAURANT_REQUIRED",
                    "Hay tao nha hang truoc khi dang ky goi.");
        }
        Restaurant restaurant = restaurantRepository.findById(me.restaurantId())
                .orElseThrow(() -> ApiException.notFound("RESTAURANT_NOT_FOUND", "Khong tim thay nha hang."));
        ensureNotInactive(restaurant);

        Plan plan = planService.getAvailable(req.planId());
        if (registrationRepository.existsByRestaurantIdAndStatus(restaurant.getId(),
                PlanRegistration.STATUS_PENDING)) {
            throw ApiException.conflict("REGISTRATION_PENDING",
                    "Ban dang co mot yeu cau dang ky goi cho duyet. Hay huy no truoc khi gui yeu cau moi.");
        }
        PlanSnapshot snapshot = PlanSnapshot.of(plan);
        if (months != null) {
            snapshot.setPrice(PlanPricing.priceFor(plan, months));
            snapshot.setDurationDays(months * PlanPricing.DAYS_PER_MONTH);
        }
        ensureBranchLimit(restaurant.getId(), snapshot);

        PlanRegistration reg = new PlanRegistration();
        reg.setRestaurantId(restaurant.getId());
        reg.setOwnerId(me.id());
        reg.setPlan(snapshot);
        reg.setNote(req.note() == null || req.note().isBlank() ? null : req.note().trim());
        return view(registrationRepository.save(reg));
    }

    public PageResult<RegistrationView> listMine(AuthUser me, Integer page, Integer limit) {
        Query query = new Query(Criteria.where("ownerId").is(MongoPaging.oid(me.id())))
                .with(Sort.by(Sort.Direction.DESC, "createdAt"));
        return MongoPaging.map(MongoPaging.page(mongoTemplate, query, PlanRegistration.class, page, limit),
                this::views);
    }

    /** Owner huy yeu cau cua minh khi no con dang cho duyet. */
    public RegistrationView cancel(AuthUser me, String id) {
        PlanRegistration reg = registrationRepository.findByIdAndOwnerId(Ids.require(id, "registrationId"), me.id())
                .orElseThrow(() -> ApiException.notFound("REGISTRATION_NOT_FOUND", "Khong tim thay yeu cau dang ky."));
        requirePending(reg);
        reg.setStatus(PlanRegistration.STATUS_CANCELLED);
        return view(registrationRepository.save(reg));
    }

    // ---- Super Admin (buoc 4) ----

    public PageResult<RegistrationView> adminPage(String status, String restaurantId, Integer page, Integer limit) {
        Query query = new Query().with(Sort.by(Sort.Direction.DESC, "createdAt"));
        if (!Ids.blank(status)) {
            String s = status.trim().toLowerCase();
            if (!ALL_STATUSES.contains(s)) {
                throw ApiException.badRequest("INVALID_STATUS",
                        "status phai la pending, approved, rejected hoac cancelled.");
            }
            query.addCriteria(Criteria.where("status").is(s));
        }
        if (!Ids.blank(restaurantId)) {
            query.addCriteria(Criteria.where("restaurantId").is(MongoPaging.oid(restaurantId)));
        }
        return MongoPaging.map(MongoPaging.page(mongoTemplate, query, PlanRegistration.class, page, limit),
                this::views);
    }

    public RegistrationView adminGet(String id) {
        return view(getById(id));
    }

    /**
     * Duyet: he thong kich hoat goi (tao Subscription) va ghi nhan thanh toan vao lich su. Nha hang bi khoa
     * (inactive) phai mo khoa truoc. Yeu cau duoc "chiem" nguyen tu (pending -> approved) truoc khi kich hoat de hai
     * Admin bam cung luc khong tao trung subscription / thanh toan; kich hoat loi thi tra yeu cau ve pending.
     */
    public RegistrationView approve(AuthUser admin, String id, ReviewRequest req) {
        PlanRegistration reg = getById(id);
        requirePending(reg);
        Restaurant restaurant = restaurantRepository.findById(reg.getRestaurantId())
                .orElseThrow(() -> ApiException.notFound("RESTAURANT_NOT_FOUND", "Khong tim thay nha hang."));
        ensureNotInactive(restaurant);
        // So chi nhanh co the da tang ke tu luc Owner gui yeu cau.
        ensureBranchLimit(restaurant.getId(), reg.getPlan());
        String paymentMethod = req == null ? null : req.paymentMethod();
        String paymentReference = req == null ? null : req.paymentReference();
        paymentService.validateMethod(paymentMethod);

        PlanRegistration claimed = claim(reg.getId(), admin.id(), req == null ? null : req.note());
        Subscription subscription;
        try {
            subscription = subscriptionService.activate(claimed);
        } catch (RuntimeException e) {
            release(claimed.getId());
            throw e;
        }
        paymentService.record(claimed, subscription, paymentMethod, paymentReference, admin);

        claimed.setSubscriptionId(subscription.getId());
        RegistrationView approved = view(registrationRepository.save(claimed));
        notifyPurchased(claimed, subscription);
        return approved;
    }

    /**
     * Bao cho Owner dang mo trang goi dich vu (frontend lang nghe {@code subscription:purchased}). subscriptionId
     * trong payload la id cua GOI (khong phai id cua Subscription) vi frontend doi chieu voi danh sach goi.
     */
    private void notifyPurchased(PlanRegistration reg, Subscription subscription) {
        Map<String, Object> payload = new java.util.LinkedHashMap<>();
        payload.put("subscriptionId", reg.getPlan() == null ? null : reg.getPlan().getPlanId());
        payload.put("subscriptionPurchasedDate", subscription.getStartDate());
        payload.put("subscriptionExpireTime", subscription.getEndDate());
        notifier.emit(SocketEvents.SUBSCRIPTION_PURCHASED, payload,
                SocketRooms.restaurantRole(Role.OWNER, reg.getRestaurantId()));
    }

    public RegistrationView reject(AuthUser admin, String id, String reason) {
        PlanRegistration reg = getById(id);
        requirePending(reg);
        reg.setStatus(PlanRegistration.STATUS_REJECTED);
        reg.setReviewedBy(admin.id());
        reg.setReviewedAt(Instant.now());
        reg.setReviewNote(blankToNull(reason));
        return view(registrationRepository.save(reg));
    }

    // ---- noi bo ----

    /** pending -> approved trong mot thao tac nguyen tu; nem 409 neu da co nguoi khac xu ly truoc. */
    private PlanRegistration claim(String id, String adminId, String note) {
        Update update = new Update()
                .set("status", PlanRegistration.STATUS_APPROVED)
                .set("reviewedBy", new ObjectId(adminId))
                .set("reviewedAt", Instant.now());
        String reviewNote = blankToNull(note);
        if (reviewNote != null) update.set("reviewNote", reviewNote);
        PlanRegistration claimed = mongoTemplate.findAndModify(
                new Query(Criteria.where("_id").is(new ObjectId(id)).and("status").is(PlanRegistration.STATUS_PENDING)),
                update, FindAndModifyOptions.options().returnNew(true), PlanRegistration.class);
        if (claimed == null) {
            throw ApiException.conflict("REGISTRATION_NOT_PENDING", "Yeu cau nay da duoc xu ly.");
        }
        return claimed;
    }

    private void release(String id) {
        mongoTemplate.updateFirst(new Query(Criteria.where("_id").is(new ObjectId(id))),
                new Update().set("status", PlanRegistration.STATUS_PENDING)
                        .unset("reviewedBy").unset("reviewedAt").unset("reviewNote"),
                PlanRegistration.class);
    }

    private PlanRegistration getById(String id) {
        return registrationRepository.findById(Ids.require(id, "registrationId"))
                .orElseThrow(() -> ApiException.notFound("REGISTRATION_NOT_FOUND", "Khong tim thay yeu cau dang ky."));
    }

    private void requirePending(PlanRegistration reg) {
        if (!reg.pending()) {
            throw ApiException.conflict("REGISTRATION_NOT_PENDING",
                    "Yeu cau nay da duoc xu ly (" + reg.getStatus() + ").");
        }
    }

    private void ensureNotInactive(Restaurant restaurant) {
        if (Restaurant.STATUS_INACTIVE.equals(restaurant.getStatus())) {
            throw ApiException.conflict("RESTAURANT_INACTIVE", "Nha hang dang bi khoa.");
        }
    }

    /** Goi co gioi han chi nhanh: so chi nhanh hien co khong duoc vuot qua. */
    private void ensureBranchLimit(String restaurantId, PlanSnapshot plan) {
        Integer max = plan.getMaxBranches();
        if (max == null) return;
        long count = branchService.countByRestaurant(restaurantId);
        if (count > max) {
            throw ApiException.conflict("PLAN_LIMIT_EXCEEDED", "Goi " + plan.getName() + " chi cho phep toi da " + max
                    + " chi nhanh, nha hang hien co " + count + " chi nhanh.");
        }
    }

    private RegistrationView view(PlanRegistration reg) {
        return views(List.of(reg)).get(0);
    }

    private List<RegistrationView> views(List<PlanRegistration> regs) {
        List<String> restaurantIds = regs.stream().map(PlanRegistration::getRestaurantId).distinct().toList();
        List<String> ownerIds = regs.stream().map(PlanRegistration::getOwnerId).distinct().toList();
        Map<String, Restaurant> restaurants = restaurantRepository.findAllById(restaurantIds).stream()
                .collect(Collectors.toMap(Restaurant::getId, Function.identity()));
        Map<String, User> owners = userRepository.findAllById(ownerIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        return regs.stream()
                .map(r -> RegistrationView.of(r, restaurants.get(r.getRestaurantId()), owners.get(r.getOwnerId())))
                .toList();
    }

    private static String blankToNull(String s) {
        return s == null || s.isBlank() ? null : s.trim();
    }
}
