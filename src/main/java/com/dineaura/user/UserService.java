package com.dineaura.user;

import com.dineaura.common.ApiException;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.user.dto.UpdateProfileRequest;
import com.dineaura.user.dto.UserResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@Service
@RequiredArgsConstructor
public class UserService {
    private static final List<Role> OPERATIONAL_ROLES = List.of(Role.MANAGER, Role.STAFF, Role.KDS);
    private static final int MIN_PASSWORD_LENGTH = 6;
    private static final int MAX_PASSWORD_BYTES = 72;

    private final UserRepository userRepository;
    private final TenantService tenants;
    private final MongoTemplate mongo;
    private final PasswordEncoder passwordEncoder;

    public UserResponse getProfile() {
        return UserResponse.from(userRepository.findById(tenants.getCurrentUserId())
                .orElseThrow(UserService::userNotFound));
    }

    public UserResponse updateProfile(UpdateProfileRequest req) {
        String userId = tenants.getCurrentUserId();
        Update update = new Update().currentDate("updatedAt");
        if (req.name() != null && !req.name().isBlank()) update.set("name", req.name().trim());
        if (req.phone() != null) update.set("phone", req.phone().trim());
        if (req.avatar() != null) update.set("avatar", req.avatar().trim());
        // Field-level update preserves authorization assignments changed concurrently.
        User user = mongo.findAndModify(query(where("id").is(userId)), update,
                FindAndModifyOptions.options().returnNew(true), User.class);
        if (user == null) {
            throw userNotFound();
        }
        return UserResponse.from(user);
    }

    /**
     * WF1-owned operational account creation coordinated by WF2 branch staff management.
     * Reuses WF1 User model, unique email index, and BCrypt PasswordEncoder.
     * Requires an explicit initial password (never generates and discards an undeliverable password).
     */
    public User createOperationalAccount(String rawEmail, String rawPassword, String fullName, String phone,
                                         String avatar, Role role, String restaurantId, String initialBranchId) {
        requireOperationalRole(role);
        if (rawEmail == null || rawEmail.isBlank()) {
            throw ApiException.badRequest("INVALID_REQUEST", "Email la bat buoc.");
        }
        if (fullName == null || fullName.isBlank()) {
            throw ApiException.badRequest("INVALID_REQUEST", "Ho ten la bat buoc.");
        }
        requireValidInitialPassword(rawPassword);
        if (role != Role.MANAGER && (initialBranchId == null || initialBranchId.isBlank())) {
            throw ApiException.badRequest("INVALID_REQUEST", "Chi nhanh khoi tao la bat buoc cho STAFF va KDS.");
        }

        String email = rawEmail.trim().toLowerCase(Locale.ROOT);
        userRepository.ensureIndexes();
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw duplicateEmail();
        }

        User user = new User();
        user.setEmail(email);
        user.setPassword(passwordEncoder.encode(rawPassword));
        user.setName(fullName.trim());
        user.setPhone(normalizeOptional(phone));
        user.setAvatar(normalizeOptional(avatar));
        user.setRole(role);
        user.setStatus(User.STATUS_ACTIVE);
        user.setIsVerified(true);
        user.setIsFirstLogin(true);
        user.setRestaurantId(restaurantId);
        // MANAGER assignments live in Branch.managerIds; STAFF and KDS use User.branchId.
        user.setBranchId(role == Role.MANAGER ? null : initialBranchId);

