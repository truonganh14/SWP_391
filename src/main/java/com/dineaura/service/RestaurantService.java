package com.dineaura.service;

import com.dineaura.dto.request.RestaurantPayload;
import com.dineaura.dto.request.RestaurantRequest;
import com.dineaura.dto.response.PageResult;
import com.dineaura.dto.response.RestaurantView;
import com.dineaura.dto.response.SubscriptionView;
import com.dineaura.exception.ApiException;
import com.dineaura.model.Restaurant;
import com.dineaura.model.User;
import com.dineaura.repository.RestaurantRepository;
import com.dineaura.repository.UserRepository;
import com.dineaura.security.AuthUser;
import com.dineaura.util.Ids;
import com.dineaura.util.MongoPaging;
import com.dineaura.util.Slugs;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RestaurantService {
    /** Trang thai nha hang chi co active / inactive (khoa) - giong backend cu. Viec "cho duyet" nam o yeu cau dang ky goi. */
    private static final Set<String> STATUSES = Set.of(Restaurant.STATUS_ACTIVE, Restaurant.STATUS_INACTIVE);

    private final RestaurantRepository restaurantRepository;
    private final UserRepository userRepository;
    private final BranchService branchService;
    private final SubscriptionService subscriptionService;
    private final PlanPaymentService planPaymentService;
    private final BankAccountUpdater bankUpdater;
    private final MongoTemplate mongoTemplate;

    // ---- Owner (WF1 buoc 2) ----

    /** Owner tao nha hang cua minh (moi Owner mot nha hang). Nha hang chi van hanh duoc khi co goi dang hoat dong. */
    public RestaurantView create(AuthUser me, RestaurantRequest req) {
        User owner = userRepository.findById(me.id())
                .orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "Khong tim thay nguoi dung."));
        if (!Ids.blank(owner.getRestaurantId())) {
            throw ApiException.conflict("RESTAURANT_EXISTS", "Tai khoan nay da co nha hang.");
        }

        Restaurant restaurant = new Restaurant();
        restaurant.setOwnerId(owner.getId());
        restaurant.setName(req.name().trim());
        restaurant.setSlug(uniqueSlug(req.name()));
        if (req.logoLink() != null) restaurant.setLogoLink(req.logoLink().trim());
        restaurant.setStatus(Restaurant.STATUS_ACTIVE);
        applySettings(restaurant, req, true);
        restaurant = restaurantRepository.save(restaurant);

        owner.setRestaurantId(restaurant.getId());
        userRepository.save(owner);
        return views(List.of(restaurant)).get(0);
    }

    /** Nha hang cua Owner, kem lich su thanh toan goi (frontend chinh hien o trang goi dich vu). */
    public RestaurantView getMine(AuthUser me) {
        return withHistory(me, views(List.of(findMine(me))).get(0));
    }

    public RestaurantView updateMine(AuthUser me, RestaurantRequest req) {
        return updateMine(me, new RestaurantPayload(req.name(), req.logoLink(), req.currency(), req.timezone(),
                req.taxRate(), null));
    }

    /**
     * Sua nha hang theo kieu "tung phan": truong nao vang mat thi giu nguyen. Doi ten thi sinh lai slug va ten moi
     * khong duoc trung nha hang khac (khong phan biet hoa thuong).
     */
    public RestaurantView updateMine(AuthUser me, RestaurantPayload payload) {
        Restaurant restaurant = findMine(me);
        if (payload.name() != null && !payload.name().equals(restaurant.getName())) {
            if (nameTaken(payload.name(), restaurant.getId())) {
                throw ApiException.conflict("NAME_EXISTED", "Ten nha hang da ton tai.");
            }
            restaurant.setName(payload.name());
            restaurant.setSlug(uniqueSlug(payload.name(), restaurant.getId()));
        }
        if (payload.logoLink() != null) restaurant.setLogoLink(payload.logoLink());
        applySettings(restaurant, payload.currency(), payload.timezone(), payload.taxRate(), false);
        if (payload.bank() != null && !payload.bank().isEmpty()) {
            restaurant.setDefaultBankAccount(bankUpdater.apply(restaurant.getDefaultBankAccount(), payload.bank()));
        }
        return withHistory(me, views(List.of(restaurantRepository.save(restaurant))).get(0));
    }

    private RestaurantView withHistory(AuthUser me, RestaurantView view) {
        return view.withPaymentHistory(planPaymentService.listMine(me, 1, 200).items());
    }

    private boolean nameTaken(String name, String exceptId) {
        Criteria criteria = Criteria.where("name")
                .regex(Pattern.compile("^" + Pattern.quote(name.trim()) + "$", Pattern.CASE_INSENSITIVE));
        Query query = new Query(criteria);
        if (exceptId != null) query.addCriteria(Criteria.where("_id").ne(MongoPaging.oid(exceptId)));
        return mongoTemplate.exists(query, Restaurant.class);
    }

    private Restaurant findMine(AuthUser me) {
        if (Ids.blank(me.restaurantId())) {
            throw ApiException.notFound("RESTAURANT_NOT_FOUND", "Ban chua co nha hang.");
        }
        return restaurantRepository.findById(me.restaurantId())
                .orElseThrow(() -> ApiException.notFound("RESTAURANT_NOT_FOUND", "Khong tim thay nha hang."));
    }

    /** create=true: dien gia tri mac dinh (VND, gio Viet Nam, thue 10%) cho field khong gui. */
    private void applySettings(Restaurant restaurant, RestaurantRequest req, boolean create) {
        applySettings(restaurant, req.currency(), req.timezone(), req.taxRate(), create);
    }

    private void applySettings(Restaurant restaurant, String currency, String timezone, Double taxRate,
                               boolean create) {
        Restaurant.Settings s = restaurant.getSettings() != null ? restaurant.getSettings()
                : new Restaurant.Settings();
        if (currency != null && !currency.isBlank()) {
            s.setCurrency(currency.trim().toUpperCase());
        } else if (create || s.getCurrency() == null) {
            s.setCurrency("VND");
        }
        if (timezone != null && !timezone.isBlank()) {
            try {
                ZoneId.of(timezone.trim());
            } catch (DateTimeException e) {
                throw ApiException.badRequest("INVALID_TIMEZONE", "Mui gio khong hop le.");
            }
            s.setTimezone(timezone.trim());
        } else if (create || s.getTimezone() == null) {
            s.setTimezone("Asia/Ho_Chi_Minh");
        }
        if (taxRate != null) {
            if (taxRate < 0 || taxRate > 100) {
                throw ApiException.badRequest("INVALID_FIELDS", "taxRate phai tu 0 den 100.");
            }
            s.setTaxRate(taxRate);
        } else if (create || s.getTaxRate() == null) {
            s.setTaxRate(10d);
        }
        restaurant.setSettings(s);
    }

    /** slug tu ten nha hang; trung thi them hau to -2, -3... */
    private String uniqueSlug(String name) {
        return uniqueSlug(name, null);
    }

    /** Nhu {@link #uniqueSlug(String)} nhung bo qua nha hang {@code exceptId} (chinh no khi doi ten). */
    private String uniqueSlug(String name, String exceptId) {
        String base = Slugs.of(name);
        String slug = base;
        for (int i = 2; slugTaken(slug, exceptId); i++) {
            slug = base + "-" + i;
        }
        return slug;
    }

    private boolean slugTaken(String slug, String exceptId) {
        Query query = new Query(Criteria.where("slug").is(slug));
        if (exceptId != null) query.addCriteria(Criteria.where("_id").ne(MongoPaging.oid(exceptId)));
        return mongoTemplate.exists(query, Restaurant.class);
    }

    // ---- Super Admin (WF1 buoc 4) ----

    public PageResult<RestaurantView> adminPage(String status, String keyword, Integer page, Integer limit) {
        Query query = new Query().with(Sort.by(Sort.Direction.DESC, "createdAt"));
        if (!Ids.blank(status)) {
            String s = status.trim().toLowerCase();
            if (!STATUSES.contains(s)) {
                throw ApiException.badRequest("INVALID_STATUS", "status phai la active hoac inactive.");
            }
            query.addCriteria(Criteria.where("status").is(s));
        }
        if (!Ids.blank(keyword)) {
            query.addCriteria(Criteria.where("name").regex(MongoPaging.contains(keyword)));
        }
        return MongoPaging.map(MongoPaging.page(mongoTemplate, query, Restaurant.class, page, limit), this::views);
    }

    public RestaurantView adminGet(String id) {
        return views(List.of(getById(id))).get(0);
    }

    /** Mo khoa ("active") hoac khoa ("inactive") nha hang. */
    public RestaurantView adminSetStatus(String id, String status) {
        String s = status == null ? "" : status.trim().toLowerCase();
        if (!STATUSES.contains(s)) {
            throw ApiException.badRequest("INVALID_STATUS", "status phai la active hoac inactive.");
        }
        Restaurant restaurant = getById(id);
        restaurant.setStatus(s);
        return views(List.of(restaurantRepository.save(restaurant))).get(0);
    }

    public Restaurant getById(String id) {
        return restaurantRepository.findById(Ids.require(id, "restaurantId"))
                .orElseThrow(() -> ApiException.notFound("RESTAURANT_NOT_FOUND", "Khong tim thay nha hang."));
    }

    /** Ghep chu so huu, so chi nhanh, goi hien tai cho ca danh sach bang cac truy van gop. */
    private List<RestaurantView> views(List<Restaurant> restaurants) {
        List<String> restaurantIds = restaurants.stream().map(Restaurant::getId).toList();
        List<String> ownerIds = restaurants.stream().map(Restaurant::getOwnerId)
                .filter(oid -> oid != null).distinct().toList();
        Map<String, User> owners = userRepository.findAllById(ownerIds).stream()
                .collect(Collectors.toMap(User::getId, Function.identity()));
        Map<String, Long> branchCounts = branchService.countByRestaurants(restaurantIds);
        Map<String, SubscriptionView> subscriptions = subscriptionService.currentViews(restaurantIds);
        return restaurants.stream()
                .map(r -> RestaurantView.of(r, owners.get(r.getOwnerId()), branchCounts.getOrDefault(r.getId(), 0L),
                        subscriptions.get(r.getId())))
                .toList();
    }
}
