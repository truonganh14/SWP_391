package com.dineaura.service;

import com.dineaura.dto.response.PageResult;
import com.dineaura.dto.response.SubscriptionView;
import com.dineaura.exception.ApiException;
import com.dineaura.model.PlanRegistration;
import com.dineaura.model.PlanSnapshot;
import com.dineaura.model.Subscription;
import com.dineaura.repository.SubscriptionRepository;
import com.dineaura.util.MongoPaging;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class SubscriptionService {
    private final SubscriptionRepository subscriptionRepository;
    private final MongoTemplate mongoTemplate;

    /** Subscription dang co hieu luc cua nha hang (neu co). Module khac dung ham nay de kiem tra goi. */
    public Optional<Subscription> findCurrent(String restaurantId) {
        return subscriptionRepository.findFirstByRestaurantIdAndStatusAndEndDateAfterOrderByEndDateDesc(
                restaurantId, Subscription.STATUS_ACTIVE, Instant.now());
    }

    public boolean hasActive(String restaurantId) {
        return findCurrent(restaurantId).isPresent();
    }

    /** Nha hang da tung co goi nao chua (phan biet "chua dang ky" voi "da het han"). */
    public boolean hasEverSubscribed(String restaurantId) {
        return subscriptionRepository.existsByRestaurantId(restaurantId);
    }

    /** Subscription hien tai dang view, hoac null neu chua co / da het han. */
    public SubscriptionView currentView(String restaurantId) {
        Instant now = Instant.now();
        return findCurrent(restaurantId).map(s -> SubscriptionView.from(s, now)).orElse(null);
    }

    /** Tra cuu gop cho nhieu nha hang (danh sach admin), tranh N+1. Nha hang khong co goi thi khong co key. */
    public Map<String, SubscriptionView> currentViews(Collection<String> restaurantIds) {
        Map<String, SubscriptionView> result = new HashMap<>();
        if (restaurantIds.isEmpty()) return result;
        Instant now = Instant.now();
        Query query = new Query(Criteria.where("restaurantId").in(MongoPaging.oids(restaurantIds))
                .and("status").is(Subscription.STATUS_ACTIVE)
                .and("endDate").gt(now))
                .with(Sort.by(Sort.Direction.DESC, "endDate"));
        for (Subscription s : mongoTemplate.find(query, Subscription.class)) {
            result.putIfAbsent(s.getRestaurantId(), SubscriptionView.from(s, now));
        }
        return result;
    }

    /** Lich su goi cua mot nha hang, moi nhat truoc. */
    public List<SubscriptionView> history(String restaurantId) {
        Instant now = Instant.now();
        return subscriptionRepository.findByRestaurantIdOrderByStartDateDesc(restaurantId).stream()
                .map(s -> SubscriptionView.from(s, now)).toList();
    }

    /** Danh sach cho Super Admin, loc theo nha hang / trang thai thuc te (active, expired, replaced). */
    public PageResult<SubscriptionView> adminPage(String restaurantId, String status, Integer page, Integer limit) {
        Instant now = Instant.now();
        List<Criteria> filters = new ArrayList<>();
        if (restaurantId != null && !restaurantId.isBlank()) {
            filters.add(Criteria.where("restaurantId").is(MongoPaging.oid(restaurantId)));
        }
        if (status != null && !status.isBlank()) {
            filters.add(switch (status.trim().toLowerCase()) {
                case Subscription.STATUS_ACTIVE -> Criteria.where("status").is(Subscription.STATUS_ACTIVE)
                        .and("endDate").gt(now);
                case Subscription.STATUS_EXPIRED -> new Criteria().orOperator(
                        Criteria.where("status").is(Subscription.STATUS_EXPIRED),
                        Criteria.where("status").is(Subscription.STATUS_ACTIVE).and("endDate").lte(now));
                case Subscription.STATUS_REPLACED -> Criteria.where("status").is(Subscription.STATUS_REPLACED);
                default -> throw ApiException.badRequest("INVALID_STATUS",
                        "status phai la active, expired hoac replaced.");
            });
        }
        Query query = new Query().with(Sort.by(Sort.Direction.DESC, "createdAt"));
        if (!filters.isEmpty()) {
            query.addCriteria(new Criteria().andOperator(filters.toArray(new Criteria[0])));
        }
        return MongoPaging.map(MongoPaging.page(mongoTemplate, query, Subscription.class, page, limit),
                items -> items.stream().map(s -> SubscriptionView.from(s, now)).toList());
    }

    /**
     * WF1 buoc 4: kich hoat goi khi yeu cau dang ky duoc duyet.
     * - Goi dang chay bi thay the (nang cap = doi sang goi moi, thoi gian moi tinh tu bay gio).
     * - Gia han dung goi dang chay: thoi gian moi cong don vao ngay het han hien tai.
     * Tao subscription moi truoc, roi moi dong goi cu, de loi giua chung khong lam nha hang mat goi.
     */
    public Subscription activate(PlanRegistration registration) {
        Instant now = Instant.now();
        PlanSnapshot plan = registration.getPlan();
        Instant end = now.plus(plan.getDurationDays(), ChronoUnit.DAYS);

        List<Subscription> previous = subscriptionRepository.findByRestaurantIdAndStatus(
                registration.getRestaurantId(), Subscription.STATUS_ACTIVE);
        for (Subscription old : previous) {
            boolean samePlan = old.getPlan() != null && Objects.equals(old.getPlan().getPlanId(), plan.getPlanId());
            if (samePlan && old.currentlyActive(now)) {
                Instant renewed = old.getEndDate().plus(plan.getDurationDays(), ChronoUnit.DAYS);
                if (renewed.isAfter(end)) end = renewed;
            }
        }

        Subscription created = new Subscription();
        created.setRestaurantId(registration.getRestaurantId());
        created.setOwnerId(registration.getOwnerId());
        created.setRegistrationId(registration.getId());
        created.setPlan(plan);
        created.setStartDate(now);
        created.setEndDate(end);
        created.setStatus(Subscription.STATUS_ACTIVE);
        created = subscriptionRepository.save(created);

        for (Subscription old : previous) {
            old.setStatus(old.currentlyActive(now) ? Subscription.STATUS_REPLACED : Subscription.STATUS_EXPIRED);
            subscriptionRepository.save(old);
        }
        return created;
    }
}
