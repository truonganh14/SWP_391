package com.dineaura.branch;

import com.dineaura.activity.AuditLogWriter;
import com.dineaura.common.ApiException;
import com.dineaura.common.BankAccount;
import com.dineaura.common.Ids;
import com.dineaura.common.tenant.TenantContext;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantStatus;
import com.dineaura.table.TableStatus;
import com.dineaura.table.TableStatusService;
import com.dineaura.table.TableStatusTrigger;
import com.dineaura.user.Role;
import com.dineaura.user.User;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.aggregation.AggregationUpdate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.data.mongodb.core.query.UpdateDefinition;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

@Service
public class BranchService {
    private static final List<String> BRANCH_REFERENCES = List.of("rooms", "tables", "users", "orders",
            "payments", "guestsessions", "branchmenuitems", "branchmenuitemsoldouts", "tasknotifs");
    private final MongoTemplate mongo;
    private final TenantService tenants;
    private final BranchSubscription subscriptions;
    private final BranchMutationLock mutations;
    private final TableStatusService tableStatus;
    private final AuditLogWriter auditLogs;

    @Autowired
    public BranchService(MongoTemplate mongo, TenantService tenants, BranchSubscription subscriptions,
                         BranchMutationLock mutations, TableStatusService tableStatus, AuditLogWriter auditLogs) {
        this.mongo = mongo;
        this.tenants = tenants;
        this.subscriptions = subscriptions;
        this.mutations = mutations;
        this.tableStatus = tableStatus;
        this.auditLogs = auditLogs;
    }

    BranchService(MongoTemplate mongo, TenantService tenants, BranchSubscription subscriptions,
                  BranchMutationLock mutations) {
        this(mongo, tenants, subscriptions, mutations, null, new AuditLogWriter(null));
    }

    public List<BranchResponse<BranchResponse.Manager>> list() {
        TenantContext tenant = tenants.currentContext();
        subscriptions.requireEntitlement(restaurant(tenant));
        Criteria scope = visibleBranches(tenant);
        if (tenant.role() == Role.MANAGER) {
            scope.and("id").in(tenant.branchIds());
        }
        List<Branch> branches = mongo.find(query(scope), Branch.class);
        var ids = branches.stream().flatMap(branch -> managerIds(branch).stream()).collect(Collectors.toSet());
        var managers = ids.isEmpty() ? Map.<String, User>of() : mongo.find(query(
                where("restaurantId").is(tenant.restaurantId()).and("role").is(Role.MANAGER).and("id").in(ids)),
                User.class).stream().collect(Collectors.toMap(User::getId, Function.identity()));
        return branches.stream().map(branch -> BranchResponse.from(branch, managerIds(branch).stream()
                .map(managers::get).filter(Objects::nonNull).map(BranchResponse.Manager::from).toList())).toList();
    }

    public BranchResponse<String> detail(String id) {
        TenantContext tenant = tenants.currentContext();
        Branch branch = requireBranch(id);
        subscriptions.requireEntitlement(restaurant(tenant));
        return response(branch);
    }

    public List<Branch> branchesWithAutoAssignedNewMenuItems() {
        TenantContext tenant = tenants.currentContext();
        return mongo.find(query(where("restaurantId").is(tenant.restaurantId())
                .and("autoAssignNewMenuItems").is(true)
                .and("isActive").ne(false)
                .and("isDeleted").ne(true)), Branch.class);
    }

