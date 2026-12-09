package com.dineaura.service;

import com.dineaura.dto.response.AdminUserView;
import com.dineaura.dto.response.PageResult;
import com.dineaura.dto.response.RestaurantRef;
import com.dineaura.exception.ApiException;
import com.dineaura.model.Restaurant;
import com.dineaura.model.User;
import com.dineaura.model.enums.Role;
import com.dineaura.repository.RestaurantRepository;
import com.dineaura.repository.UserRepository;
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
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Muc 12: Super Admin xem, tim kiem, khoa va mo khoa moi tai khoan trong he thong. */
@Service
@RequiredArgsConstructor
public class AdminUserService {
    private static final Set<String> STATUSES = Set.of(User.STATUS_ACTIVE, User.STATUS_INACTIVE, User.STATUS_BANNED);

    private final UserRepository userRepository;
    private final RestaurantRepository restaurantRepository;
    private final SessionService sessionService;
    private final MongoTemplate mongoTemplate;

    public PageResult<AdminUserView> page(String role, String status, String restaurantId, String keyword,
                                          Boolean verified, Integer page, Integer limit) {
        List<Criteria> filters = new ArrayList<>();
        if (!Ids.blank(role)) {
            Role wanted = Role.parse(role);
            if (wanted == null) {
                throw ApiException.badRequest("INVALID_ROLE", "role phai la ADMIN, OWNER, MANAGER, STAFF hoac KDS.");
            }
            filters.add(Criteria.where("role").is(wanted.name()));
        }
        if (!Ids.blank(status)) {
            String s = status.trim().toLowerCase();
            if (!STATUSES.contains(s)) {
                throw ApiException.badRequest("INVALID_STATUS", "status phai la active, inactive hoac banned.");
            }
            filters.add(Criteria.where("status").is(s));
        }
        if (!Ids.blank(restaurantId)) {
            filters.add(Criteria.where("restaurantId").is(MongoPaging.oid(restaurantId)));
        }
        if (verified != null) {
            filters.add(verified ? Criteria.where("isVerified").is(true) : Criteria.where("isVerified").ne(true));
        }
        if (!Ids.blank(keyword)) {
            var pattern = MongoPaging.contains(keyword);
            filters.add(new Criteria().orOperator(
                    Criteria.where("name").regex(pattern), Criteria.where("email").regex(pattern),
                    Criteria.where("phone").regex(pattern)));
        }
        Query query = new Query().with(Sort.by(Sort.Direction.DESC, "createdAt"));
        if (!filters.isEmpty()) {
            query.addCriteria(new Criteria().andOperator(filters.toArray(new Criteria[0])));
        }
        return MongoPaging.map(MongoPaging.page(mongoTemplate, query, User.class, page, limit), this::toViews);
    }

    public AdminUserView get(String id) {
        return toViews(List.of(load(id))).get(0);
    }

    /**
     * Khoa (isActive=false -> banned, thu hoi moi phien dang nhap) hoac mo khoa (active, xoa luon khoa tam do nhap
     * sai mat khau). Khong tu khoa minh va khong dong vao tai khoan ADMIN khac de tranh tu khoa chinh he thong.
     */
    public AdminUserView setActive(AuthUser me, String id, boolean active) {
        User user = load(id);
        if (user.getId().equals(me.id())) {
            throw ApiException.badRequest("CANNOT_MODIFY_SELF", "Ban khong the tu khoa / mo khoa tai khoan cua minh.");
        }
        if (user.getRole() == Role.ADMIN) {
            throw ApiException.forbidden("Khong the khoa / mo khoa tai khoan quan tri he thong.");
        }
        if (active) {
            user.setStatus(User.STATUS_ACTIVE);
            user.setFailedLoginAttempts(0);
            user.setLockedUntil(null);
            user = userRepository.save(user);
        } else {
            user.setStatus(User.STATUS_BANNED);
            user = userRepository.save(user);
            sessionService.terminateAll(user.getId());
        }
        return toViews(List.of(user)).get(0);
    }

    private User load(String id) {
        return userRepository.findById(Ids.require(id, "userId"))
                .orElseThrow(() -> ApiException.notFound("USER_NOT_FOUND", "Khong tim thay tai khoan."));
    }

    private List<AdminUserView> toViews(Collection<User> users) {
        List<String> restaurantIds = users.stream().map(User::getRestaurantId)
                .filter(rid -> rid != null).distinct().toList();
        Map<String, Restaurant> restaurants = restaurantRepository.findAllById(restaurantIds).stream()
                .collect(Collectors.toMap(Restaurant::getId, Function.identity()));
        return users.stream()
                .map(u -> AdminUserView.of(u, RestaurantRef.from(restaurants.get(u.getRestaurantId()))))
                .toList();
    }
}
