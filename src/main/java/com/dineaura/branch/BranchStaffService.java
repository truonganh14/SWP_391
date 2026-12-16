package com.dineaura.branch;

import com.dineaura.activity.AuditLogWriter;
import com.dineaura.common.ApiException;
import com.dineaura.common.Ids;
import com.dineaura.common.PageResult;
import com.dineaura.common.tenant.TenantContext;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantStatus;
import com.dineaura.user.Role;
import com.dineaura.user.User;
import com.dineaura.user.UserService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.bson.types.ObjectId;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.MongoPersistentEntityIndexResolver;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

/**
 * WF2 operational personnel & branch assignment service.
 * Delegates User identity, password hashing, profile fields, and account status to WF1 UserService.
 * Owns branch assignment lifecycle (Branch.managerIds for MANAGER, coordinated User.branchId for STAFF/KDS,
 * and branch_staff_assignments relational metadata).
 */
@Slf4j
@Service
@RequiredArgsConstructor(onConstructor_ = @Autowired)
public class BranchStaffService {
    private static final List<Role> OPERATIONAL_ROLES = List.of(Role.MANAGER, Role.STAFF, Role.KDS);

    private final MongoTemplate mongo;
    private final TenantService tenants;
    private final BranchSubscription subscriptions;
    private final BranchMutationLock mutations;
    private final UserService userService;
    private final AtomicBoolean assignmentIndexesEnsured = new AtomicBoolean(false);
    private final AuditLogWriter auditLogs;

    BranchStaffService(MongoTemplate mongo, TenantService tenants, BranchSubscription subscriptions,
                       BranchMutationLock mutations, UserService userService) {
        this(mongo, tenants, subscriptions, mutations, userService, new AuditLogWriter(null));
    }

    public PageResult<BranchStaffResponse> list(String branchId, String roleFilter, String statusFilter,
                                                String assignmentStatusFilter, String search,
                                                Integer page, Integer limit) {
        TenantContext tenant = requireManagementTenant();
        Branch branch = requireBranch(branchId);
        subscriptions.requireEntitlement(loadRestaurant(tenant));

        Role parsedRole = parseOptionalOperationalRole(roleFilter);
        String parsedAccountStatus = parseOptionalAccountStatusFilter(statusFilter);
        String parsedAssignmentStatus = parseOptionalAssignmentStatusFilter(assignmentStatusFilter);
        String normalizedSearch = normalizeSearch(search);

        Map<String, BranchStaffAssignment> metadataByUser = loadBranchAssignments(tenant.restaurantId(), branch.getId());
        Map<String, BranchStaffResponse> rows = new LinkedHashMap<>();

        // Active Managers come authoritatively from Branch.managerIds.
        List<String> branchManagerIds = managerIds(branch);
        if (!branchManagerIds.isEmpty()) {
            List<User> managers = userService.findUsersByIdsInRestaurant(
                    tenant.restaurantId(), branchManagerIds, List.of(Role.MANAGER));
            for (User manager : managers) {
                BranchStaffAssignment meta = metadataByUser.get(manager.getId());
                Instant assignedAt = activeAssignedAt(meta, manager);
                rows.put(manager.getId(), BranchStaffResponse.from(
                        manager, branch.getId(), BranchAssignmentStatus.ACTIVE.name(), assignedAt, null));
            }
        }

        // Active Staff & KDS come authoritatively from User.branchId in this restaurant.
        List<User> branchStaff = userService.findBranchAssignedUsers(tenant.restaurantId(), branch.getId());
        for (User member : branchStaff) {
            BranchStaffAssignment meta = metadataByUser.get(member.getId());
            Instant assignedAt = activeAssignedAt(meta, member);
            rows.put(member.getId(), BranchStaffResponse.from(
                    member, branch.getId(), BranchAssignmentStatus.ACTIVE.name(), assignedAt, null));
        }

        // Include REMOVED assignment records when requested (REMOVED or ALL).
        if ("REMOVED".equals(parsedAssignmentStatus) || "ALL".equals(parsedAssignmentStatus)) {
            List<String> removedUserIds = metadataByUser.values().stream()
                    .filter(a -> a.getStatus() == BranchAssignmentStatus.REMOVED)
                    .map(BranchStaffAssignment::getUserId)
                    .filter(id -> !rows.containsKey(id))
                    .toList();
            if (!removedUserIds.isEmpty()) {
                List<User> removedUsers = userService.findUsersByIdsInRestaurant(
                        tenant.restaurantId(), removedUserIds, OPERATIONAL_ROLES);
                for (User removed : removedUsers) {
                    BranchStaffAssignment meta = metadataByUser.get(removed.getId());
                    rows.put(removed.getId(), BranchStaffResponse.from(
                            removed, branch.getId(), BranchAssignmentStatus.REMOVED.name(),
                            meta.getAssignedAt(), meta.getRemovedAt()));
                }
            }
        }

        List<BranchStaffResponse> filtered = rows.values().stream()
                .filter(item -> "ALL".equals(parsedAssignmentStatus)
                        || parsedAssignmentStatus.equals(item.assignmentStatus()))
                .filter(item -> parsedRole == null || parsedRole.name().equals(item.role()))
                .filter(item -> matchesAccountStatusFilter(item.accountStatus(), parsedAccountStatus))
                .filter(item -> matchesSearch(item, normalizedSearch))
                .sorted(staffComparator())
                .toList();

        return paginate(filtered, page, limit);
    }

