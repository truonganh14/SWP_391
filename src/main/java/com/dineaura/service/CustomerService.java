package com.dineaura.service;

import com.dineaura.exception.ApiException;
import com.dineaura.model.Branch;
import com.dineaura.model.Guest;
import com.dineaura.model.GuestSession;
import com.dineaura.model.Restaurant;
import com.dineaura.model.Room;
import com.dineaura.model.Table;
import com.dineaura.model.enums.CallStaffType;
import com.dineaura.model.enums.Role;
import com.dineaura.realtime.RealtimeNotifier;
import com.dineaura.realtime.SocketEvents;
import com.dineaura.realtime.SocketRooms;
import com.dineaura.repository.GuestRepository;
import com.dineaura.repository.GuestSessionRepository;
import com.dineaura.repository.RestaurantRepository;
import com.dineaura.repository.RoomRepository;
import com.dineaura.repository.TableRepository;
import com.dineaura.security.GuestPrincipal;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Cac nghiep vu khach (khong gom dat mon / thanh toan): vao ban, xem nha hang, xem ban, goi nhan vien. */
@Service
@RequiredArgsConstructor
public class CustomerService {
    private final CustomerGuard guard;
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
        activeTableOf(branchId, tableId);
        GuestSession session = sessionService.openOrGet(restaurantId, branchId, tableId);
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

    public Map<String, Object> restaurantAndBranch(String restaurantId, String branchId) {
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
        r.put("defaultBankAccount", restaurant.getDefaultBankAccount());
        r.put("status", restaurant.getStatus());

        Map<String, Object> b = new LinkedHashMap<>();
        b.put("_id", branch.getId());
        b.put("name", branch.getName());
        b.put("address", branch.getAddress());
        b.put("phone", branch.getPhone());
        b.put("customBankAccount", branch.getCustomBankAccount());
        b.put("openingHours", branch.getOpeningHours());
        b.put("isActive", branch.getIsActive());

        Map<String, Object> data = new LinkedHashMap<>();
        data.put("restaurant", r);
        data.put("currentBranch", b);
        return data;
    }

    /** Ban dang hoat dong cua chi nhanh, nhom theo phong: { rooms: [{ roomId, roomName, tables: [...] }] }. */
    public Map<String, Object> tablesByRoom(String branchId) {
        guard.activeBranch(branchId);
        List<Table> tables = tableRepository.findByBranchIdAndIsActiveTrue(branchId);
        Map<String, Room> rooms = roomRepository.findAllById(
                        tables.stream().map(Table::getRoomId).filter(Objects::nonNull).distinct().toList())
                .stream().collect(Collectors.toMap(Room::getId, Function.identity()));

        // Ban khong co phong (hoac phong da xoa) gom vao nhom roomId = null.
        Map<String, List<Table>> grouped = tables.stream().collect(Collectors.groupingBy(
                t -> t.getRoomId() != null && rooms.containsKey(t.getRoomId()) ? t.getRoomId() : "",
                LinkedHashMap::new, Collectors.toList()));

        List<Map<String, Object>> result = new ArrayList<>();
        grouped.forEach((roomId, list) -> {
            Room room = rooms.get(roomId);
            Map<String, Object> g = new LinkedHashMap<>();
            g.put("roomId", room == null ? null : room.getId());
            g.put("roomName", room == null ? null : room.getName());
            g.put("tables", list.stream().sorted(Comparator.comparing(Table::getName,
                    Comparator.nullsFirst(Comparator.naturalOrder()))).map(t -> {
                Map<String, Object> m = new LinkedHashMap<>();
                m.put("tableId", t.getId());
                m.put("tableName", t.getName());
                m.put("capacity", t.getCapacity());
                m.put("isAvailable", t.getIsAvailable());
                return m;
            }).toList());
            result.add(g);
        });
        result.sort(Comparator.comparing(g -> (String) g.get("roomName"),
                Comparator.nullsFirst(Comparator.naturalOrder())));
        return Map.of("rooms", result);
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

            String description = "Table " + table.getName() + ": " + requestType.label()
                    + (note == null || note.isBlank() ? "" : " - " + note.trim());
            taskNotifService.add("Customer call", description, session.getRestaurantId(), session.getBranchId(),
                    guest.seeding());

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
