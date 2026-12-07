package com.dineaura.service;

import com.dineaura.dto.response.PageResult;
import com.dineaura.dto.response.PlanPaymentView;
import com.dineaura.dto.response.RestaurantRef;
import com.dineaura.exception.ApiException;
import com.dineaura.model.PlanPayment;
import com.dineaura.model.PlanRegistration;
import com.dineaura.model.PlanSnapshot;
import com.dineaura.model.Restaurant;
import com.dineaura.model.Subscription;
import com.dineaura.repository.RestaurantRepository;
import com.dineaura.security.AuthUser;
import com.dineaura.util.Ids;
import com.dineaura.util.MongoPaging;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Ghi nhan va tra cuu lich su thanh toan goi dich vu (muc 18). */
@Service
@RequiredArgsConstructor
public class PlanPaymentService {
    /** Ngay trong bo loc from/to tinh theo gio Viet Nam. */
    private static final ZoneId ZONE = ZoneId.of("Asia/Ho_Chi_Minh");

    private final MongoTemplate mongoTemplate;
    private final RestaurantRepository restaurantRepository;

    /**
     * Ghi nhan thanh toan khi yeu cau dang ky duoc duyet. {@code method} de trong thi mac dinh la "free" neu goi
     * mien phi, nguoc lai la "other".
     */
    public PlanPayment record(PlanRegistration registration, Subscription subscription, String method,
                              String reference, AuthUser admin) {
        PlanSnapshot plan = registration.getPlan();
        PlanPayment payment = new PlanPayment();
        payment.setRestaurantId(registration.getRestaurantId());
        payment.setOwnerId(registration.getOwnerId());
        payment.setRegistrationId(registration.getId());
        payment.setSubscriptionId(subscription.getId());
        payment.setPlanId(plan.getPlanId());
        payment.setPlanName(plan.getName());
        payment.setDurationDays(plan.getDurationDays());
        payment.setAmount(plan.getPrice());
        payment.setCurrency(plan.getCurrency());
        payment.setMethod(normalizeMethod(method, plan.getPrice()));
        payment.setReference(reference == null || reference.isBlank() ? null : reference.trim());
        payment.setPaidAt(Instant.now());
        payment.setPeriodStart(subscription.getStartDate());
        payment.setPeriodEnd(subscription.getEndDate());
        payment.setRecordedBy(admin.id());
        return mongoTemplate.insert(payment);
    }

    /** Kiem tra som phuong thuc thanh toan hop le (de loi 400 xay ra truoc khi kich hoat goi). */
    public void validateMethod(String method) {
        normalizeMethod(method, 0);
    }

    /** Lich su thanh toan cua nha hang cua Owner, moi nhat truoc. */
    public PageResult<PlanPaymentView> listMine(AuthUser me, Integer page, Integer limit) {
        if (Ids.blank(me.restaurantId())) {
            return new PageResult<>(List.of(), 0, PageResult.safePage(page), PageResult.safeLimit(limit));
        }
        Query query = new Query(Criteria.where("restaurantId").is(MongoPaging.oid(me.restaurantId())))
                .with(Sort.by(Sort.Direction.DESC, "paidAt"));
        return MongoPaging.map(MongoPaging.page(mongoTemplate, query, PlanPayment.class, page, limit), this::views);
    }

    /** Owner xem mot thanh toan cua nha hang minh (nha hang khac duoc coi nhu khong ton tai). */
    public PlanPaymentView getMine(AuthUser me, String id) {
        PlanPayment payment = find(id);
        if (me.restaurantId() == null || !me.restaurantId().equals(payment.getRestaurantId())) {
            throw notFound();
        }
        return views(List.of(payment)).get(0);
    }

    public PageResult<PlanPaymentView> adminPage(String restaurantId, String method, String from, String to,
                                                 Integer page, Integer limit) {
        List<Criteria> filters = new ArrayList<>();
        if (!Ids.blank(restaurantId)) {
            filters.add(Criteria.where("restaurantId").is(MongoPaging.oid(restaurantId)));
        }
        if (!Ids.blank(method)) {
            String m = method.trim().toLowerCase(Locale.ROOT);
            if (!PlanPayment.METHODS.contains(m)) {
                throw ApiException.badRequest("INVALID_METHOD", "method phai la mot trong " + PlanPayment.METHODS + ".");
            }
            filters.add(Criteria.where("method").is(m));
        }
        Instant fromInstant = parseDate(from, "from", false);
        Instant toInstant = parseDate(to, "to", true);
        if (fromInstant != null && toInstant != null && !toInstant.isAfter(fromInstant)) {
            throw ApiException.badRequest("INVALID_DATE_RANGE", "to phai sau from.");
        }
        if (fromInstant != null) filters.add(Criteria.where("paidAt").gte(fromInstant));
        if (toInstant != null) filters.add(Criteria.where("paidAt").lt(toInstant));

        Query query = new Query().with(Sort.by(Sort.Direction.DESC, "paidAt"));
        if (!filters.isEmpty()) {
            query.addCriteria(new Criteria().andOperator(filters.toArray(new Criteria[0])));
        }
        return MongoPaging.map(MongoPaging.page(mongoTemplate, query, PlanPayment.class, page, limit), this::views);
    }

    public PlanPaymentView adminGet(String id) {
        return views(List.of(find(id))).get(0);
    }

    // ---- noi bo ----

    private PlanPayment find(String id) {
        PlanPayment payment = mongoTemplate.findById(Ids.require(id, "paymentId"), PlanPayment.class);
        if (payment == null) throw notFound();
        return payment;
    }

    private static ApiException notFound() {
        return ApiException.notFound("PAYMENT_NOT_FOUND", "Khong tim thay giao dich thanh toan.");
    }

    private static String normalizeMethod(String method, long price) {
        if (method == null || method.isBlank()) {
            return price == 0 ? PlanPayment.METHOD_FREE : PlanPayment.METHOD_OTHER;
        }
        String m = method.trim().toLowerCase(Locale.ROOT);
        if (!PlanPayment.METHODS.contains(m)) {
            throw ApiException.badRequest("INVALID_METHOD", "paymentMethod phai la mot trong " + PlanPayment.METHODS + ".");
        }
        return m;
    }

    /** yyyy-MM-dd theo gio Viet Nam; "to" tinh den het ngay do (cuoi ngay = dau ngay sau). */
    private static Instant parseDate(String value, String field, boolean endOfDay) {
        if (Ids.blank(value)) return null;
        try {
            LocalDate date = LocalDate.parse(value.trim());
            return (endOfDay ? date.plusDays(1) : date).atStartOfDay(ZONE).toInstant();
        } catch (DateTimeParseException e) {
            throw ApiException.badRequest("INVALID_DATE", field + " phai co dang yyyy-MM-dd.");
        }
    }

    private List<PlanPaymentView> views(Collection<PlanPayment> payments) {
        List<String> restaurantIds = payments.stream().map(PlanPayment::getRestaurantId)
                .filter(rid -> rid != null).distinct().toList();
        Map<String, Restaurant> restaurants = restaurantRepository.findAllById(restaurantIds).stream()
                .collect(Collectors.toMap(Restaurant::getId, Function.identity()));
        return payments.stream()
                .map(p -> PlanPaymentView.of(p, RestaurantRef.from(restaurants.get(p.getRestaurantId()))))
                .toList();
    }
}