    public PageResult<BranchStaffResponse> listCandidates(String branchId, String roleFilter, String search,
                                                          Integer page, Integer limit) {
        TenantContext tenant = requireManagementTenant();
        Branch branch = requireBranch(branchId);
        subscriptions.requireEntitlement(loadRestaurant(tenant));

        Role parsedRole = parseOptionalOperationalRole(roleFilter);
        if (tenant.role() == Role.MANAGER && parsedRole == Role.MANAGER) {
            throw ApiException.forbidden("Manager cannot assign Manager accounts.");
        }
        List<Role> allowedRoles = parsedRole != null
                ? List.of(parsedRole)
                : (tenant.role() == Role.OWNER ? OPERATIONAL_ROLES : List.of(Role.STAFF, Role.KDS));
        String normalizedSearch = normalizeSearch(search);

        Set<String> currentManagers = new HashSet<>(managerIds(branch));
        List<User> candidates = userService.findOperationalUsersInRestaurant(tenant.restaurantId(), allowedRoles);

        List<BranchStaffResponse> filtered = candidates.stream()
                .filter(User::accountActive)
                .filter(user -> {
                    if (user.getRole() == Role.MANAGER) {
                        return tenant.role() == Role.OWNER && !currentManagers.contains(user.getId());
                    }
                    if (branch.getId().equals(user.getBranchId())) {
                        return false;
                    }
                    if (tenant.role() == Role.MANAGER) {
                        // Manager can only pick unassigned STAFF/KDS or ones from another branch they manage.
                        return user.getBranchId() == null || tenant.branchIds().contains(user.getBranchId());
                    }
                    return true;
                })
                .map(user -> {
                    String currentBranch = user.getRole() == Role.MANAGER ? null : user.getBranchId();
                    String assignStatus = currentBranch == null ? "UNASSIGNED" : BranchAssignmentStatus.ACTIVE.name();
                    return BranchStaffResponse.from(user, currentBranch, assignStatus, null, null);
                })
                .filter(item -> matchesSearch(item, normalizedSearch))
                .sorted(staffComparator())
                .toList();

        return paginate(filtered, page, limit);
    }

    public BranchStaffResponse getDetail(String branchId, String userId) {
        TenantContext tenant = requireManagementTenant();
        Branch branch = requireBranch(branchId);
        String validUserId = canonicalId(userId, "userId");
        subscriptions.requireEntitlement(loadRestaurant(tenant));

        User user = requireAssignedOperationalUser(tenant, branch, validUserId);
        BranchStaffAssignment meta = findAssignment(tenant.restaurantId(), branch.getId(), validUserId);
        Instant assignedAt = activeAssignedAt(meta, user);
        return BranchStaffResponse.from(user, branch.getId(), BranchAssignmentStatus.ACTIVE.name(), assignedAt, null);
    }

    public BranchStaffResponse create(String branchId, BranchStaffRequest.Create request) {
        TenantContext tenant = requireManagementTenant();
        String validBranchId = canonicalId(branchId, "branchId");
        Role targetRole = parseRequiredOperationalRole(request.role());
        if (tenant.role() == Role.MANAGER && targetRole == Role.MANAGER) {
            throw ApiException.forbidden("Manager cannot create Manager accounts.");
        }

        try (var lease = mutations.acquire(tenant.restaurantId())) {
            Branch branch = requireBranch(validBranchId);
            Restaurant restaurant = loadRestaurant(tenant);
            if (restaurant.getStatus() != RestaurantStatus.active) {
                throw ApiException.conflict("RESTAURANT_INACTIVE", "The restaurant is inactive.");
            }
            subscriptions.requireEntitlement(restaurant);
            lease.checkpoint();

            User created = userService.createOperationalAccount(
                    request.email(),
                    request.password(),
                    request.fullName(),
                    request.phone(),
                    request.avatar(),
                    targetRole,
                    tenant.restaurantId(),
                    targetRole == Role.MANAGER ? null : branch.getId()
            );

            if (targetRole == Role.MANAGER) {
                try {
                    lease.checkpoint();
                    var result = mongo.updateFirst(
                            query(where("id").is(branch.getId())
                                    .and("restaurantId").is(tenant.restaurantId())
                                    .and("isDeleted").ne(true)
                                    .and("managerIds").ne(created.getId())),
                            new Update().addToSet("managerIds", created.getId()).currentDate("updatedAt"),
                            Branch.class
                    );
                    if (result.getMatchedCount() == 0) {
                        compensateNewManager(tenant.restaurantId(), branch.getId(), created.getId(), false);
                        throw branchNotFound();
                    }
                } catch (RuntimeException ex) {
                    if (!(ex instanceof ApiException api && "BRANCH_NOT_FOUND".equals(api.getErrorCode()))) {
                        compensateNewManager(tenant.restaurantId(), branch.getId(), created.getId(), true);
                    }
                    throw ex;
                }
            }

            Instant now = Instant.now();
            try {
                upsertActiveAssignmentWithRetry(tenant.restaurantId(), branch.getId(), created.getId(), targetRole,
                        tenant.userId(), now);
            } catch (RuntimeException ex) {
                if (targetRole == Role.MANAGER) {
                    compensateNewManager(tenant.restaurantId(), branch.getId(), created.getId(), true);
                } else {
                    compensateNewOperationalUser(tenant.restaurantId(), created.getId(), targetRole, branch.getId());
                }
                throw ex;
            }
            auditLogs.record(tenant, branch, "account", "STAFF_ASSIGNED",
                    "Thêm " + created.getRole().name() + " " + created.getName() + " vào chi nhánh.",
                    "account", created.getId(), created.getName(), Map.of(), staffSnapshot(created, branch.getId(), "ACTIVE"));
            return BranchStaffResponse.from(created, branch.getId(), BranchAssignmentStatus.ACTIVE.name(), now, null);
        }
    }

