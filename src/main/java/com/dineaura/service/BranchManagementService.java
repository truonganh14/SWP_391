package com.dineaura.service;

import com.dineaura.dto.request.BranchPayload;
import com.dineaura.dto.request.BranchRequest;
import com.dineaura.dto.response.BranchView;
import com.dineaura.exception.ApiException;
import com.dineaura.model.Branch;
import com.dineaura.model.Table;
import com.dineaura.model.User;
import com.dineaura.model.enums.Role;
import com.dineaura.repository.BranchRepository;
import com.dineaura.repository.UserRepository;
import com.dineaura.security.AuthUser;
import com.dineaura.util.Ids;
import com.dineaura.util.MongoPaging;
import lombok.RequiredArgsConstructor;
import org.bson.types.ObjectId;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Quan ly chi nhanh theo hop dong cua frontend ({@code /api/branches}): Owner quan ly moi chi nhanh cua nha hang,
 * Manager chi xem / sua chi nhanh minh phu trach. Quy tac tao chi nhanh (nha hang bi khoa, gioi han goi) dung
 * chung voi {@link BranchService#create}. Chi nhanh cua nha hang khac duoc coi nhu khong ton tai.
 */
@Service
@RequiredArgsConstructor
public class BranchManagementService {
    private static final Pattern TIME = Pattern.compile("^(\\d{1,2}):(\\d{2})$");

    private final BranchService branchService;
    private final BranchRepository branchRepository;
    private final UserRepository userRepository;
    private final SubscriptionService subscriptionService;
    private final MongoTemplate mongoTemplate;
    private final BankAccountUpdater bankUpdater;

    // ---- doc ----

    public List<BranchView> list(AuthUser me) {
        String restaurantId = requireRestaurant(me);
        Query query = new Query(Criteria.where("restaurantId").is(MongoPaging.oid(restaurantId))
                .and("isDeleted").ne(true)).with(Sort.by(Sort.Direction.ASC, "createdAt"));
        List<Branch> branches = mongoTemplate.find(query, Branch.class);
        if (me.is(Role.MANAGER)) {
            branches = branches.stream().filter(b -> manages(me, b)).toList();
        }
        return toViews(branches);
    }

    public BranchView get(AuthUser me, String id) {
        return toViews(List.of(loadAccessible(me, id))).get(0);
    }

    // ---- tao / sua ----

    public BranchView create(AuthUser me, BranchPayload p) {
        requireOwner(me);
        if (p.name() == null || p.address() == null) {
            throw ApiException.badRequest("INVALID_FIELDS", "Ten chi nhanh va dia chi la bat buoc.");
        }
        List<Branch.OpeningHour> hours = validHours(p.openingHours());
        requireUniqueName(me.restaurantId(), p.name(), null);

        Branch created = branchService.create(me, new BranchRequest(p.name(), p.address(), p.phone(), toRequest(hours)));
        if (p.bank() != null && !p.bank().isEmpty()) {
            applyBank(created, p.bank());
            created = branchRepository.save(created);
        }
        return toViews(List.of(created)).get(0);
    }

    /** Sua mot phan: chi cac truong co trong {@code p} duoc doi. {@code pathId} uu tien hon id trong body. */
    public BranchView update(AuthUser me, String pathId, BranchPayload p) {
        String id = Ids.blank(pathId) ? p.id() : pathId;
        if (Ids.blank(id)) {
            throw ApiException.badRequest("INVALID_ID", "Thieu id chi nhanh can cap nhat.");
        }
        Branch branch = loadAccessible(me, id);

        if (p.name() != null && !p.name().equalsIgnoreCase(branch.getName())) {
            requireUniqueName(branch.getRestaurantId(), p.name(), branch.getId());
        }
        if (p.name() != null) branch.setName(p.name());
        if (p.address() != null) branch.setAddress(p.address());
        if (p.phone() != null) branch.setPhone(p.phone());
        if (p.openingHours() != null && !p.openingHours().isEmpty()) {
            branch.setOpeningHours(validHours(p.openingHours()));
        }
        // Chi Owner doi duoc tai khoan ngan hang; Manager gui kem thi bo qua (giong backend cu).
        if (me.is(Role.OWNER) && p.bank() != null && !p.bank().isEmpty()) {
            applyBank(branch, p.bank());
        }
        return toViews(List.of(branchRepository.save(branch))).get(0);
    }

    public BranchView setActive(AuthUser me, String id, boolean active) {
        requireOwner(me);
        Branch branch = loadAccessible(me, id);
        if (active && !Boolean.TRUE.equals(branch.getIsActive())) {
            String restaurantId = branch.getRestaurantId();
            subscriptionService.findCurrent(restaurantId).ifPresent(sub -> {
                Integer max = sub.getPlan().getMaxBranches();
                long activeCount = mongoTemplate.count(new Query(Criteria.where("restaurantId")
                        .is(MongoPaging.oid(restaurantId)).and("isDeleted").ne(true).and("isActive").is(true)),
                        Branch.class);
                if (max != null && activeCount >= max) {
                    throw ApiException.conflict("PLAN_LIMIT_EXCEEDED", "Goi " + sub.getPlan().getName()
                            + " chi cho phep toi da " + max + " chi nhanh hoat dong. Hay nang cap goi.");
                }
            });
        }
        branch.setIsActive(active);
        return toViews(List.of(branchRepository.save(branch))).get(0);
    }

    /** Gan manager cho chi nhanh. Goi lai voi manager da duoc gan thi van thanh cong (khong bao loi trung). */
    public BranchView assignManager(AuthUser me, String branchId, String managerId) {
        requireOwner(me);
        Branch branch = loadAccessible(me, branchId);
        User manager = userRepository.findById(Ids.require(managerId, "managerId")).orElse(null);
        if (manager == null || manager.getRole() != Role.MANAGER
                || !branch.getRestaurantId().equals(manager.getRestaurantId())) {
            throw ApiException.notFound("USER_NOT_FOUND", "Khong tim thay tai khoan manager trong nha hang.");
        }
        String previous = manager.getBranchId();
        if (previous != null && !previous.equals(branch.getId())) {
            mongoTemplate.updateFirst(new Query(Criteria.where("_id").is(new ObjectId(previous))),
                    new Update().pull("managerIds", new ObjectId(manager.getId())), Branch.class);
        }
        mongoTemplate.updateFirst(new Query(Criteria.where("_id").is(new ObjectId(branch.getId()))),
                new Update().addToSet("managerIds", new ObjectId(manager.getId())), Branch.class);
        manager.setBranchId(branch.getId());
        userRepository.save(manager);
        return get(me, branchId);
    }

    /** Xoa mem: chi nhanh bien mat khoi danh sach nhung du lieu (don hang, ...) van con. */
    public void delete(AuthUser me, String id) {
        requireOwner(me);
        Branch branch = loadAccessible(me, id);
        branch.setIsDeleted(true);
        branch.setIsActive(false);
        branchRepository.save(branch);
    }

    public BranchView deleteBankAccount(AuthUser me, String id) {
        requireOwner(me);
        Branch branch = loadAccessible(me, id);
        branch.setCustomBankAccount(null);
        return toViews(List.of(branchRepository.save(branch))).get(0);
    }

    // ---- noi bo ----

    private void applyBank(Branch branch, BranchPayload.BankPayload bp) {
        branch.setCustomBankAccount(bankUpdater.apply(branch.getCustomBankAccount(), bp));
    }

    /** Kiem tra dinh dang gio mo cua, chuan hoa HH:mm. Danh sach rong / null tra ve danh sach rong. */
    private List<Branch.OpeningHour> validHours(List<Branch.OpeningHour> hours) {
        List<Branch.OpeningHour> result = new ArrayList<>();
        if (hours == null) return result;
        for (Branch.OpeningHour h : hours) {
            Integer open = minutes(h.getOpenTime());
            Integer close = minutes(h.getCloseTime());
            if (h.getDayOfWeek() == null || open == null || close == null || open >= close) {
                throw ApiException.badRequest("INVALID_FIELDS",
                        "Gio mo cua khong hop le (can ngay, gio mo va gio dong HH:mm, gio dong sau gio mo).");
            }
            Branch.OpeningHour copy = new Branch.OpeningHour();
            copy.setDayOfWeek(h.getDayOfWeek());
            copy.setOpenTime(String.format("%02d:%02d", open / 60, open % 60));
            copy.setCloseTime(String.format("%02d:%02d", close / 60, close % 60));
            result.add(copy);
        }
        return result;
    }

    private static Integer minutes(String time) {
        if (time == null) return null;
        var m = TIME.matcher(time.trim());
        if (!m.matches()) return null;
        int h = Integer.parseInt(m.group(1));
        int min = Integer.parseInt(m.group(2));
        return h > 23 || min > 59 ? null : h * 60 + min;
    }

    private static List<BranchRequest.OpeningHourRequest> toRequest(List<Branch.OpeningHour> hours) {
        if (hours == null || hours.isEmpty()) return null;
        return hours.stream()
                .map(h -> new BranchRequest.OpeningHourRequest(h.getDayOfWeek(), h.getOpenTime(), h.getCloseTime()))
                .toList();
    }

    private void requireUniqueName(String restaurantId, String name, String exceptId) {
        Criteria c = Criteria.where("restaurantId").is(MongoPaging.oid(restaurantId)).and("isDeleted").ne(true)
                .and("name").regex(Pattern.compile("^" + Pattern.quote(name.trim()) + "$", Pattern.CASE_INSENSITIVE));
        for (Branch other : mongoTemplate.find(new Query(c), Branch.class)) {
            if (!other.getId().equals(exceptId)) {
                throw ApiException.conflict("DUPLICATE_BRANCH", "Nha hang da co chi nhanh ten \"" + name + "\".");
            }
        }
    }

    private Branch loadAccessible(AuthUser me, String id) {
        String restaurantId = requireRestaurant(me);
        Branch branch = branchRepository.findById(Ids.require(id, "branchId")).orElse(null);
        boolean visible = branch != null && !Boolean.TRUE.equals(branch.getIsDeleted())
                && restaurantId.equals(branch.getRestaurantId())
                && (me.is(Role.OWNER) || (me.is(Role.MANAGER) && manages(me, branch)));
        if (!visible) {
            throw ApiException.notFound("BRANCH_NOT_FOUND", "Khong tim thay chi nhanh.");
        }
        return branch;
    }

    private static boolean manages(AuthUser me, Branch branch) {
        return Objects.equals(me.branchId(), branch.getId())
                || (branch.getManagerIds() != null && branch.getManagerIds().contains(me.id()));
    }

    private static String requireRestaurant(AuthUser me) {
        if (Ids.blank(me.restaurantId())) {
            throw ApiException.badRequest("RESTAURANT_NOT_FOUND", "Ban chua co nha hang. Hay tao nha hang truoc.");
        }
        return me.restaurantId();
    }

    private static void requireOwner(AuthUser me) {
        if (!me.is(Role.OWNER)) {
            throw ApiException.forbidden("Chi chu nha hang (Owner) moi thuc hien duoc thao tac nay.");
        }
    }

    /** Dung view cho nhieu chi nhanh bang vai truy van gop (tranh N+1). */
    private List<BranchView> toViews(List<Branch> branches) {
        if (branches.isEmpty()) return List.of();

        Set<String> managerIds = new LinkedHashSet<>();
        branches.forEach(b -> {
            if (b.getManagerIds() != null) managerIds.addAll(b.getManagerIds());
        });
        Map<String, User> managers = new HashMap<>();
        userRepository.findAllById(managerIds).forEach(u -> managers.put(u.getId(), u));

        List<ObjectId> branchOids = MongoPaging.oids(branches.stream().map(Branch::getId).toList());
        Map<String, int[]> counts = new HashMap<>();   // branchId -> {staff, kds, tables, busyTables}

        Query staffQuery = new Query(Criteria.where("branchId").in(branchOids)
                .and("role").in(Role.STAFF.name(), Role.KDS.name()));
        staffQuery.fields().include("branchId", "role");
        for (User u : mongoTemplate.find(staffQuery, User.class)) {
            int[] c = counts.computeIfAbsent(u.getBranchId(), k -> new int[4]);
            c[u.getRole() == Role.KDS ? 1 : 0]++;
        }

        Query tableQuery = new Query(Criteria.where("branchId").in(branchOids).and("isActive").ne(false));
        tableQuery.fields().include("branchId", "isAvailable");
        for (Table t : mongoTemplate.find(tableQuery, Table.class)) {
            int[] c = counts.computeIfAbsent(t.getBranchId(), k -> new int[4]);
            c[2]++;
            if (Boolean.FALSE.equals(t.getIsAvailable())) c[3]++;
        }

        List<BranchView> views = new ArrayList<>();
        for (Branch b : branches) {
            List<BranchView.ManagerRef> refs = new ArrayList<>();
            if (b.getManagerIds() != null) {
                for (String mid : b.getManagerIds()) {
                    User m = managers.get(mid);
                    if (m != null) refs.add(BranchView.ManagerRef.from(m));
                }
            }
            int[] c = counts.getOrDefault(b.getId(), new int[4]);
            views.add(BranchView.of(b, refs, new BranchView.Stats(c[0], c[1], c[2], c[3])));
        }
        return views;
    }
}
