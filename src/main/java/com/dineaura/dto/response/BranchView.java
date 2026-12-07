package com.dineaura.dto.response;

import com.dineaura.model.Branch;
import com.dineaura.model.User;

import java.time.Instant;
import java.util.List;

/**
 * Chi nhanh tra ve cho Owner / Manager theo dung hop dong cua frontend: id tra ca "_id" va "id", gio mo cua tra ca
 * "openningHours" (viet sai chinh ta nhu backend cu) va "openingHours", quan ly la danh sach doi tuong
 * (frontend lay ten quan ly tu managerIds[0].name), kem so luong nhan vien / KDS / ban.
 */
public record BranchView(
        String _id,
        String id,
        String restaurantId,
        String name,
        String address,
        String phone,
        List<Branch.OpeningHour> openningHours,
        List<Branch.OpeningHour> openingHours,
        boolean isActive,
        String status,
        List<ManagerRef> managerIds,
        String managerName,
        BankAccountView customBankAccount,
        int staffCount,
        int kdsCount,
        int totalTables,
        int activeTables,
        Instant createdAt,
        Instant updatedAt
) {
    public record ManagerRef(String _id, String id, String name, String phone, String email, String role) {
        public static ManagerRef from(User u) {
            return new ManagerRef(u.getId(), u.getId(), u.getName(), u.getPhone(), u.getEmail(),
                    u.getRole() == null ? null : u.getRole().name());
        }
    }

    /** So lieu thong ke di kem mot chi nhanh. */
    public record Stats(int staff, int kds, int tables, int busyTables) {
        public static final Stats EMPTY = new Stats(0, 0, 0, 0);
    }

    public static BranchView of(Branch b, List<ManagerRef> managers, Stats stats) {
        Stats s = stats == null ? Stats.EMPTY : stats;
        boolean active = Boolean.TRUE.equals(b.getIsActive());
        List<Branch.OpeningHour> hours = b.getOpeningHours() == null ? List.of() : b.getOpeningHours();
        return new BranchView(b.getId(), b.getId(), b.getRestaurantId(), b.getName(), b.getAddress(), b.getPhone(),
                hours, hours, active, active ? "ACTIVE" : "INACTIVE", managers,
                managers.isEmpty() ? null : managers.get(0).name(), BankAccountView.from(b.getCustomBankAccount()),
                s.staff(), s.kds(), s.tables(), s.busyTables(), b.getCreatedAt(), b.getUpdatedAt());
    }
}
