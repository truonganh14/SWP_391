package com.dineaura.admin;

import com.dineaura.auth.AuthService;
import com.dineaura.common.ApiException;
import com.dineaura.common.PageResult;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.security.CurrentUser;
import com.dineaura.user.Role;
import com.dineaura.user.User;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

/** WF1 - Admin: danh sach, chi tiet, khoa (banned) / mo tai khoan, mo khoa tam do nhap sai mat khau. */
@Service
@RequiredArgsConstructor
public class AdminUserService {
    private final MongoTemplate mongo;
    private final AuthService auth;

    public PageResult<Map<String, Object>> list(String q, String role, String status, Integer page, Integer limit) {
        int p = PageResult.safePage(page);
        int l = Math.min(PageResult.safeLimit(limit), 100);
        Criteria c = new Criteria();
        if (q != null && !q.isBlank()) {
            String rx = Pattern.quote(q.trim());
            c = c.orOperator(where("name").regex(rx, "i"), where("email").regex(rx, "i"));
        }
        if (role != null && !role.isBlank()) {
            Role r = Role.parse(role);
            if (r == null) throw ApiException.badRequest("INVALID_ROLE", "Vai tro khong hop le.");
            c = c.and("role").is(r);
        }
        if (status != null && !status.isBlank()) c = c.and("status").is(status.trim().toLowerCase());

        Query query = query(c);
        long total = mongo.count(query, User.class);
        List<User> users = mongo.find(query.with(Sort.by(Sort.Direction.DESC, "createdAt"))
                .skip((long) (p - 1) * l).limit(l), User.class);
        Map<String, String> restaurantNames = mongo.find(query(where("id").in(users.stream()
                        .map(User::getRestaurantId).filter(id -> id != null && ObjectId.isValid(id)).distinct().toList())),
                Restaurant.class).stream().collect(Collectors.toMap(Restaurant::getId, r -> nz(r.getName()), (a, b) -> a));
        return new PageResult<>(users.stream().map(u -> view(u, restaurantNames.get(u.getRestaurantId()))).toList(),
                total, p, l);
    }

    public Map<String, Object> detail(String id) {
        User u = require(id);
        Restaurant r = u.getRestaurantId() == null ? null : mongo.findById(u.getRestaurantId(), Restaurant.class);
        return view(u, r == null ? null : r.getName());
    }

    /** status: active hoac banned. Khoa thi thu hoi moi token dang dung. Khong dong vao tai khoan ADMIN. */
    public Map<String, Object> setStatus(String id, String status) {
        String target = status == null ? "" : status.trim().toLowerCase();
        if (!User.STATUS_ACTIVE.equals(target) && !User.STATUS_BANNED.equals(target)) {
            throw ApiException.badRequest("INVALID_STATUS", "Trang thai chi nhan active hoac banned.");
        }
        User u = requireNotAdmin(id);
        mongo.updateFirst(query(where("id").is(u.getId())),
                Update.update("status", target).currentDate("updatedAt"), User.class);
        if (User.STATUS_BANNED.equals(target)) auth.revokeTokens(u.getId());
        return detail(id);
    }

    /** Mo khoa tam (tai khoan bi khoa 15 phut do nhap sai mat khau nhieu lan). */
    public Map<String, Object> unlock(String id) {
        User u = requireNotAdmin(id);
        mongo.updateFirst(query(where("id").is(u.getId())),
                new Update().set("failedLoginAttempts", 0).unset("lockedUntil"), User.class);
        return detail(id);
    }

    private User require(String id) {
        User u = ObjectId.isValid(id) ? mongo.findById(id, User.class) : null;
        if (u == null) throw ApiException.notFound("USER_NOT_FOUND", "Khong tim thay tai khoan.");
        return u;
    }

    private User requireNotAdmin(String id) {
        User u = require(id);
        if (u.getRole() == Role.ADMIN || u.getId().equals(CurrentUser.require().id())) {
            throw ApiException.forbidden("Khong the thay doi tai khoan quan tri.");
        }
        return u;
    }

    private static Map<String, Object> view(User u, String restaurantName) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("_id", u.getId());
        m.put("id", u.getId());
        m.put("name", u.getName());
        m.put("email", u.getEmail());
        m.put("phone", u.getPhone());
        m.put("role", u.getRole());
        m.put("status", u.getStatus());
        m.put("isVerified", u.getIsVerified());
        m.put("locked", u.temporarilyLocked());
        m.put("lockedUntil", u.temporarilyLocked() ? u.getLockedUntil() : null);
        m.put("restaurantId", u.getRestaurantId());
        m.put("restaurantName", restaurantName);
        m.put("lastLoginAt", u.getLastLoginAt());
        m.put("createdAt", u.getCreatedAt());
        return m;
    }

    private static String nz(String s) {
        return s == null ? "" : s;
    }
}