    public BranchStaffResponse update(String branchId, String userId, BranchStaffRequest.Update request) {
        TenantContext tenant = requireManagementTenant();
        String validBranchId = canonicalId(branchId, "branchId");
        String validUserId = canonicalId(userId, "userId");
        if (request == null || (request.fullName() == null && request.phone() == null
                && request.avatar() == null && request.role() == null && request.targetBranchId() == null)) {
            throw ApiException.badRequest("INVALID_REQUEST", "At least one updatable field is required.");
        }

        Role requestedRole = request.role() == null ? null : parseRequiredOperationalRole(request.role());
        if (tenant.role() == Role.MANAGER && requestedRole == Role.MANAGER) {
            throw ApiException.forbidden("Manager cannot assign or escalate to Manager role.");
        }
        String targetBranchId = request.targetBranchId() == null
                ? null : canonicalId(request.targetBranchId(), "targetBranchId");

        try (var lease = mutations.acquire(tenant.restaurantId())) {
            Branch branch = requireBranch(validBranchId);
            subscriptions.requireEntitlement(loadRestaurant(tenant));

            User existing = requireAssignedOperationalUser(tenant, branch, validUserId);
            if (tenant.role() == Role.MANAGER && existing.getRole() == Role.MANAGER) {
                throw ApiException.forbidden("Manager cannot update Manager accounts.");
            }
            if (User.STATUS_BANNED.equalsIgnoreCase(existing.getStatus())) {
                throw accountBannedByAdmin("Account was banned by a platform administrator and cannot be modified here.");
            }

            Role effectiveRole = existing.getRole();
            Role roleUpdate = null;
            if (requestedRole != null && requestedRole != existing.getRole()) {
                // Only OWNER may switch peer operational roles (STAFF <-> KDS); MANAGER cannot change any role.
                if (tenant.role() != Role.OWNER) {
                    throw ApiException.forbidden("Only an owner can change an operational role between STAFF and KDS.");
                }
                // Prevent unauthorized role-tier escalation/demotion across WF1 role boundaries.
                if (existing.getRole() == Role.MANAGER || requestedRole == Role.MANAGER) {
                    throw ApiException.conflict("ROLE_CONFLICT",
                            "Role tier transitions involving MANAGER are not permitted via branch staff update.");
                }
                roleUpdate = requestedRole;
                effectiveRole = requestedRole;
            }

            boolean transferring = targetBranchId != null && !targetBranchId.equals(branch.getId());
            Branch destinationBranch = branch;
            if (transferring) {
                if (existing.getRole() == Role.MANAGER) {
                    throw ApiException.conflict("ASSIGNMENT_CONFLICT",
                            "Managers support multi-branch assignment. Use assign/remove manager endpoints instead.");
                }
                if (!existing.accountActive()) {
                    throw ApiException.conflict("ACCOUNT_INACTIVE",
                            "Cannot transfer an inactive or locked account to another branch.");
                }
                destinationBranch = requireBranch(targetBranchId);
            }

            BranchStaffAssignment priorSourceMeta = transferring
                    ? findAssignment(tenant.restaurantId(), branch.getId(), existing.getId()) : null;

            lease.checkpoint();
            String expectedBranchId = existing.getRole() == Role.MANAGER ? null : branch.getId();
            User updated = existing;
            boolean hasProfileOrRole = request.fullName() != null || request.phone() != null
                    || request.avatar() != null || roleUpdate != null;
            if (hasProfileOrRole || transferring) {
                // Single-document atomic update on User prevents partial state when profile/role and transfer combine.
                updated = (transferring
                        ? userService.updateOperationalAccountProfile(
                                existing.getId(),
                                tenant.restaurantId(),
                                existing.getRole(),
                                expectedBranchId,
                                request.fullName(),
                                request.phone(),
                                request.avatar(),
                                roleUpdate,
                                destinationBranch.getId())
                        : userService.updateOperationalAccountProfile(
                                existing.getId(),
                                tenant.restaurantId(),
                                existing.getRole(),
                                expectedBranchId,
                                request.fullName(),
                                request.phone(),
                                request.avatar(),
                                roleUpdate))
                        .orElseThrow(() -> resolveConcurrentUserMutationError(
                                tenant.restaurantId(), existing.getId(), branch.getId(), existing.getRole(), transferring));
            }

            Instant assignedAt;
            if (transferring) {
                Instant now = Instant.now();
                boolean sourceMarkedRemoved = false;
                try {
                    markAssignmentRemovedWithRetry(tenant.restaurantId(), branch.getId(), updated.getId(),
                            existing.getRole(), tenant.userId(), now);
                    sourceMarkedRemoved = true;
                    upsertActiveAssignmentWithRetry(tenant.restaurantId(), destinationBranch.getId(), updated.getId(),
                            effectiveRole, tenant.userId(), now);
                } catch (RuntimeException ex) {
                    if (sourceMarkedRemoved) {
                        compensateRestoreActiveAssignment(tenant.restaurantId(), branch.getId(), existing.getId(),
                                existing.getRole(), priorSourceMeta, tenant.userId());
                    }
                    compensateUserSnapshot(tenant.restaurantId(), existing, updated);
                    throw ex;
                }
                assignedAt = now;
            } else {
                BranchStaffAssignment meta = findAssignment(tenant.restaurantId(), branch.getId(), updated.getId());
                if (meta != null && roleUpdate != null) {
                    try {
                        updateAssignmentRoleWithRetry(meta.getId(), tenant.restaurantId(), effectiveRole);
                    } catch (RuntimeException ex) {
                        compensateUserSnapshot(tenant.restaurantId(), existing, updated);
                        throw ex;
                    }
                }
                assignedAt = activeAssignedAt(meta, updated);
            }

            if (!sameStaffSnapshot(existing, updated, branch.getId(), destinationBranch.getId())) {
                if (transferring) {
                    Branch source = requireBranch(branch.getId());
                    auditLogs.record(tenant, source, "account", "STAFF_TRANSFERRED_OUT",
                            "Chuyển nhân sự " + updated.getName() + " sang chi nhánh " + destinationBranch.getName() + ".",
                            "staff", updated.getId(), updated.getName(), staffSnapshot(existing, branch.getId(), "ACTIVE"),
                            staffSnapshot(updated, destinationBranch.getId(), "ACTIVE"));
                }
                auditLogs.record(tenant, destinationBranch, "account", transferring ? "STAFF_TRANSFERRED" : "STAFF_UPDATED",
                        (transferring ? "Chuyển nhân sự " : "Cập nhật nhân sự ") + updated.getName() + ".",
                        "account", updated.getId(), updated.getName(), staffSnapshot(existing, branch.getId(), "ACTIVE"),
                        staffSnapshot(updated, destinationBranch.getId(), "ACTIVE"));
            }
            return BranchStaffResponse.from(updated, destinationBranch.getId(),
                    BranchAssignmentStatus.ACTIVE.name(), assignedAt, null);
        }
    }

