package com.dineaura.tasknotif;

import com.dineaura.branch.Branch;
import com.dineaura.common.ApiException;
import com.dineaura.common.tenant.TenantService;
import com.dineaura.security.AuthUser;
import com.dineaura.user.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Service;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

/** Doc va nhan thong bao trong pham vi chi nhanh cua nguoi dang nhap. */
@Service
@RequiredArgsConstructor
public class TaskNotifInbox {
    static final Duration WINDOW = Duration.ofHours(24);
    private static final int LIMIT = 100;

    private final MongoTemplate db;
    private final TenantService tenants;
    private final TaskNotifService notifications;

    public List<TaskNotifView> recent() {
        List<TaskNotif> list = db.find(query(visible().and("createdAt").gte(Instant.now().minus(WINDOW)))
                .with(Sort.by(Sort.Direction.DESC, "createdAt", "id")).limit(LIMIT), TaskNotif.class);
        return views(list);
    }

    /** Nguoi dau tien thang; cung nguoi bam lai thi tra ket qua cu. */
    public TaskNotifView take(AuthUser me, String id) {
        TaskNotif taken = db.findAndModify(query(visible().and("id").is(id).and("isTaken").ne(true)),
                TaskNotifService.takenBy(me), FindAndModifyOptions.options().returnNew(true), TaskNotif.class);
        if (taken != null) {
            notifications.publishTaken(taken);
            return views(List.of(taken)).get(0);
        }
        TaskNotif existing = db.findOne(query(visible().and("id").is(id)), TaskNotif.class);
        if (existing == null) {
            throw ApiException.notFound("NOT_FOUND", "Không tìm thấy thông báo.");
        }
        if (!me.id().equals(existing.getTakenById())) {
            throw ApiException.conflict("TASK_ALREADY_TAKEN", "Người khác đã nhận thông báo này.");
        }
        return views(List.of(existing)).get(0);
    }

    private Criteria visible() {
        // Ban ghi cu khong co "type" (noi dung tieng Anh) khong hien.
        var types = tenants.getCurrentRole() == Role.STAFF
                ? EnumSet.complementOf(EnumSet.of(TaskNotifType.LOW_STOCK)) : EnumSet.allOf(TaskNotifType.class);
        return where("branchId").in(tenants.getAccessibleBranchIds()).and("type").in(types);
    }

    private List<TaskNotifView> views(List<TaskNotif> list) {
        if (list.isEmpty()) return List.of();
        Map<String, String> branches = db.find(query(where("id").in(list.stream().map(TaskNotif::getBranchId)
                        .distinct().toList())), Branch.class).stream()
                .filter(branch -> branch.getName() != null)
                .collect(Collectors.toMap(Branch::getId, Branch::getName));
        return list.stream().map(n -> new TaskNotifView(n.getId(), n.getType(), n.getTitle(), n.getDescription(),
                n.getLink(), n.getRefId(), n.getBranchId(), branches.get(n.getBranchId()), Boolean.TRUE.equals(n.getIsTaken()),
                n.getTakenByName(), n.getCreatedAt())).toList();
    }
}
