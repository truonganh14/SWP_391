package com.dineaura.service;

import com.dineaura.dto.request.CreateStaffRequest;
import com.dineaura.dto.request.UpdateStaffRequest;
import com.dineaura.dto.response.PageResult;
import com.dineaura.dto.response.StaffAccountView;
import com.dineaura.exception.ApiException;
import com.dineaura.model.Branch;
import com.dineaura.model.Restaurant;
import com.dineaura.model.User;
import com.dineaura.model.enums.Role;
import com.dineaura.repository.BranchRepository;
import com.dineaura.repository.RestaurantRepository;
import com.dineaura.repository.UserRepository;
import com.dineaura.security.AuthUser;
import com.dineaura.util.Ids;
import com.dineaura.util.MongoPaging;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.security.SecureRandom;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Collection;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

/**
 * Owner tao / sua / khoa tai khoan MANAGER, STAFF, KDS (bep) cua nha hang; Manager chi quan ly STAFF, KDS
 * trong chi nhanh cua minh. Moi thao tac deu bi gioi han trong nha hang cua nguoi goi: tai khoan nha hang khac
 * duoc coi nhu khong ton tai.
 */
@Service
@RequiredArgsConstructor
public class StaffAccountService {
    /** Cac role la "nhan vien nha hang" (khong gom OWNER va ADMIN). */
    public static final Set<Role> STAFF_ROLES = EnumSet.of(Role.MANAGER, Role.STAFF, Role.KDS);
    private static final Set<Role> MANAGER_SCOPE = EnumSet.of(Role.STAFF, Role.KDS);
    private static final Set<String> STATUSES = Set.of(User.STATUS_ACTIVE, User.STATUS_INACTIVE, User.STATUS_BANNED);

    /** Bo ky tu mat khau tam: bo cac ky tu de nham (0/O, 1/l/I). */
    private static final String LETTERS = "ABCDEFGHJKLMNPQRSTUVWXYZabcdefghijkmnpqrstuvwxyz";
    private static final String DIGITS = "23456789";
    private static final int TEMP_PASSWORD_LENGTH = 12;

    private final UserRepository userRepository;
    private final BranchRepository branchRepository;
    private final RestaurantRepository restaurantRepository;
    private final SubscriptionService subscriptionService;
    private final SessionService sessionService;
    private final EmailService emailService;
    private final PasswordEncoder passwordEncoder;
    private final MongoTemplate mongoTemplate;
    private final SecureRandom random = new SecureRandom();

    // ---- doc ----

    public PageResult<StaffAccountView> list(AuthUser me, String role, String branchId, String status,
                                             String keyword, Integer page, Integer limit) {
        String restaurantId = requireRestaurant(me);
        Set<Role> scope = scopeOf(me);

        List<Criteria> filters = new ArrayList<>();
        filters.add(Criteria.where("restaurantId").is(MongoPaging.oid(restaurantId)));

        Set<Role> roles = scope;
        if (!Ids.blank(role)) {
            Role wanted = Role.parse(role);
            if (wanted == null || !scope.contains(wanted)) {
                throw ApiException.badRequest("INVALID_ROLE", "role khong hop le.");
            }
            roles = EnumSet.of(wanted);
        }
        filters.add(Criteria.where("role").in(roles.stream().map(Role::name).toList()));

        if (me.is(Role.MANAGER)) {
            filters.add(Criteria.where("branchId").is(MongoPaging.oid(requireOwnBranch(me))));
        } else if (!Ids.blank(branchId)) {
            filters.add(Criteria.where("branchId").is(MongoPaging.oid(branchId)));
        }
        if (!Ids.blank(status)) {
            String s = status.trim().toLowerCase();
            if (!STATUSES.contains(s)) {
                throw ApiException.badRequest("INVALID_STATUS", "status phai la active, inactive hoac banned.");
            }
            filters.add(Criteria.where("status").is(s));
        }
        if (!Ids.blank(keyword)) {
            var pattern = MongoPaging.contains(keyword);
            filters.add(new Criteria().orOperator(Criteria.where("name").regex(pattern),
                    Criteria.where("email").regex(pattern), Criteria.where("phone").regex(pattern)));
        }
        Query query = new Query(new Criteria().andOperator(filters.toArray(new Criteria[0])))
                .with(Sort.by(Sort.Direction.DESC, "createdAt"));
        return MongoPaging.map(MongoPaging.page(mongoTemplate, query, User.class, page, limit), this::toViews);
    }

    public StaffAccountView get(AuthUser me, String id) {
        return toViews(List.of(loadManaged(me, id))).get(0);
    }

    // ---- tao / sua ----

