package com.dineaura.customer;

import com.dineaura.branch.Branch;
import com.dineaura.common.ApiException;
import com.dineaura.restaurant.Restaurant;
import com.dineaura.restaurant.RestaurantRepository;
import com.dineaura.room.Room;
import com.dineaura.room.RoomRepository;
import com.dineaura.table.Table;
import com.dineaura.table.TableRepository;
import com.dineaura.realtime.RealtimeNotifier;
import com.dineaura.realtime.SocketEvents;
import com.dineaura.realtime.SocketRooms;
import com.dineaura.tasknotif.TaskNotifService;
import com.dineaura.tasknotif.TaskNotifType;
import com.dineaura.user.Role;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Cac nghiep vu khach (khong gom dat mon / thanh toan): vao ban, xem nha hang va ban cua minh, goi nhan vien. */
@Service
@RequiredArgsConstructor
public class CustomerService {
    private final BranchOpenCheck guard;
    private final GuestSessionService sessionService;
    private final GuestRepository guestRepository;
    private final GuestSessionRepository sessionRepository;
    private final GuestTokenService guestTokenService;
    private final RestaurantRepository restaurantRepository;
    private final TableRepository tableRepository;
    private final RoomRepository roomRepository;
    private final TaskNotifService taskNotifService;
    private final RealtimeNotifier notifier;
    private final CallStaffThrottle callStaffThrottle;

    /** Khach quet QR tai ban, nhap ten -> tao Guest trong phien dang mo cua ban, tra token guest. */
    public Map<String, Object> createGuest(String restaurantId, String branchId, String tableId, String name) {
        Branch branch = guard.activeBranchOf(restaurantId, branchId);
        Table table = activeTableOf(branchId, tableId);
        GuestSession session = sessionService.openOrGet(restaurantId, branchId, table);
        Guest guest = new Guest();
        guest.setName(name.trim());
        guest.setSessionId(session.getId());
        guest = guestRepository.save(guest);

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("guest", guest);
        data.put("session", session);
        data.put("guestToken", guestTokenService.generate(guest, Boolean.TRUE.equals(branch.getIsSeed())));
        return data;
    }

    /** Nha hang + chi nhanh; neu co tableId thi kem ten ban va phong cua khach (thay cho API danh sach ban cu). */
    public Map<String, Object> restaurantAndBranch(String restaurantId, String branchId, String tableId) {
        Restaurant restaurant = restaurantRepository.findById(restaurantId)
                .orElseThrow(() -> ApiException.notFound("RESTAURANT_NOT_FOUND", "Restaurant not found"));
        if (!restaurant.active()) {
            throw ApiException.badRequest("RESTAURANT_NOT_ACTIVE", "Restaurant is not active!");
        }
        Branch branch = guard.activeBranchOf(restaurantId, branchId);

        Map<String, Object> r = new LinkedHashMap<>();
        r.put("_id", restaurant.getId());
        r.put("name", restaurant.getName());
        r.put("slug", restaurant.getSlug());
        r.put("logoLink", restaurant.getLogoLink());
        r.put("defaultBankAccount", PublicBankAccount.of(restaurant.getDefaultBankAccount()));
        r.put("status", restaurant.getStatus());

        Map<String, Object> b = new LinkedHashMap<>();
        b.put("_id", branch.getId());
        b.put("name", branch.getName());
        b.put("address", branch.getAddress());
        b.put("phone", branch.getPhone());
        b.put("customBankAccount", PublicBankAccount.of(branch.getCustomBankAccount()));
        b.put("openingHours", branch.getOpeningHours());
        b.put("isActive", branch.getIsActive());

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("restaurant", r);
        data.put("currentBranch", b);
        if (tableId != null) {
            data.put("table", tableView(restaurantId, branchId, activeTableOf(branchId, tableId)));
        }
        return data;
    }

    /** Chi tra ban cua khach (khong lo danh sach moi ban cua chi nhanh). */
    private Map<String, Object> tableView(String restaurantId, String branchId, Table t) {
        Room room = t.getRoomId() == null ? null : roomRepository
                .findByIdsInBranch(restaurantId, branchId, List.of(t.getRoomId()))
                .stream().findFirst().orElse(null);
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("tableId", t.getId());
        m.put("tableName", t.getName());
        m.put("roomId", room == null ? null : room.getId());
        m.put("roomName", room == null ? null : room.getName());
        m.put("capacity", t.getCapacity());
        m.put("isAvailable", t.getIsAvailable());
        return m;
    }


    /**
     * UC-C04: khach goi nhan vien kem loai yeu cau; moi phien chi goi 1 lan / 60s (429).
     * Tao TaskNotif va day "staff:call" realtime toi nhan vien chi nhanh + chu nha hang.
     * @return ten ban, de hien "Staff has been called to Table X".
     */
    public Map<String, Object> callStaff(GuestPrincipal guest, CallStaffType type, String note) {
        CallStaffType requestType = type == null ? CallStaffType.GENERAL_ASSISTANCE : type;
        callStaffThrottle.acquire(guest.sessionId());
        try {
            GuestSession session = sessionRepository.findById(guest.sessionId())
                    .orElseThrow(() -> ApiException.notFound("SESSION_NOT_FOUND", "Session not found"));
            guard.activeBranch(session.getBranchId());
            Table table = tableRepository.findById(session.getTableId())
                    .orElseThrow(() -> ApiException.notFound("TABLE_NOT_FOUND", INVALID_TABLE_MESSAGE));

            String description = "Bàn " + table.getName() + ": " + requestType.label()
                    + (note == null || note.isBlank() ? "" : " - " + note.trim());
            taskNotifService.add(TaskNotifType.CUSTOMER_CALL, description, table.getId(),
                    requestType == CallStaffType.CASH_PAYMENT ? "/payments" : null,
                    session.getRestaurantId(), session.getBranchId(), guest.seeding());

            Map<String, Object> tableRef = new LinkedHashMap<>();
            tableRef.put("name", table.getName());
            tableRef.put("id", table.getId());
            Map<String, Object> event = new LinkedHashMap<>();
            event.put("table", tableRef);
            event.put("requestType", requestType);
            event.put("note", note);
            notifier.emit(SocketEvents.STAFF_CALL, event,
                    SocketRooms.branchRole(Role.STAFF, session.getBranchId()),
                    SocketRooms.restaurantRole(Role.OWNER, session.getRestaurantId()));

            Map<String, Object> data = new LinkedHashMap<>();
            data.put("tableId", table.getId());
            data.put("tableName", table.getName());
            data.put("requestType", requestType);
            data.put("cooldownSeconds", CallStaffThrottle.COOLDOWN.toSeconds());
            return data;
        } catch (RuntimeException e) {
            callStaffThrottle.release(guest.sessionId());
            throw e;
        }
    }

    /**
     * BR-11: ban phai ton tai, thuoc dung chi nhanh va dang hoat dong.
     * Loi theo UC-C01: 404 "Invalid Table Session or Table Inactive."
     */
    Table activeTableOf(String branchId, String tableId) {
        return tableRepository.findById(tableId)
                .filter(t -> branchId.equals(t.getBranchId()))
                .filter(t -> Boolean.TRUE.equals(t.getIsActive()))
                .orElseThrow(() -> ApiException.notFound("TABLE_NOT_FOUND", INVALID_TABLE_MESSAGE));
    }

    static final String INVALID_TABLE_MESSAGE = "Invalid Table Session or Table Inactive.";
}