    public BranchResponse<String> create(BranchRequest request) {
        TenantContext tenant = tenants.currentContext();
        try (var lease = mutations.acquire(tenant.restaurantId())) {
            Restaurant restaurant = tenants.requireRestaurant(tenant.restaurantId());
            if (restaurant.getStatus() != RestaurantStatus.active) {
                throw ApiException.conflict("RESTAURANT_INACTIVE", "The restaurant is inactive.");
            }
            var plan = subscriptions.requireEntitlement(restaurant);
            subscriptions.requireAvailableSlot(plan, countLiveBranches(tenant.restaurantId()));
            String name = request.name().strip();
            requireUniqueName(tenant.restaurantId(), name, null);

            Branch branch = new Branch();
            branch.setRestaurantId(tenant.restaurantId());
            branch.setName(name);
            branch.setAddress(request.address().strip());
            branch.setPhone(request.phone());
            branch.setOpenningHours(request.openningHours().stream().map(BranchRequest.Hours::toModel).toList());
            branch.setCustomBankAccount(initialBank(request.customBankAccount(), restaurant));
            branch.setIsSeed(false);
            lease.checkpoint();
            mongo.insert(branch);
            auditLogs.record(tenant, branch, "branch", "BRANCH_CREATED", "Tạo chi nhánh " + branch.getName() + ".",
                    "branch", branch.getId(), branch.getName(), Map.of(), Map.of("Tên chi nhánh", branch.getName(), "Địa chỉ", branch.getAddress()));
            syncCount(tenant, lease);
            return response(branch);
        }
    }

    public BranchResponse<String> update(String id, BranchRequest request) {
        TenantContext tenant = tenants.currentContext();
        Branch branch = requireBranch(id);
        subscriptions.requireEntitlement(restaurant(tenant));
        if (tenant.role() == Role.MANAGER && request.customBankAccount() != null) {
            throw ApiException.forbidden("Only an owner can configure a branch bank account.");
        }

        String name = request.name() == null ? null : request.name().strip();
        Document fields = new Document("updatedAt", "$$NOW");
        literal(fields, "name", name);
        literal(fields, "address", request.address() == null ? null : request.address().strip());
        literal(fields, "phone", request.phone());
        literal(fields, "autoAssignNewMenuItems", request.autoAssignNewMenuItems());
        if (request.openningHours() != null && !request.openningHours().isEmpty()) {
            literal(fields, "openningHours", request.openningHours().stream().map(hour ->
                    new Document("dayOfWeek", hour.dayOfWeek()).append("openTime", hour.openTime())
                            .append("closeTime", hour.closeTime())).toList());
        }
        Document bank = bankFields(request.customBankAccount());
        if (!bank.isEmpty()) {
            fields.put("customBankAccount", new Document("$mergeObjects",
                    List.of("$customBankAccount", new Document("$literal", bank))));
        }
        var update = AggregationUpdate.from(List.of(context -> new Document("$set", fields)));
        var scope = branchQuery(tenant, branch.getId());
        if (name == null) {
            return response(changeAndAuditHours(scope, update, tenant, branch, request));
        }

        try (var lease = mutations.acquire(tenant.restaurantId())) {
            // Read again under the lock before deciding whether the name is unchanged.
            Branch current = requireBranch(branch.getId());
            if (!name.equals(current.getName())) {
                requireUniqueName(tenant.restaurantId(), name, current.getId());
            }
            lease.checkpoint();
            return response(changeAndAuditHours(scope, update, tenant, current, request));
        }
    }

    private Branch changeAndAuditHours(Query scope, UpdateDefinition update, TenantContext tenant,
                                       Branch beforeBranch, BranchRequest request) {
        List<Map<String, Object>> beforeHours = hoursSnapshot(beforeBranch.getOpenningHours());
        List<Map<String, Object>> afterHours = request.openningHours() == null || request.openningHours().isEmpty()
                ? beforeHours
                : hoursSnapshot(request.openningHours().stream().map(BranchRequest.Hours::toModel).toList());
        Branch updated = change(scope, update);
        Map<String, Object> beforeProfile = new LinkedHashMap<>();
        Map<String, Object> afterProfile = new LinkedHashMap<>();
        addChange(beforeProfile, afterProfile, "Tên chi nhánh", beforeBranch.getName(), updated.getName());
        addChange(beforeProfile, afterProfile, "Địa chỉ", beforeBranch.getAddress(), updated.getAddress());
        addChange(beforeProfile, afterProfile, "Số điện thoại", beforeBranch.getPhone(), updated.getPhone());
        addChange(beforeProfile, afterProfile, "Tự động thêm món mới từ thực đơn gốc",
                Boolean.TRUE.equals(beforeBranch.getAutoAssignNewMenuItems()),
                Boolean.TRUE.equals(updated.getAutoAssignNewMenuItems()));
        if (!beforeProfile.isEmpty()) {
            auditLogs.record(tenant, updated, "settings", "BRANCH_PROFILE_UPDATED", "Cập nhật thông tin chi nhánh.",
                    "branch", updated.getId(), updated.getName(), beforeProfile, afterProfile);
        }
        if (!Objects.equals(beforeBranch.getCustomBankAccount(), updated.getCustomBankAccount())) {
            auditLogs.record(tenant, updated, "settings", "BRANCH_BANK_ACCOUNT_UPDATED",
                    "Cập nhật tài khoản ngân hàng của chi nhánh.", "branch_bank_account", updated.getId(), updated.getName(),
                    BranchBankAccountService.bankSnapshot(beforeBranch.getCustomBankAccount()),
                    BranchBankAccountService.bankSnapshot(updated.getCustomBankAccount()));
        }
        if (!beforeHours.equals(afterHours)) {
            auditLogs.branchHoursUpdated(tenant, updated, beforeHours, afterHours,
                    hourChanges(beforeHours, afterHours));
        }
        return updated;
    }