    public BranchStaffResponse assignManager(String branchId, BranchStaffRequest.AssignManager request) {
        TenantContext tenant = requireManagementTenant();
        if (tenant.role() != Role.OWNER) {
            throw ApiException.forbidden("Only an owner can assign a manager to a branch.");
        }
        String validBranchId = canonicalId(branchId, "branchId");
        String managerId = canonicalId(request.managerId(), "managerId");

        try (var lease = mutations.acquire(tenant.restaurantId())) {
            Branch branch = requireBranch(validBranchId);
            subscriptions.requireEntitlement(loadRestaurant(tenant));

            User user = userService.findOperationalUserInRestaurant(managerId, tenant.restaurantId())
                    .orElseThrow(BranchStaffService::userNotFound);
            if (user.getRole() != Role.MANAGER) {
                throw ApiException.conflict("ROLE_CONFLICT", "Target user does not have the MANAGER role.");
            }
            requireAssignableAccountStatus(user);

            lease.checkpoint();
            BranchStaffResponse assigned = attachManagerToBranch(tenant, branch, user);
            auditLogs.record(tenant, branch, "account", "MANAGER_ASSIGNED", "Gán Manager " + user.getName() + " cho chi nhánh.",
                    "account", user.getId(), user.getName(), Map.of(), staffSnapshot(user, branch.getId(), "ACTIVE"));
            return assigned;
        }
    }

    public BranchStaffResponse assignStaff(String branchId, String userId, BranchStaffRequest.AssignStaff request) {
        TenantContext tenant = requireManagementTenant();
        String validBranchId = canonicalId(branchId, "branchId");
        String validUserId = canonicalId(userId, "userId");
        Role requestedRole = (request == null || request.role() == null)
                ? null : parseRequiredOperationalRole(request.role());
        boolean transfer = request != null && Boolean.TRUE.equals(request.transfer());

        try (var lease = mutations.acquire(tenant.restaurantId())) {
            Branch branch = requireBranch(validBranchId);
            subscriptions.requireEntitlement(loadRestaurant(tenant));

            User user = userService.findOperationalUserInRestaurant(validUserId, tenant.restaurantId())
                    .orElseThrow(BranchStaffService::userNotFound);

            if (user.getRole() == Role.MANAGER && tenant.role() != Role.OWNER) {
                throw ApiException.forbidden("Only an owner can assign a manager to a branch.");
            }
            if (requestedRole != null && requestedRole != user.getRole()) {
                throw ApiException.conflict("ROLE_CONFLICT",
                        "Requested role does not match the target user's WF1 role.");
            }
            requireAssignableAccountStatus(user);

            if (user.getRole() == Role.MANAGER) {
                lease.checkpoint();
                BranchStaffResponse assigned = attachManagerToBranch(tenant, branch, user);
                auditLogs.record(tenant, branch, "account", "MANAGER_ASSIGNED", "Gán Manager " + user.getName() + " cho chi nhánh.",
                        "staff", user.getId(), user.getName(), Map.of(), staffSnapshot(user, branch.getId(), "ACTIVE"));
                return assigned;
            }

            // STAFF or KDS: single-branch assignment via User.branchId.
            String currentBranchId = user.getBranchId();
            if (branch.getId().equals(currentBranchId)) {
                throw ApiException.conflict("USER_ALREADY_ASSIGNED", "The user is already assigned to this branch.");
            }
            if (currentBranchId != null) {
                if (tenant.role() == Role.MANAGER && !tenant.branchIds().contains(currentBranchId)) {
                    throw ApiException.forbidden("Manager cannot reassign staff from an unassigned branch.");
                }
                if (!transfer) {
                    throw ApiException.conflict("ASSIGNMENT_CONFLICT",
                            "The user is already assigned to another branch. Remove existing assignment or set transfer=true.");
                }
            }

            BranchStaffAssignment priorSourceMeta = currentBranchId != null
                    ? findAssignment(tenant.restaurantId(), currentBranchId, validUserId) : null;

            lease.checkpoint();
            User updated = userService.assignSingleBranch(
                    validUserId, tenant.restaurantId(), user.getRole(), currentBranchId, branch.getId())
                    .orElseThrow(() -> ApiException.conflict("ASSIGNMENT_CONFLICT",
                            "Assignment or account status changed concurrently. Please refresh and retry."));

            Instant now = Instant.now();
            boolean sourceMarkedRemoved = false;
            try {
                if (currentBranchId != null) {
                    markAssignmentRemovedWithRetry(tenant.restaurantId(), currentBranchId, validUserId,
                            updated.getRole(), tenant.userId(), now);
                    sourceMarkedRemoved = true;
                }
                upsertActiveAssignmentWithRetry(tenant.restaurantId(), branch.getId(), validUserId,
                        updated.getRole(), tenant.userId(), now);
            } catch (RuntimeException ex) {
                if (sourceMarkedRemoved) {
                    compensateRestoreActiveAssignment(tenant.restaurantId(), currentBranchId, validUserId,
                            updated.getRole(), priorSourceMeta, tenant.userId());
                }
                compensateSingleBranchAssignment(tenant.restaurantId(), validUserId, updated.getRole(),
                        branch.getId(), currentBranchId);
                throw ex;
            }
            if (currentBranchId != null) {
                Branch source = requireBranch(currentBranchId);
                auditLogs.record(tenant, source, "account", "STAFF_TRANSFERRED_OUT",
                        "Chuyển nhân sự " + updated.getName() + " sang chi nhánh " + branch.getName() + ".",
                        "account", updated.getId(), updated.getName(), staffSnapshot(user, currentBranchId, "ACTIVE"),
                        staffSnapshot(updated, branch.getId(), "ACTIVE"));
            }
            auditLogs.record(tenant, branch, "account", "STAFF_ASSIGNED",
                    "Gán " + updated.getRole().name() + " " + updated.getName() + " vào chi nhánh.",
                    "account", updated.getId(), updated.getName(),
                    staffSnapshot(user, currentBranchId, currentBranchId == null ? "UNASSIGNED" : "ACTIVE"),
                    staffSnapshot(updated, branch.getId(), "ACTIVE"));
            return BranchStaffResponse.from(updated, branch.getId(), BranchAssignmentStatus.ACTIVE.name(), now, null);
        }
    }

