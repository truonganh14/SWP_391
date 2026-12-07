package com.dineaura.service;

import com.dineaura.model.TaskNotif;
import com.dineaura.model.enums.Role;
import com.dineaura.realtime.RealtimeNotifier;
import com.dineaura.realtime.SocketEvents;
import com.dineaura.realtime.SocketRooms;
import com.dineaura.repository.TaskNotifRepository;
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
        TaskNotif n = new TaskNotif();
        n.setTitle(title);
        n.setDescription(description);
        n.setRestaurantId(restaurantId);
        n.setBranchId(branchId);
        n.setIsSeed(seed ? true : null);
        n = repository.save(n);
        notifier.emit(SocketEvents.TASK_NOTIF_CREATED, Map.of("taskNotif", n),
                SocketRooms.branchRole(Role.MANAGER, branchId),
                SocketRooms.branchRole(Role.STAFF, branchId),
                SocketRooms.branchRole(Role.OWNER, branchId),
                restaurantId == null ? null : SocketRooms.restaurantRole(Role.OWNER, restaurantId));
        return n;
    }
}
