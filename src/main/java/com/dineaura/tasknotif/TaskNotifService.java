package com.dineaura.tasknotif;

import com.dineaura.realtime.RealtimeNotifier;
import com.dineaura.realtime.SocketEvents;
import com.dineaura.realtime.SocketRooms;
import com.dineaura.security.AuthUser;
import com.dineaura.user.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.stream.Stream;

import static org.springframework.data.mongodb.core.query.Criteria.where;
import static org.springframework.data.mongodb.core.query.Query.query;

/** Tao viec can nhan vien xu ly va day realtime "task-notif:created" (giong addTaskNotif cu). */
@Service
@RequiredArgsConstructor
public class TaskNotifService {
    private final TaskNotifRepository repository;
    private final RealtimeNotifier notifier;
    private final MongoTemplate db;

    public TaskNotif add(TaskNotifType type, String description, String refId, String link,
                         String restaurantId, String branchId, boolean seed) {
        TaskNotif n = new TaskNotif();
        n.setType(type);
        n.setTitle(type.getTitle());
        n.setDescription(description);
        n.setRefId(refId);
        n.setLink(link);
        n.setRestaurantId(restaurantId);
        n.setBranchId(branchId);
        n.setIsSeed(seed ? true : null);
        n = repository.save(n);
        notifier.emit(SocketEvents.TASK_NOTIF_CREATED, Map.of("taskNotif", n),
                rooms(restaurantId, branchId, type != TaskNotifType.LOW_STOCK));
        return n;
    }

    public TaskNotif lowStock(String name, String restaurantId, String branchId) {
        return add(TaskNotifType.LOW_STOCK, name, null, "/inventory?branch=" + branchId, restaurantId, branchId, false);
    }

    /** BR4-29: viec da lam xong thi thong bao tuong ung khong con cho nhan. */
    public void resolve(TaskNotifType type, String refId, AuthUser by) {
        var pending = query(where("refId").is(refId).and("type").is(type).and("isTaken").ne(true));
        TaskNotif notification = db.findAndModify(pending, takenBy(by), TaskNotif.class);
        if (notification != null) publishTaken(notification);
    }

    void publishTaken(TaskNotif n) {
        notifier.emit(SocketEvents.TASK_NOTIF_TAKEN, Map.of("branchId", n.getBranchId()),
                rooms(n.getRestaurantId(), n.getBranchId(), n.getType() != TaskNotifType.LOW_STOCK));
    }

    static Update takenBy(AuthUser user) {
        return new Update().set("isTaken", true).set("takenById", user.id()).set("takenByName", user.name())
                .currentDate("updatedAt");
    }

    private static List<String> rooms(String restaurantId, String branchId, boolean includeStaff) {
        return Stream.of(SocketRooms.branchRole(Role.MANAGER, branchId),
                includeStaff ? SocketRooms.branchRole(Role.STAFF, branchId) : null,
                SocketRooms.branchRole(Role.OWNER, branchId),
                restaurantId == null ? null : SocketRooms.restaurantRole(Role.OWNER, restaurantId))
                .filter(Objects::nonNull).toList();
    }
}