    public BranchStaffResponse removeAssignment(String branchId, String userId) {
        TenantContext tenant = requireManagementTenant();
        String validBranchId = canonicalId(branchId, "branchId");
        String validUserId = canonicalId(userId, "userId");

        try (var lease = mutations.acquire(tenant.restaurantId())) {
            Branch branch = requireBranch(validBranchId);
            subscriptions.requireEntitlement(loadRestaurant(tenant));

            if (validUserId.equals(tenant.userId())) {
                throw ApiException.badRequest("CANNOT_MODIFY_SELF", "Cannot remove your own branch assignment.");
            }

            User user = userService.findOperationalUserInRestaurant(validUserId, tenant.restaurantId())
                    .orElseThrow(BranchStaffService::userNotFound);

            if (user.getRole() == Role.MANAGER) {
                if (tenant.role() != Role.OWNER) {
                    throw ApiException.forbidden("Only an owner can remove a manager from a branch.");
                }
                lease.checkpoint();
                var result = mongo.updateFirst(
                        query(where("id").is(branch.getId())
                                .and("restaurantId").is(tenant.restaurantId())
                                .and("isDeleted").ne(true)
                                .and("managerIds").is(validUserId)),
                        new Update().pull("managerIds", validUserId).currentDate("updatedAt"),
                        Branch.class
                );
                if (result.getMatchedCount() == 0) {
                    throw assignmentNotFound();
                }
            } else {
                lease.checkpoint();
                user = userService.clearSingleBranch(
                        validUserId, tenant.restaurantId(), user.getRole(), branch.getId())
                        .orElseThrow(BranchStaffService::assignmentNotFound);
            }

            Instant now = Instant.now();
            BranchStaffAssignment record;
            try {
                record = markAssignmentRemovedWithRetry(
                        tenant.restaurantId(), branch.getId(), validUserId, user.getRole(), tenant.userId(), now);
            } catch (RuntimeException ex) {
                compensateFailedRemoval(tenant.restaurantId(), branch.getId(), validUserId, user.getRole());
                throw ex;
            }
            Instant assignedAt = record != null && record.getAssignedAt() != null
                    ? record.getAssignedAt() : fallbackAssignedAt(user);
            auditLogs.record(tenant, branch, "account", "STAFF_REMOVED", "Gỡ " + user.getRole().name() + " " + user.getName() + " khỏi chi nhánh.",
                    "account", user.getId(), user.getName(), staffSnapshot(user, branch.getId(), "ACTIVE"),
                    staffSnapshot(user, branch.getId(), "REMOVED"));
            return BranchStaffResponse.from(user, branch.getId(), BranchAssignmentStatus.REMOVED.name(),
                    assignedAt, now);
        }
    }

    public BranchStaffResponse updateAccountStatus(String branchId, String userId,
                                                   BranchStaffRequest.StatusUpdate request) {
        TenantContext tenant = requireManagementTenant();
        String validBranchId = canonicalId(branchId, "branchId");
        String validUserId = canonicalId(userId, "userId");
        String targetStatus = resolveTargetAccountStatus(request);

        try (var lease = mutations.acquire(tenant.restaurantId())) {
            Branch branch = requireBranch(validBranchId);
            subscriptions.requireEntitlement(loadRestaurant(tenant));

            if (validUserId.equals(tenant.userId())) {
                throw ApiException.badRequest("CANNOT_MODIFY_SELF", "Cannot lock or unlock your own account.");
            }

            User existing = requireAssignedOperationalUser(tenant, branch, validUserId);
            if (existing.getRole() == Role.MANAGER && tenant.role() != Role.OWNER) {
                throw ApiException.forbidden("Only an owner can lock or unlock a manager account.");
            }
            if (User.STATUS_BANNED.equalsIgnoreCase(existing.getStatus())) {
                throw accountBannedByAdmin("Account was banned by a platform administrator and cannot be modified here.");
            }

            boolean targetActive = User.STATUS_ACTIVE.equals(targetStatus);
            if (existing.getRole() == Role.MANAGER && !targetActive) {
                long otherBranches = countOtherManagedBranches(tenant.restaurantId(), branch.getId(), existing.getId());
                if (otherBranches > 0 && !Boolean.TRUE.equals(request.confirmMultiBranch())) {
                    throw ApiException.conflict("MULTI_BRANCH_MANAGER_LOCK_REQUIRES_CONFIRMATION",
                            "Manager is also assigned to " + otherBranches + " other branch(es). "
                                    + "Locking disables login across all branches. Remove this branch assignment instead, "
                                    + "or resend with confirmMultiBranch=true.");
                }
            }

            lease.checkpoint();
            String expectedBranchId = existing.getRole() == Role.MANAGER ? null : branch.getId();
            User updated = userService.updateOperationalAccountStatus(
                    existing.getId(), tenant.restaurantId(), existing.getRole(), expectedBranchId, targetActive)
                    .orElseThrow(() -> resolveConcurrentUserMutationError(
                            tenant.restaurantId(), existing.getId(), branch.getId(), existing.getRole(), false));

            auditLogs.record(tenant, branch, "account", "STAFF_STATUS_UPDATED", "Cập nhật trạng thái tài khoản " + updated.getName() + ".",
                    "account", updated.getId(), updated.getName(), staffSnapshot(existing, branch.getId(), "ACTIVE"),
                    staffSnapshot(updated, branch.getId(), "ACTIVE"));

            BranchStaffAssignment meta = findAssignment(tenant.restaurantId(), branch.getId(), updated.getId());
            Instant assignedAt = activeAssignedAt(meta, updated);
            return BranchStaffResponse.from(updated, branch.getId(),
                    BranchAssignmentStatus.ACTIVE.name(), assignedAt, null);
        }
    }

    private TenantContext requireManagementTenant() {
        TenantContext tenant = tenants.currentContext();
        if (tenant.role() != Role.OWNER && tenant.role() != Role.MANAGER) {
            throw ApiException.forbidden("Only an owner or assigned manager can manage branch personnel.");
        }
        return tenant;
    }