    private static void addChange(Map<String, Object> before, Map<String, Object> after,
                                  String field, Object oldValue, Object newValue) {
        if (!Objects.equals(oldValue, newValue)) {
            before.put(field, oldValue);
            after.put(field, newValue);
        }
    }

    private static List<Map<String, Object>> hourChanges(List<Map<String, Object>> before,
                                                          List<Map<String, Object>> after) {
        Map<String, String> beforeByDay = hoursByDay(before);
        Map<String, String> afterByDay = hoursByDay(after);
        Map<String, String> dayLabels = Map.of(
                "Monday", "Thứ hai", "Tuesday", "Thứ ba", "Wednesday", "Thứ tư",
                "Thursday", "Thứ năm", "Friday", "Thứ sáu", "Saturday", "Thứ bảy", "Sunday", "Chủ nhật");
        return java.util.Arrays.stream(DayOfWeek.values())
                .filter(day -> !Objects.equals(beforeByDay.get(day.name()), afterByDay.get(day.name())))
                .map(day -> Map.<String, Object>of(
                        "field", "Giờ phục vụ · " + dayLabels.get(day.name()),
                        "before", beforeByDay.getOrDefault(day.name(), "Không phục vụ"),
                        "after", afterByDay.getOrDefault(day.name(), "Không phục vụ")))
                .toList();
    }

    private static Map<String, String> hoursByDay(List<Map<String, Object>> hours) {
        Map<String, String> byDay = new LinkedHashMap<>();
        for (Map<String, Object> hour : hours) {
            Object day = hour.get("dayOfWeek");
            if (day != null) {
                byDay.put(String.valueOf(day), String.valueOf(hour.get("openTime")) + "–" + hour.get("closeTime"));
            }
        }
        return byDay;
    }

    private static List<Map<String, Object>> hoursSnapshot(List<OpeningHour> hours) {
        if (hours == null) return List.of();
        return hours.stream().map(hour -> {
            Map<String, Object> value = new LinkedHashMap<>();
            value.put("dayOfWeek", hour.getDayOfWeek() == null ? null : hour.getDayOfWeek().name());
            value.put("openTime", hour.getOpenTime());
            value.put("closeTime", hour.getCloseTime());
            return value;
        }).toList();
    }

    private void requireUniqueName(String restaurantId, String name, String excludedBranchId) {
        // Preserve the create policy: soft-deleted branches also reserve their names.
        Criteria sameName = where("restaurantId").is(restaurantId).and("name").is(name);
        if (excludedBranchId != null) {
            sameName.and("id").ne(excludedBranchId);
        }
        if (mongo.exists(query(sameName), Branch.class)) {
            throw ApiException.conflict("DUPLICATE_BRANCH", "A branch already has this name.");
        }
    }

