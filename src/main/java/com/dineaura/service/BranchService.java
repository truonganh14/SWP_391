package com.dineaura.service;

import com.dineaura.dto.request.BranchRequest;
import com.dineaura.dto.response.BranchAdminView;
import com.dineaura.dto.response.PageResult;
import com.dineaura.dto.response.RestaurantRef;
import com.dineaura.exception.ApiException;
import com.dineaura.model.Branch;
import com.dineaura.model.Restaurant;
import com.dineaura.repository.BranchRepository;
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

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class BranchService {
    private final BranchRepository branchRepository;
    private final RestaurantRepository restaurantRepository;
    private final SubscriptionService subscriptionService;
    private final MongoTemplate mongoTemplate;

    // ---- dung chung ----

    /** So chi nhanh chua xoa cua nha hang. */
    public long countByRestaurant(String restaurantId) {
        return mongoTemplate.count(
                new Query(Criteria.where("restaurantId").is(MongoPaging.oid(restaurantId))
                        .and("isDeleted").ne(true)), Branch.class);
    }

    /** Dem gop cho nhieu nha hang (danh sach admin). Nha hang chua co chi nhanh thi khong co key. */
    public Map<String, Long> countByRestaurants(Collection<String> restaurantIds) {
        Map<String, Long> counts = new HashMap<>();
        if (restaurantIds.isEmpty()) return counts;
        Query query = new Query(Criteria.where("restaurantId").in(MongoPaging.oids(restaurantIds))
                .and("isDeleted").ne(true));
        query.fields().include("restaurantId");
        for (Branch b : mongoTemplate.find(query, Branch.class)) {
            counts.merge(b.getRestaurantId(), 1L, Long::sum);
        }
        return counts;
    }

    // ---- Owner (WF1 buoc 2) ----

    public List<Branch> listMine(AuthUser me) {
        String restaurantId = requireRestaurantId(me);
        Query query = new Query(Criteria.where("restaurantId").is(MongoPaging.oid(restaurantId))
                .and("isDeleted").ne(true)).with(Sort.by(Sort.Direction.ASC, "createdAt"));
        return mongoTemplate.find(query, Branch.class);
    }

    public Branch getMine(AuthUser me, String id) {
        String restaurantId = requireRestaurantId(me);
        Branch branch = branchRepository.findById(Ids.require(id, "branchId")).orElse(null);
        // Chi nhanh cua nha hang khac duoc coi nhu khong ton tai, de khong lo thong tin.
        if (branch == null || Boolean.TRUE.equals(branch.getIsDeleted())
                || !restaurantId.equals(branch.getRestaurantId())) {
            throw ApiException.notFound("BRANCH_NOT_FOUND", "Khong tim thay chi nhanh.");
        }
        return branch;
    }

    public Branch create(AuthUser me, BranchRequest req) {
        String restaurantId = requireRestaurantId(me);
        Restaurant restaurant = restaurantRepository.findById(restaurantId)
                .orElseThrow(() -> ApiException.notFound("RESTAURANT_NOT_FOUND", "Khong tim thay nha hang."));
        if (Restaurant.STATUS_INACTIVE.equals(restaurant.getStatus())) {
            throw ApiException.conflict("RESTAURANT_INACTIVE", "Nha hang dang bi khoa, khong the them chi nhanh.");
        }
        // Chua co goi (dang onboarding) thi cho tao; da co goi thi phai trong gioi han cua goi.
        subscriptionService.findCurrent(restaurantId).ifPresent(sub -> {
            Integer max = sub.getPlan().getMaxBranches();
            if (max != null && countByRestaurant(restaurantId) >= max) {
                throw ApiException.conflict("PLAN_LIMIT_EXCEEDED",
                        "Goi " + sub.getPlan().getName() + " chi cho phep toi da " + max
                                + " chi nhanh. Hay nang cap goi de them chi nhanh.");
            }
        });

        Branch branch = new Branch();
        branch.setRestaurantId(restaurantId);
        apply(branch, req);
        return branchRepository.save(branch);
    }

    public Branch updateMine(AuthUser me, String id, BranchRequest req) {
        Branch branch = getMine(me, id);
        apply(branch, req);
        return branchRepository.save(branch);
    }

    private void apply(Branch branch, BranchRequest req) {
        branch.setName(req.name().trim());
        branch.setAddress(req.address().trim());
        if (req.phone() != null) branch.setPhone(req.phone().trim());
        if (req.openingHours() != null) {
            List<Branch.OpeningHour> hours = new ArrayList<>();
            for (BranchRequest.OpeningHourRequest h : req.openingHours()) {
                Branch.OpeningHour oh = new Branch.OpeningHour();
                oh.setDayOfWeek(h.dayOfWeek().trim());
                oh.setOpenTime(h.openTime().trim());
                oh.setCloseTime(h.closeTime().trim());
                hours.add(oh);
            }
            branch.setOpeningHours(hours);
        }
    }

    private String requireRestaurantId(AuthUser me) {
        if (Ids.blank(me.restaurantId())) {
            throw ApiException.badRequest("RESTAURANT_REQUIRED", "Ban chua co nha hang. Hay tao nha hang truoc.");
        }
        return me.restaurantId();
    }

    // ---- Super Admin (WF1 buoc 4) ----

    public PageResult<BranchAdminView> adminPage(String restaurantId, Boolean isActive, String keyword,
                                                 Integer page, Integer limit) {
        Query query = new Query(Criteria.where("isDeleted").ne(true))
                .with(Sort.by(Sort.Direction.DESC, "createdAt"));
        if (!Ids.blank(restaurantId)) {
            query.addCriteria(Criteria.where("restaurantId").is(MongoPaging.oid(restaurantId)));
        }
        if (isActive != null) {
            query.addCriteria(isActive
                    ? Criteria.where("isActive").is(true)
                    : Criteria.where("isActive").ne(true));
        }
        if (!Ids.blank(keyword)) {
            var pattern = MongoPaging.contains(keyword);
            query.addCriteria(new Criteria().orOperator(
                    Criteria.where("name").regex(pattern), Criteria.where("address").regex(pattern)));
        }
        return MongoPaging.map(MongoPaging.page(mongoTemplate, query, Branch.class, page, limit), this::toAdminViews);
    }

    public BranchAdminView adminSetActive(String id, boolean active) {
        Branch branch = branchRepository.findById(Ids.require(id, "branchId"))
                .filter(b -> !Boolean.TRUE.equals(b.getIsDeleted()))
                .orElseThrow(() -> ApiException.notFound("BRANCH_NOT_FOUND", "Khong tim thay chi nhanh."));
        branch.setIsActive(active);
        return toAdminViews(List.of(branchRepository.save(branch))).get(0);
    }

    private List<BranchAdminView> toAdminViews(List<Branch> branches) {
        List<String> restaurantIds = branches.stream().map(Branch::getRestaurantId)
                .filter(rid -> rid != null).distinct().toList();
        Map<String, Restaurant> restaurants = restaurantRepository.findAllById(restaurantIds).stream()
                .collect(Collectors.toMap(Restaurant::getId, Function.identity()));
        return branches.stream()
                .map(b -> BranchAdminView.of(b, RestaurantRef.from(restaurants.get(b.getRestaurantId()))))
                .toList();
    }
}
