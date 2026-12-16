package com.dineaura.tasknotif;

import com.dineaura.realtime.RealtimeNotifier;
import com.dineaura.realtime.SocketEvents;
import com.dineaura.realtime.SocketRooms;
import com.dineaura.user.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Map;

/** Tao viec can nhan vien xu ly va day realtime "task-notif:created" (giong addTaskNotif cu). */
@Service
@RequiredArgsConstructor
public class TaskNotifService {
    private final TaskNotifRepository repository;
    private final RealtimeNotifier notifier;

    public TaskNotif add(String title, String description, String restaurantId, String branchId, boolean seed) {
        return create(title, description, restaurantId, branchId, seed, true);
    }

    public TaskNotif lowStock(String name, String restaurantId, String branchId) {
        return create("Tồn kho thấp", name, restaurantId, branchId, false, false);
    }

    private TaskNotif create(String title, String description, String restaurantId, String branchId,
                             boolean seed, boolean includeStaff) {
        TaskNotif n = new TaskNotif();
        n.setTitle(title);
        n.setDescription(description);
        n.setRestaurantId(restaurantId);
        n.setBranchId(branchId);
        n.setIsSeed(seed ? true : null);
        n = repository.save(n);
        notifier.emit(SocketEvents.TASK_NOTIF_CREATED, Map.of("taskNotif", n),
                SocketRooms.branchRole(Role.MANAGER, branchId),
                includeStaff ? SocketRooms.branchRole(Role.STAFF, branchId) : null,
                SocketRooms.branchRole(Role.OWNER, branchId),
                restaurantId == null ? null : SocketRooms.restaurantRole(Role.OWNER, restaurantId));
        return n;
    }
}