    public void addManager(BranchRequest.Assignment request) {
        TenantContext tenant = tenants.currentContext();
        Branch branch = requireBranch(request.branchId());
        String managerId = new ObjectId(Ids.require(request.managerId(), "managerId")).toHexString();
        subscriptions.requireEntitlement(tenants.requireRestaurant(tenant.restaurantId()));
        tenants.validateManagerAssignment(branch.getId(), managerId);
        if (!addManagerIfAbsent(mongo, tenant, branch.getId(), managerId)) {
            requireBranch(branch.getId());
            throw ApiException.conflict("MANAGER_ALREADY_ASSIGNED", "The manager is already assigned to this branch.");
        }
        User manager = mongo.findOne(query(where("id").is(managerId).and("restaurantId").is(tenant.restaurantId())), User.class);
        auditLogs.record(tenant, branch, "account", "MANAGER_ASSIGNED",
                "Gán Manager " + (manager == null ? managerId : manager.getName()) + " cho chi nhánh.",
                "account", managerId, manager == null ? managerId : manager.getName(), Map.of(),
                Map.of("Vai trò", "MANAGER", "Phân công", "ACTIVE"));
    }

    static boolean addManagerIfAbsent(MongoTemplate mongo, TenantContext owner, String branchId, String managerId) {
        var filter = branchQuery(owner, branchId).addCriteria(where("managerIds").ne(managerId));
        return mongo.updateFirst(filter, new Update().addToSet("managerIds", managerId)
                .currentDate("updatedAt"), Branch.class).getMatchedCount() != 0;
    }

    public void delete(String id) {
        Ids.require(id, "id");
        TenantContext tenant = tenants.currentContext();
        try (var lease = mutations.acquire(tenant.restaurantId())) {
            Branch branch = requireBranch(id);
            subscriptions.requireEntitlement(tenants.requireRestaurant(tenant.restaurantId()));
            Query reference = query(where("restaurantId").is(new ObjectId(tenant.restaurantId()))
                    .and("branchId").is(new ObjectId(branch.getId())));
            if (BRANCH_REFERENCES.stream().anyMatch(collection -> mongo.exists(reference, collection))) {
                throw ApiException.conflict("BRANCH_HAS_DEPENDENCIES", "The branch still has related records.");
            }
            lease.checkpoint();
            change(branchQuery(tenant, branch.getId()), Update.update("isDeleted", true).currentDate("updatedAt"));
            auditLogs.record(tenant, branch, "branch", "BRANCH_DELETED", "Ngừng hoạt động chi nhánh " + branch.getName() + ".",
                    "branch", branch.getId(), branch.getName(), Map.of("Đã xóa", false), Map.of("Đã xóa", true));
            syncCount(tenant, lease);
        }
    }

    public void setStatus(String id, boolean active) {
        Ids.require(id, "id");
        TenantContext tenant = tenants.currentContext();
        try (var lease = mutations.acquire(tenant.restaurantId())) {
            Branch branch = requireBranch(id);
            var plan = subscriptions.requireEntitlement(tenants.requireRestaurant(tenant.restaurantId()));
            if (Objects.equals(branch.getIsActive(), active)) {
                return;
            }
            if (active) {
                long activeBranches = mongo.count(query(where("restaurantId").is(tenant.restaurantId())
                        .and("isActive").is(true)), Branch.class);
                subscriptions.requireAvailableSlot(plan, activeBranches);
            }
            Map<String, TableStatus> previous = tableStatus == null
                    ? Map.of()
                    : tableStatus.captureBranchTableStatuses(tenant.restaurantId(), branch.getId());
            lease.checkpoint();
            Branch updated = change(branchQuery(tenant, branch.getId()), Update.update("isActive", active).currentDate("updatedAt"));
            auditLogs.record(tenant, updated, "settings", active ? "BRANCH_ACTIVATED" : "BRANCH_DEACTIVATED",
                    (active ? "Kích hoạt" : "Ngừng hoạt động") + " chi nhánh " + branch.getName() + ".",
                    "branch", branch.getId(), branch.getName(), Map.of("Trạng thái", Boolean.TRUE.equals(branch.getIsActive()) ? "Đang hoạt động" : "Ngừng hoạt động"),
                    Map.of("Trạng thái", active ? "Đang hoạt động" : "Ngừng hoạt động"));
            syncCount(tenant, lease);
            if (tableStatus != null) {
                tableStatus.publishBranchTablesStatusChanged(tenant.restaurantId(), branch.getId(),
                        previous, TableStatusTrigger.BRANCH_STATUS_CHANGED);
            }
        }
    }