    public StaffAccountView create(AuthUser me, CreateStaffRequest req) {
        String restaurantId = requireRestaurant(me);
        Restaurant restaurant = restaurantRepository.findById(restaurantId)
                .orElseThrow(() -> ApiException.notFound("RESTAURANT_NOT_FOUND", "Khong tim thay nha hang."));
        if (!restaurant.active()) {
            throw ApiException.conflict("RESTAURANT_INACTIVE", "Nha hang dang bi khoa, khong the them tai khoan.");
        }
        Role role = req.role();
        requireAssignable(me, role);
        Branch branch = resolveBranch(me, restaurantId, req.branchId());

        subscriptionService.findCurrent(restaurantId).ifPresent(sub -> {
            Integer max = sub.getPlan().getMaxStaff();
            if (max != null && countStaff(restaurantId) >= max) {
                throw ApiException.conflict("PLAN_LIMIT_EXCEEDED",
                        "Goi " + sub.getPlan().getName() + " chi cho phep toi da " + max
                                + " tai khoan nhan vien. Hay nang cap goi de them tai khoan.");
            }
        });

        String email = req.normalizedEmail();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw ApiException.conflict("EMAIL_EXISTS", "Email da duoc su dung.");
        }
        String tempPassword = generateTempPassword();
        User user = new User();
        user.setEmail(email);
        user.setName(req.name().trim());
        user.setPhone(blankToNull(req.phone()));
        user.setRole(role);
        user.setStatus(User.STATUS_ACTIVE);
        // Mat khau tam duoc gui toi dung email nay; nhan vien phai doi ngay lan dang nhap dau.
        user.setIsVerified(true);
        user.setIsFirstLogin(true);
        user.setRestaurantId(restaurantId);
        user.setBranchId(branch.getId());
        user.setPassword(passwordEncoder.encode(tempPassword));
        try {
            user = userRepository.save(user);
        } catch (DuplicateKeyException e) {
            throw ApiException.conflict("EMAIL_EXISTS", "Email da duoc su dung.");
        }
        if (role == Role.MANAGER) addManager(branch.getId(), user.getId());