        try {
            return userRepository.save(user);
        } catch (DuplicateKeyException ex) {
            throw duplicateEmail();
        }
    }

    /**
     * Compensation rollback if a newly provisioned Manager fails to attach to Branch.managerIds
     * or fails to persist its initial BranchStaffAssignment metadata.
     */
    public void rollbackUnassignedNewManager(String userId, String restaurantId) {
        mongo.remove(query(where("id").is(userId)
                .and("restaurantId").is(restaurantId)
                .and("role").is(Role.MANAGER)
                .and("branchId").isNull()), User.class);
    }

    /**
     * Compensation rollback if a newly provisioned STAFF/KDS account fails to persist
     * its initial BranchStaffAssignment metadata. Scoped strictly to the newly inserted record.
     */
    public void rollbackNewlyCreatedOperationalUser(String userId, String restaurantId,
                                                    Role expectedRole, String expectedBranchId) {
        if (expectedRole != Role.STAFF && expectedRole != Role.KDS) {
            return;
        }
        mongo.remove(query(where("id").is(userId)
                .and("restaurantId").is(restaurantId)
                .and("role").is(expectedRole)
                .and("branchId").is(expectedBranchId)), User.class);
    }

    public Optional<User> findOperationalUserInRestaurant(String userId, String restaurantId) {
        return Optional.ofNullable(mongo.findOne(
                query(where("id").is(userId).and("restaurantId").is(restaurantId).and("role").in(OPERATIONAL_ROLES)),
                User.class));
    }

    public List<User> findOperationalUsersInRestaurant(String restaurantId, List<Role> roles) {
        List<Role> safeRoles = (roles == null || roles.isEmpty())
                ? OPERATIONAL_ROLES
                : roles.stream().filter(OPERATIONAL_ROLES::contains).toList();
        if (safeRoles.isEmpty()) {
            return List.of();
        }
        return mongo.find(query(where("restaurantId").is(restaurantId).and("role").in(safeRoles)), User.class);
    }

    public List<User> findUsersByIdsInRestaurant(String restaurantId, Collection<String> userIds, List<Role> roles) {
        if (userIds == null || userIds.isEmpty()) {
            return List.of();
        }
        return mongo.find(query(where("restaurantId").is(restaurantId)
                .and("id").in(userIds)
                .and("role").in(roles)), User.class);
    }

    public List<User> findBranchAssignedUsers(String restaurantId, String branchId) {
        return mongo.find(query(where("restaurantId").is(restaurantId)
                .and("branchId").is(branchId)
                .and("role").in(Role.STAFF, Role.KDS)), User.class);
    }

    /**
     * Field-level update of WF1 operational user profile fields (and optional STAFF <-> KDS role).
     * Never modifies email, password, restaurantId, or escalates role beyond WF1 operational policy.
     */
    public Optional<User> updateOperationalAccountProfile(String userId, String restaurantId, Role expectedRole,
                                                          String expectedBranchId, String fullName, String phone,
                                                          String avatar, Role newRole) {
        return updateOperationalAccountProfile(userId, restaurantId, expectedRole, expectedBranchId,
                fullName, phone, avatar, newRole, null);
    }

    /**
     * Single-document atomic update combining WF1 operational profile fields, optional STAFF <-> KDS
     * role change, and optional STAFF/KDS single-branch transfer. Refuses to modify Super Admin BANNED
     * accounts, and requires active status when transferring branches.
     */
    public Optional<User> updateOperationalAccountProfile(String userId, String restaurantId, Role expectedRole,
                                                          String expectedBranchId, String fullName, String phone,
                                                          String avatar, Role newRole, String targetBranchId) {
        requireOperationalRole(expectedRole);
        if (newRole != null) {
            requireOperationalRole(newRole);
            if (newRole != expectedRole && (expectedRole == Role.MANAGER || newRole == Role.MANAGER)) {
                throw ApiException.conflict("ROLE_CONFLICT",
                        "Khong duoc chuyen doi vai tro lien quan den MANAGER qua cap nhat nhan su chi nhanh.");
            }
        }
        if (targetBranchId != null) {
            if (expectedRole != Role.STAFF && expectedRole != Role.KDS) {
                throw ApiException.conflict("ROLE_CONFLICT",
                        "Chi ap dung chuyen chi nhanh truc tiep cho STAFF va KDS.");
            }
            if (expectedBranchId == null || expectedBranchId.isBlank()) {
                throw ApiException.badRequest("INVALID_REQUEST", "Thieu chi nhanh hien tai khi chuyen chi nhanh.");
            }
        }

        Criteria scope = where("id").is(userId)
                .and("restaurantId").is(restaurantId)
                .and("role").is(expectedRole);
        if (targetBranchId != null) {
            scope.and("status").regex("^" + User.STATUS_ACTIVE + "$", "i");
        } else {
            scope.and("status").not().regex("^" + User.STATUS_BANNED + "$", "i");
        }
        if (expectedBranchId != null) {
            scope.and("branchId").is(expectedBranchId);
        }

        Update update = new Update().currentDate("updatedAt");
        if (fullName != null) {
            update.set("name", fullName.trim());
        }
        if (phone != null) {
            String trimmed = phone.trim();
            if (trimmed.isEmpty()) {
                update.unset("phone");
            } else {
                update.set("phone", trimmed);
            }
        }
        if (avatar != null) {
            String trimmed = avatar.trim();
            if (trimmed.isEmpty()) {
                update.unset("avatar");
            } else {
                update.set("avatar", trimmed);
            }
        }
        if (newRole != null && newRole != expectedRole) {
            update.set("role", newRole);
        }
        if (targetBranchId != null) {
            update.set("branchId", targetBranchId);
        }
        return Optional.ofNullable(mongo.findAndModify(query(scope), update,
                FindAndModifyOptions.options().returnNew(true), User.class));
    }

    /**
     * Compensation restore for standalone MongoDB when a secondary BranchStaffAssignment update
     * fails after an atomic User profile/role/transfer update.
     */
    public void restoreOperationalAccountSnapshot(String userId, String restaurantId,
                                                  Role currentRole, String currentBranchId,
                                                  String originalName, String originalPhone, String originalAvatar,
                                                  Role originalRole, String originalBranchId) {
        Criteria scope = where("id").is(userId)
                .and("restaurantId").is(restaurantId)
                .and("role").is(currentRole);
        if (currentBranchId != null) {
            scope.and("branchId").is(currentBranchId);
        }
        Update restore = new Update()
                .set("name", originalName)
                .set("role", originalRole)
                .currentDate("updatedAt");
        if (originalPhone == null) {
            restore.unset("phone");
        } else {
            restore.set("phone", originalPhone);
        }
        if (originalAvatar == null) {
            restore.unset("avatar");
        } else {
            restore.set("avatar", originalAvatar);
        }
        if (originalBranchId == null) {
            restore.unset("branchId");
        } else {
            restore.set("branchId", originalBranchId);
        }
        mongo.updateFirst(query(scope), restore, User.class);
    }

    /**
     * Atomically assigns or transfers an active single-branch operational user (STAFF/KDS) to a verified branch.
     */
    public Optional<User> assignSingleBranch(String userId, String restaurantId, Role role,
                                             String expectedCurrentBranchId, String targetBranchId) {
        if (role != Role.STAFF && role != Role.KDS) {
            throw ApiException.conflict("ROLE_CONFLICT", "Chi ap dung phan cong don chi nhanh cho STAFF va KDS.");
        }
        Criteria scope = where("id").is(userId)
                .and("restaurantId").is(restaurantId)
                .and("role").is(role)
                .and("status").regex("^" + User.STATUS_ACTIVE + "$", "i");
        if (expectedCurrentBranchId == null) {
            scope.and("branchId").isNull();
        } else {
            scope.and("branchId").is(expectedCurrentBranchId);
        }
        return Optional.ofNullable(mongo.findAndModify(query(scope),
                Update.update("branchId", targetBranchId).currentDate("updatedAt"),
                FindAndModifyOptions.options().returnNew(true), User.class));
    }

    /**
     * Atomically revokes branch assignment for STAFF/KDS without locking or deleting the WF1 User account.
     */
    public Optional<User> clearSingleBranch(String userId, String restaurantId, Role role, String expectedBranchId) {
        if (role != Role.STAFF && role != Role.KDS) {
            throw ApiException.conflict("ROLE_CONFLICT", "Chi ap dung go phan cong don chi nhanh cho STAFF va KDS.");
        }
        Criteria scope = where("id").is(userId)
                .and("restaurantId").is(restaurantId)
                .and("role").is(role)
                .and("branchId").is(expectedBranchId);
        return Optional.ofNullable(mongo.findAndModify(query(scope),
                new Update().unset("branchId").currentDate("updatedAt"),
                FindAndModifyOptions.options().returnNew(true), User.class));
    }

    /**
     * WF1-owned account status toggle (active <-> inactive). Refuses to override Super Admin bans.
     */
    public Optional<User> updateOperationalAccountStatus(String userId, String restaurantId, Role expectedRole,
                                                         String expectedBranchId, boolean active) {
        requireOperationalRole(expectedRole);
        String targetStatus = active ? User.STATUS_ACTIVE : User.STATUS_INACTIVE;
        Criteria scope = where("id").is(userId)
                .and("restaurantId").is(restaurantId)
                .and("role").is(expectedRole)
                .and("status").not().regex("^" + User.STATUS_BANNED + "$", "i");
        if (expectedBranchId != null) {
            scope.and("branchId").is(expectedBranchId);
        }
        return Optional.ofNullable(mongo.findAndModify(query(scope),
                Update.update("status", targetStatus).currentDate("updatedAt"),
                FindAndModifyOptions.options().returnNew(true), User.class));
    }

    private static void requireOperationalRole(Role role) {
        if (role == null || !OPERATIONAL_ROLES.contains(role)) {
            throw ApiException.badRequest("INVALID_ROLE", "Vai tro chi chap nhan MANAGER, STAFF hoac KDS.");
        }
    }

    private static String normalizeOptional(String value) {
        if (value == null) return null;
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }

    private static void requireValidInitialPassword(String rawPassword) {
        if (rawPassword == null || rawPassword.isBlank()) {
            throw ApiException.badRequest("PASSWORD_REQUIRED",
                    "Mat khau khoi tao la bat buoc (WF1 chua co kenh gui email moi tu dong).");
        }
        if (rawPassword.length() < MIN_PASSWORD_LENGTH
                || rawPassword.getBytes(StandardCharsets.UTF_8).length > MAX_PASSWORD_BYTES) {
            throw ApiException.badRequest("INVALID_PASSWORD",
                    "Mat khau khoi tao phai co tu 6 ky tu va toi da 72 byte UTF-8.");
        }
    }

    private static ApiException duplicateEmail() {
        return ApiException.conflict("DUPLICATE_EMAIL", "Email da duoc su dung.");
    }

    private static ApiException userNotFound() {
        return ApiException.notFound("USER_NOT_FOUND", "Khong tim thay nguoi dung.");
    }
}