    private Restaurant restaurant(TenantContext tenant) {
        if (tenant.role() == Role.OWNER) {
            return tenants.requireRestaurant(tenant.restaurantId());
        }
        // ID 4 has already verified the Manager's restaurant and branch assignments.
        var filter = query(where("id").is(tenant.restaurantId()));
        filter.fields().include("subscriptionId", "subscriptionExpireTime");
        Restaurant restaurant = mongo.findOne(filter, Restaurant.class);
        if (restaurant == null) {
            throw ApiException.notFound("RESTAURANT_NOT_FOUND", "The restaurant was not found.");
        }
        return restaurant;
    }

    private Branch requireBranch(String id) {
        String validId = Ids.require(id, "id");
        try {
            return tenants.requireBranch(validId);
        } catch (ApiException failure) {
            if (failure.getStatus() == HttpStatus.FORBIDDEN) {
                throw notFound();
            }
            throw failure;
        }
    }

    private static Criteria visibleBranches(TenantContext tenant) {
        Criteria scope = where("restaurantId").is(tenant.restaurantId()).and("isDeleted").ne(true);
        if (tenant.role() == Role.MANAGER) {
            scope.and("managerIds").is(tenant.userId());
        }
        return scope;
    }

    private static Query branchQuery(TenantContext tenant, String id) {
        return query(visibleBranches(tenant).and("id").is(id));
    }

    private Branch change(Query scope, UpdateDefinition update) {
        Branch updated = mongo.findAndModify(scope, update, FindAndModifyOptions.options().returnNew(true), Branch.class);
        if (updated == null) {
            throw notFound();
        }
        return updated;
    }

    private long countLiveBranches(String restaurantId) {
        // Match the legacy quota, which excludes only branches both deleted and inactive.
        return mongo.count(query(where("restaurantId").is(restaurantId)
                .orOperator(where("isDeleted").ne(true), where("isActive").ne(false))), Branch.class);
    }

    private void syncCount(TenantContext tenant, BranchMutationLock.Lease lease) {
        long count = countLiveBranches(tenant.restaurantId());
        var restaurant = query(where("id").is(tenant.restaurantId()).and("ownerId").is(tenant.userId()));
        lease.checkpoint();
        mongo.updateFirst(restaurant, Update.update("numberOfBranches", Math.toIntExact(count))
                .currentDate("updatedAt"), Restaurant.class);
    }

    private static List<String> managerIds(Branch branch) {
        return branch.getManagerIds() == null ? List.of() : branch.getManagerIds();
    }

    private static BranchResponse<String> response(Branch branch) {
        return BranchResponse.from(branch, managerIds(branch));
    }

    private static BankAccount initialBank(BranchRequest.Bank request, Restaurant restaurant) {
        Document bank = bankFields(request);
        if (bank.isEmpty()) {
            return restaurant.getDefaultBankAccount();
        }
        BankAccount account = new BankAccount();
        account.setBankName(bank.getString("bankName"));
        account.setAccountName(bank.getString("accountName"));
        account.setAccountNumber(bank.getString("accountNumber"));
        return account;
    }

    private static Document bankFields(BranchRequest.Bank bank) {
        Document fields = new Document();
        if (bank != null) {
            if (bank.bankName() != null) fields.put("bankName", bank.bankName());
            if (bank.accountName() != null) fields.put("accountName", bank.accountName());
            if (bank.accountNumber() != null) fields.put("accountNumber", bank.accountNumber());
        }
        return fields;
    }

    private static void literal(Document fields, String name, Object value) {
        if (value != null) {
            fields.put(name, new Document("$literal", value));
        }
    }

    private static ApiException notFound() {
        return ApiException.notFound("BRANCH_NOT_FOUND", "The branch was not found.");
    }
}