        emailService.sendStaffAccount(email, user.getName(), restaurant.getName(), role, tempPassword);
        return toViews(List.of(user)).get(0);
    }

    public StaffAccountView update(AuthUser me, String id, UpdateStaffRequest req) {
        User user = loadManaged(me, id);
        Role oldRole = user.getRole();
        String oldBranchId = user.getBranchId();

        if (req.name() != null) user.setName(req.name().trim());
        if (req.phone() != null) user.setPhone(blankToNull(req.phone()));
        if (req.role() != null && req.role() != oldRole) {
            requireAssignable(me, req.role());
            user.setRole(req.role());
        }
        if (!Ids.blank(req.branchId()) && !req.branchId().trim().equals(oldBranchId)) {
            if (me.is(Role.MANAGER)) {
                throw ApiException.forbidden("Quan ly khong duoc chuyen nhan vien sang chi nhanh khac.");
            }
            user.setBranchId(resolveBranch(me, user.getRestaurantId(), req.branchId()).getId());
        }
        user = userRepository.save(user);

        if (oldRole == Role.MANAGER) removeManager(oldBranchId, user.getId());
        if (user.getRole() == Role.MANAGER) addManager(user.getBranchId(), user.getId());
        return toViews(List.of(user)).get(0);
    }

    // ---- khoa / mo khoa / dat lai mat khau ----

    /**
     * Khoa (isActive=false) hoac mo khoa nhan vien. Khoa thi moi phien dang nhap bi thu hoi ngay. Tai khoan bi
     * Super Admin cam (banned) thi Owner khong mo lai duoc.
     */
    public StaffAccountView setActive(AuthUser me, String id, boolean active) {
        User user = loadManaged(me, id);
        if (active) {
            if (User.STATUS_BANNED.equals(user.getStatus())) {
                throw new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_BANNED_BY_ADMIN",
                        "Tai khoan nay bi quan tri he thong khoa, ban khong the mo lai.");
            }
            user.setStatus(User.STATUS_ACTIVE);
            user.setFailedLoginAttempts(0);
            user.setLockedUntil(null);
            user = userRepository.save(user);
        } else {
            if (User.STATUS_ACTIVE.equals(user.getStatus())) user.setStatus(User.STATUS_INACTIVE);
            user = userRepository.save(user);
            sessionService.terminateAll(user.getId());
        }
        return toViews(List.of(user)).get(0);
    }

    /** Cap lai mat khau tam (gui qua email), buoc doi mat khau o lan dang nhap sau va dang xuat moi phien cu. */
    public void resetPassword(AuthUser me, String id) {
        User user = loadManaged(me, id);
        String tempPassword = generateTempPassword();
        user.setPassword(passwordEncoder.encode(tempPassword));
        user.setIsFirstLogin(true);
        user.setFailedLoginAttempts(0);
        user.setLockedUntil(null);
        user.setTokensValidAfter(Instant.now());
        userRepository.save(user);
        sessionService.revokeAllRefresh(user.getId());
        String restaurantName = restaurantRepository.findById(user.getRestaurantId())
                .map(Restaurant::getName).orElse("DineAura");
        emailService.sendStaffAccount(user.getEmail(), user.getName(), restaurantName, user.getRole(), tempPassword);
    }

    // ---- noi bo ----

    /** Role ma nguoi goi duoc quan ly. */
    private Set<Role> scopeOf(AuthUser me) {
        if (me.is(Role.OWNER)) return STAFF_ROLES;
        if (me.is(Role.MANAGER)) return MANAGER_SCOPE;
        throw ApiException.forbidden("Ban khong co quyen quan ly tai khoan nhan vien.");
    }

    private void requireAssignable(AuthUser me, Role role) {
        if (!scopeOf(me).contains(role)) {
            throw ApiException.forbidden(me.is(Role.MANAGER)
                    ? "Quan ly chi duoc tao / gan vai tro STAFF hoac KDS."
                    : "Chi duoc tao / gan vai tro MANAGER, STAFF hoac KDS.");
        }
    }

    /** Owner phai chi ro chi nhanh thuoc nha hang minh; Manager luon la chi nhanh cua minh. */
    private Branch resolveBranch(AuthUser me, String restaurantId, String requestedBranchId) {
        String branchId;
        if (me.is(Role.MANAGER)) {
            branchId = requireOwnBranch(me);
            if (!Ids.blank(requestedBranchId) && !branchId.equals(requestedBranchId.trim())) {
                throw ApiException.forbidden("Quan ly chi duoc thao tac trong chi nhanh cua minh.");
            }
        } else {
            if (Ids.blank(requestedBranchId)) {
                throw ApiException.badRequest("BRANCH_REQUIRED", "Hay chon chi nhanh cho nhan vien.");
            }
            branchId = Ids.require(requestedBranchId, "branchId");
        }
        Branch branch = branchRepository.findById(branchId).orElse(null);
        if (branch == null || Boolean.TRUE.equals(branch.getIsDeleted())
                || !restaurantId.equals(branch.getRestaurantId())) {
            throw ApiException.notFound("BRANCH_NOT_FOUND", "Khong tim thay chi nhanh.");
        }
        return branch;
    }

    private User loadManaged(AuthUser me, String id) {
        String restaurantId = requireRestaurant(me);
        Set<Role> scope = scopeOf(me);
        User user = userRepository.findById(Ids.require(id, "userId")).orElse(null);
        boolean visible = user != null && restaurantId.equals(user.getRestaurantId())
                && user.getRole() != null && scope.contains(user.getRole())
                && (!me.is(Role.MANAGER) || Objects.equals(requireOwnBranch(me), user.getBranchId()));
        if (!visible) {
            throw ApiException.notFound("STAFF_NOT_FOUND", "Khong tim thay tai khoan nhan vien.");
        }
        return user;
    }

    private String requireRestaurant(AuthUser me) {
        if (Ids.blank(me.restaurantId())) {
            throw ApiException.badRequest("RESTAURANT_REQUIRED", "Ban chua co nha hang. Hay tao nha hang truoc.");
        }
        return me.restaurantId();
    }

    private String requireOwnBranch(AuthUser me) {
        if (Ids.blank(me.branchId())) {
            throw ApiException.forbidden("Tai khoan quan ly chua duoc gan chi nhanh.");
        }
        return me.branchId();
    }

    private long countStaff(String restaurantId) {
        return mongoTemplate.count(new Query(Criteria.where("restaurantId").is(MongoPaging.oid(restaurantId))
                .and("role").in(STAFF_ROLES.stream().map(Role::name).toList())), User.class);
    }

    private void addManager(String branchId, String userId) {
        if (branchId == null) return;
        mongoTemplate.updateFirst(new Query(Criteria.where("_id").is(new ObjectId(branchId))),
                new Update().addToSet("managerIds", new ObjectId(userId)), Branch.class);
    }

    private void removeManager(String branchId, String userId) {
        if (branchId == null) return;
        mongoTemplate.updateFirst(new Query(Criteria.where("_id").is(new ObjectId(branchId))),
                new Update().pull("managerIds", new ObjectId(userId)), Branch.class);
    }

    private List<StaffAccountView> toViews(Collection<User> users) {
        List<String> branchIds = users.stream().map(User::getBranchId).filter(Objects::nonNull).distinct().toList();
        Map<String, String> names = new HashMap<>();
        branchRepository.findAllById(branchIds).forEach(b -> names.put(b.getId(), b.getName()));
        return users.stream().map(u -> StaffAccountView.of(u, names.get(u.getBranchId()))).toList();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    /** Mat khau tam 12 ky tu, luon co chu va so (dung chinh sach mat khau chung). */
    String generateTempPassword() {
        String all = LETTERS + DIGITS;
        char[] chars = new char[TEMP_PASSWORD_LENGTH];
        chars[0] = LETTERS.charAt(random.nextInt(LETTERS.length()));
        chars[1] = DIGITS.charAt(random.nextInt(DIGITS.length()));
        for (int i = 2; i < chars.length; i++) {
            chars[i] = all.charAt(random.nextInt(all.length()));
        }
        for (int i = chars.length - 1; i > 0; i--) {   // tron de chu/so khong luon o dau
            int j = random.nextInt(i + 1);
            char tmp = chars[i];
            chars[i] = chars[j];
            chars[j] = tmp;
        }
        return new String(chars);
    }
}