    private static Map<String, Object> staffSnapshot(User user, String branchId, String assignmentStatus) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("Họ tên", user.getName());
        snapshot.put("Email", user.getEmail());
        snapshot.put("Số điện thoại", user.getPhone());
        snapshot.put("Ảnh đại diện", user.getAvatar());
        snapshot.put("Vai trò", user.getRole() == null ? null : user.getRole().name());
        snapshot.put("Trạng thái tài khoản", BranchStaffResponse.normalizeAccountStatus(user.getStatus()));
        snapshot.put("Chi nhánh", branchId);
        snapshot.put("Phân công", assignmentStatus);
        return snapshot;
    }

    private static boolean sameStaffSnapshot(User left, User right, String leftBranch, String rightBranch) {
        return staffSnapshot(left, leftBranch, "ACTIVE").equals(staffSnapshot(right, rightBranch, "ACTIVE"));
    }

    private Branch requireBranch(String branchId) {
        String validId = canonicalId(branchId, "branchId");
        try {
            return tenants.requireBranch(validId);
        } catch (ApiException failure) {
            if (failure.getStatus() == HttpStatus.FORBIDDEN) {
                throw branchNotFound();
            }
            throw failure;
        }
    }

    private Restaurant loadRestaurant(TenantContext tenant) {
        if (tenant.role() == Role.OWNER) {
            return tenants.requireRestaurant(tenant.restaurantId());
        }
        Query filter = query(where("id").is(tenant.restaurantId()));
        filter.fields().include("status", "subscriptionId", "subscriptionExpireTime");
        Restaurant restaurant = mongo.findOne(filter, Restaurant.class);
        if (restaurant == null) {
            throw ApiException.notFound("RESTAURANT_NOT_FOUND", "The restaurant was not found.");
        }
        return restaurant;
    }

    private User requireAssignedOperationalUser(TenantContext tenant, Branch branch, String userId) {
        User user = userService.findOperationalUserInRestaurant(userId, tenant.restaurantId())
                .orElseThrow(BranchStaffService::userNotFound);
        boolean assigned = user.getRole() == Role.MANAGER
                ? managerIds(branch).contains(user.getId())
                : branch.getId().equals(user.getBranchId());
        if (!assigned) {
            throw userNotFound();
        }
        return user;
    }

    private Map<String, BranchStaffAssignment> loadBranchAssignments(String restaurantId, String branchId) {
        List<BranchStaffAssignment> list = mongo.find(
                query(where("restaurantId").is(restaurantId).and("branchId").is(branchId)),
                BranchStaffAssignment.class
        );
        Map<String, BranchStaffAssignment> map = new HashMap<>();
        for (BranchStaffAssignment item : list) {
            map.put(item.getUserId(), item);
        }
        return map;
    }

    private BranchStaffAssignment findAssignment(String restaurantId, String branchId, String userId) {
        return mongo.findOne(
                query(where("restaurantId").is(restaurantId).and("branchId").is(branchId).and("userId").is(userId)),
                BranchStaffAssignment.class
        );
    }

    private BranchStaffResponse attachManagerToBranch(TenantContext tenant, Branch branch, User manager) {
        if (!BranchService.addManagerIfAbsent(mongo, tenant, branch.getId(), manager.getId())) {
            requireBranch(branch.getId());
            throw ApiException.conflict("USER_ALREADY_ASSIGNED", "The manager is already assigned to this branch.");
        }
        Instant now = Instant.now();
        try {
            upsertActiveAssignmentWithRetry(tenant.restaurantId(), branch.getId(), manager.getId(),
                    Role.MANAGER, tenant.userId(), now);
        } catch (RuntimeException ex) {
            compensateManagerAttachment(tenant.restaurantId(), branch.getId(), manager.getId());
            throw ex;
        }
        return BranchStaffResponse.from(manager, branch.getId(), BranchAssignmentStatus.ACTIVE.name(), now, null);
    }

    private void compensateNewManager(String restaurantId, String branchId, String managerId, boolean pullFromBranch) {
        try {
            if (pullFromBranch) {
                mongo.updateFirst(
                        query(where("id").is(branchId).and("restaurantId").is(restaurantId)),
                        new Update().pull("managerIds", managerId).currentDate("updatedAt"),
                        Branch.class
                );
            }
            userService.rollbackUnassignedNewManager(managerId, restaurantId);
        } catch (RuntimeException rollbackEx) {
            log.warn("Failed to compensate unassigned new manager restaurantId={} branchId={} userId={} error={}",
                    restaurantId, branchId, managerId, rollbackEx.getClass().getSimpleName());
        }
    }

    private void compensateNewOperationalUser(String restaurantId, String userId, Role role, String branchId) {
        try {
            userService.rollbackNewlyCreatedOperationalUser(userId, restaurantId, role, branchId);
        } catch (RuntimeException rollbackEx) {
            log.warn("Failed to compensate newly created operational user restaurantId={} branchId={} userId={} error={}",
                    restaurantId, branchId, userId, rollbackEx.getClass().getSimpleName());
        }
    }

    private void compensateManagerAttachment(String restaurantId, String branchId, String managerId) {
        try {
            mongo.updateFirst(
                    query(where("id").is(branchId).and("restaurantId").is(restaurantId)),
                    new Update().pull("managerIds", managerId).currentDate("updatedAt"),
                    Branch.class
            );
        } catch (RuntimeException rollbackEx) {
            log.warn("Failed to compensate manager attachment restaurantId={} branchId={} userId={} error={}",
                    restaurantId, branchId, managerId, rollbackEx.getClass().getSimpleName());
        }
    }

    private void compensateSingleBranchAssignment(String restaurantId, String userId, Role role,
                                                  String assignedBranchId, String previousBranchId) {
        try {
            if (previousBranchId == null) {
                userService.clearSingleBranch(userId, restaurantId, role, assignedBranchId);
            } else {
                userService.assignSingleBranch(userId, restaurantId, role, assignedBranchId, previousBranchId);
            }
        } catch (RuntimeException rollbackEx) {
            log.warn("Failed to compensate single-branch assignment restaurantId={} userId={} assignedBranchId={} previousBranchId={} error={}",
                    restaurantId, userId, assignedBranchId, previousBranchId, rollbackEx.getClass().getSimpleName());
        }
    }

    private void compensateUserSnapshot(String restaurantId, User original, User mutated) {
        try {
            userService.restoreOperationalAccountSnapshot(
                    original.getId(),
                    restaurantId,
                    mutated.getRole(),
                    mutated.getBranchId(),
                    original.getName(),
                    original.getPhone(),
                    original.getAvatar(),
                    original.getRole(),
                    original.getBranchId()
            );
        } catch (RuntimeException rollbackEx) {
            log.warn("Failed to compensate operational user update restaurantId={} userId={} error={}",
                    restaurantId, original.getId(), rollbackEx.getClass().getSimpleName());
        }
    }

    private void compensateRestoreActiveAssignment(String restaurantId, String branchId, String userId,
                                                   Role role, BranchStaffAssignment priorMeta, String actorId) {
        try {
            Instant assignedAt = priorMeta != null && priorMeta.getAssignedAt() != null
                    ? priorMeta.getAssignedAt() : Instant.now();
            String assignedBy = priorMeta != null && priorMeta.getAssignedBy() != null
                    ? priorMeta.getAssignedBy() : actorId;
            upsertActiveAssignment(restaurantId, branchId, userId, role, assignedBy, assignedAt);
        } catch (RuntimeException rollbackEx) {
            log.warn("Failed to restore active assignment metadata restaurantId={} branchId={} userId={} error={}",
                    restaurantId, branchId, userId, rollbackEx.getClass().getSimpleName());
        }
    }

    private void compensateFailedRemoval(String restaurantId, String branchId, String userId, Role role) {
        try {
            if (role == Role.MANAGER) {
                mongo.updateFirst(
                        query(where("id").is(branchId).and("restaurantId").is(restaurantId).and("isDeleted").ne(true)),
                        new Update().addToSet("managerIds", userId).currentDate("updatedAt"),
                        Branch.class
                );
            } else {
                userService.assignSingleBranch(userId, restaurantId, role, null, branchId);
            }
        } catch (RuntimeException rollbackEx) {
            log.warn("Failed to compensate assignment removal restaurantId={} branchId={} userId={} error={}",
                    restaurantId, branchId, userId, rollbackEx.getClass().getSimpleName());
        }
    }

    private long countOtherManagedBranches(String restaurantId, String currentBranchId, String managerId) {
        return mongo.count(
                query(where("restaurantId").is(restaurantId)
                        .and("isDeleted").ne(true)
                        .and("id").ne(currentBranchId)
                        .and("managerIds").is(managerId)),
                Branch.class
        );
    }

    private ApiException resolveConcurrentUserMutationError(String restaurantId, String userId, String branchId,
                                                            Role expectedRole, boolean requireActive) {
        User current = userService.findOperationalUserInRestaurant(userId, restaurantId).orElse(null);
        if (current == null) {
            return userNotFound();
        }
        if (User.STATUS_BANNED.equalsIgnoreCase(current.getStatus())) {
            return accountBannedByAdmin("Account was banned by a platform administrator and cannot be modified here.");
        }
        if (requireActive && !current.accountActive()) {
            return ApiException.conflict("ACCOUNT_INACTIVE",
                    "Cannot transfer an inactive or locked account to another branch.");
        }
        if (expectedRole != Role.MANAGER && !branchId.equals(current.getBranchId())) {
            return userNotFound();
        }
        return ApiException.conflict("ASSIGNMENT_CONFLICT",
                "Account state or assignment changed concurrently. Please refresh and retry.");
    }

    private static void requireAssignableAccountStatus(User user) {
        if (User.STATUS_BANNED.equalsIgnoreCase(user.getStatus())) {
            throw accountBannedByAdmin("Account was banned by a platform administrator and cannot be assigned.");
        }
        if (!user.accountActive()) {
            throw ApiException.conflict("ACCOUNT_INACTIVE", "Cannot assign an inactive or locked account.");
        }
    }

    private static ApiException accountBannedByAdmin(String message) {
        return new ApiException(HttpStatus.FORBIDDEN, "ACCOUNT_BANNED_BY_ADMIN", message);
    }

    private void upsertActiveAssignmentWithRetry(String restaurantId, String branchId, String userId,
                                                 Role role, String actorId, Instant now) {
        try {
            upsertActiveAssignment(restaurantId, branchId, userId, role, actorId, now);
        } catch (DuplicateKeyException collision) {
            upsertActiveAssignment(restaurantId, branchId, userId, role, actorId, now);
        }
    }

    private BranchStaffAssignment markAssignmentRemovedWithRetry(String restaurantId, String branchId, String userId,
                                                                 Role role, String actorId, Instant now) {
        try {
            return markAssignmentRemoved(restaurantId, branchId, userId, role, actorId, now);
        } catch (DuplicateKeyException collision) {
            return markAssignmentRemoved(restaurantId, branchId, userId, role, actorId, now);
        }
    }

    private void updateAssignmentRoleWithRetry(String assignmentId, String restaurantId, Role effectiveRole) {
        mongo.updateFirst(
                query(where("id").is(assignmentId).and("restaurantId").is(restaurantId)),
                Update.update("role", effectiveRole).currentDate("updatedAt"),
                BranchStaffAssignment.class
        );
    }

    private static Instant activeAssignedAt(BranchStaffAssignment meta, User user) {
        if (meta != null && meta.getStatus() == BranchAssignmentStatus.ACTIVE && meta.getAssignedAt() != null) {
            return meta.getAssignedAt();
        }
        return fallbackAssignedAt(user);
    }

    private void upsertActiveAssignment(String restaurantId, String branchId, String userId,
                                        Role role, String actorId, Instant now) {
        ensureAssignmentIndexes();
        mongo.findAndModify(
                query(where("restaurantId").is(restaurantId).and("branchId").is(branchId).and("userId").is(userId)),
                new Update()
                        .setOnInsert("restaurantId", restaurantId)
                        .setOnInsert("branchId", branchId)
                        .setOnInsert("userId", userId)
                        .setOnInsert("createdAt", now)
                        .set("role", role)
                        .set("status", BranchAssignmentStatus.ACTIVE)
                        .set("assignedAt", now)
                        .set("assignedBy", actorId)
                        .unset("removedAt")
                        .unset("removedBy")
                        .set("updatedAt", now),
                FindAndModifyOptions.options().upsert(true).returnNew(true),
                BranchStaffAssignment.class
        );
    }

    private BranchStaffAssignment markAssignmentRemoved(String restaurantId, String branchId, String userId,
                                                        Role role, String actorId, Instant now) {
        ensureAssignmentIndexes();
        return mongo.findAndModify(
                query(where("restaurantId").is(restaurantId).and("branchId").is(branchId).and("userId").is(userId)),
                new Update()
                        .setOnInsert("restaurantId", restaurantId)
                        .setOnInsert("branchId", branchId)
                        .setOnInsert("userId", userId)
                        .setOnInsert("createdAt", now)
                        .setOnInsert("assignedAt", now)
                        .set("role", role)
                        .set("status", BranchAssignmentStatus.REMOVED)
                        .set("removedAt", now)
                        .set("removedBy", actorId)
                        .set("updatedAt", now),
                FindAndModifyOptions.options().upsert(true).returnNew(true),
                BranchStaffAssignment.class
        );
    }

    private void ensureAssignmentIndexes() {
        if (assignmentIndexesEnsured.compareAndSet(false, true)) {
            var converter = mongo.getConverter();
            if (converter != null) {
                var resolver = new MongoPersistentEntityIndexResolver(converter.getMappingContext());
                var ops = mongo.indexOps(BranchStaffAssignment.class);
                resolver.resolveIndexFor(BranchStaffAssignment.class).forEach(ops::ensureIndex);
            }
        }
    }

    private static Role parseRequiredOperationalRole(String raw) {
        Role parsed = Role.parse(raw);
        if (parsed == null || !OPERATIONAL_ROLES.contains(parsed)) {
            throw ApiException.badRequest("INVALID_ROLE", "Role must be MANAGER, STAFF, or KDS.");
        }
        return parsed;
    }

    private static Role parseOptionalOperationalRole(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        return parseRequiredOperationalRole(raw);
    }

    private static String parseOptionalAccountStatusFilter(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        return switch (normalized) {
            case "ACTIVE", "INACTIVE", "BANNED" -> normalized;
            default -> throw ApiException.badRequest("INVALID_STATUS",
                    "Status filter must strictly match WF1 User.status: ACTIVE, INACTIVE, or BANNED.");
        };
    }

    private static String parseOptionalAssignmentStatusFilter(String raw) {
        if (raw == null || raw.isBlank()) {
            return BranchAssignmentStatus.ACTIVE.name();
        }
        String normalized = raw.trim().toUpperCase(Locale.ROOT);
        return switch (normalized) {
            case "ACTIVE", "REMOVED", "ALL" -> normalized;
            default -> throw ApiException.badRequest("INVALID_STATUS",
                    "Assignment status filter must be ACTIVE, REMOVED, or ALL.");
        };
    }

    private static String resolveTargetAccountStatus(BranchStaffRequest.StatusUpdate request) {
        if (request == null || (request.accountStatus() == null && request.isActive() == null)) {
            throw ApiException.badRequest("INVALID_REQUEST",
                    "Either accountStatus (ACTIVE/INACTIVE) or isActive (true/false) is required.");
        }
        String fromString = null;
        if (request.accountStatus() != null) {
            String normalized = request.accountStatus().trim().toUpperCase(Locale.ROOT);
            fromString = switch (normalized) {
                case "ACTIVE" -> User.STATUS_ACTIVE;
                case "INACTIVE" -> User.STATUS_INACTIVE;
                default -> throw ApiException.badRequest("INVALID_STATUS",
                        "Target accountStatus must strictly be ACTIVE or INACTIVE (BANNED is Super-Admin-only).");
            };
        }
        String fromBool = null;
        if (request.isActive() != null) {
            fromBool = request.isActive() ? User.STATUS_ACTIVE : User.STATUS_INACTIVE;
        }
        if (fromString != null && fromBool != null && !fromString.equals(fromBool)) {
            throw ApiException.badRequest("INVALID_REQUEST", "Conflicting accountStatus and isActive values.");
        }
        return fromString != null ? fromString : fromBool;
    }

    private static boolean matchesAccountStatusFilter(String actualAccountStatus, String filter) {
        if (filter == null) {
            return true;
        }
        return filter.equals(actualAccountStatus);
    }

    private static String normalizeSearch(String search) {
        if (search == null || search.isBlank()) {
            return null;
        }
        return search.trim().toLowerCase(Locale.ROOT);
    }

    private static boolean matchesSearch(BranchStaffResponse item, String needle) {
        if (needle == null) {
            return true;
        }
        return containsIgnoreCase(item.fullName(), needle)
                || containsIgnoreCase(item.email(), needle)
                || containsIgnoreCase(item.phone(), needle);
    }

    private static boolean containsIgnoreCase(String value, String needle) {
        return value != null && value.toLowerCase(Locale.ROOT).contains(needle);
    }

    private static Comparator<BranchStaffResponse> staffComparator() {
        return Comparator
                .comparingInt((BranchStaffResponse item) -> "ACTIVE".equals(item.assignmentStatus()) ? 0 : 1)
                .thenComparingInt(item -> roleRank(item.role()))
                .thenComparing(item -> item.assignedAt() != null ? item.assignedAt() : Instant.EPOCH,
                        Comparator.reverseOrder())
                .thenComparing(item -> item.fullName() == null ? "" : item.fullName().toLowerCase(Locale.ROOT))
                .thenComparing(item -> item.userId() == null ? "" : item.userId());
    }

    private static int roleRank(String role) {
        if ("MANAGER".equals(role)) return 0;
        if ("STAFF".equals(role)) return 1;
        if ("KDS".equals(role)) return 2;
        return 3;
    }

    private static PageResult<BranchStaffResponse> paginate(List<BranchStaffResponse> all, Integer page, Integer limit) {
        int safePage = PageResult.safePage(page);
        int safeLimit = PageResult.safeLimit(limit);
        long total = all.size();
        int fromIndex = Math.min((safePage - 1) * safeLimit, all.size());
        int toIndex = Math.min(fromIndex + safeLimit, all.size());
        return new PageResult<>(new ArrayList<>(all.subList(fromIndex, toIndex)), total, safePage, safeLimit);
    }

    private static List<String> managerIds(Branch branch) {
        return branch.getManagerIds() == null ? List.of() : branch.getManagerIds();
    }

    private static Instant fallbackAssignedAt(User user) {
        return user.getCreatedAt() != null ? user.getCreatedAt() : user.getUpdatedAt();
    }

    private static String canonicalId(String id, String field) {
        return new ObjectId(Ids.require(id, field)).toHexString();
    }

    private static ApiException branchNotFound() {
        return ApiException.notFound("BRANCH_NOT_FOUND", "The branch was not found.");
    }

    private static ApiException userNotFound() {
        return ApiException.notFound("USER_NOT_FOUND", "The operational account was not found in this scope.");
    }

    private static ApiException assignmentNotFound() {
        return ApiException.notFound("ASSIGNMENT_NOT_FOUND", "The user is not assigned to this branch.");
    }
}
