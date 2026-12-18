# Danh sách công việc (Tasks): WF2 Nhà hàng, chi nhánh, nhân sự, bàn

**Đầu vào (Input)**: [SPEC.md](./SPEC.md), [PLAN.md](./PLAN.md)

Dấu `[x]`: code và test tự động đã có trong repo. Mã task không dùng lại. Đường dẫn test backend tính từ `src/test/java/com/dineaura/`, code từ `src/main/java/com/dineaura/`.

## Giai đoạn 1 (Phase 1): Làm ngày 2026-12-18

- [x] T201 BR2-8: đã có test giải mã QR ở `admin-fe/tests/tableQr.test.mjs`, bổ sung truy vết
- [x] T202 Test BR2-13 → BR2-16 trong `table/RoomTableIntegrationTest.java`, `admin-fe/tests/roomExcelImport.test.mjs`
- [x] T203 Test BR2-17, BR2-19 trong `table/RoomTableIntegrationTest.java`
- [x] T204 Test BR2-18, BR2-21 trong `table/RoomTableIntegrationTest.java`, `branch/BranchStaffIntegrationTest.java`
- [x] T205 Khôi phục code bị mất khi merge `925f4e6` ở `admin-fe/src/features/{tables,branch-staff,branches}/`; 7 test admin-fe qua lại
- [x] T206 Sửa 4 test backend rớt: 3 test theo API và luật hiện hành, 1 test thiếu trường `autoAssignNewMenuItems`
- [x] T207 `customer/GuestSessionService.java` mở phiên qua `TableStatusService` (BR2-10, INV-1); test ở `customer/GuestFlowIntegrationTest.java`
- [x] T208 `admin-fe/src/features/tables/roomExcelImport.ts` không bỏ dấu khi so tên (BR2-17, BR2-19)

## Phase 2: Convergence

Việc còn lệch sau khi so code với spec và plan (`/speckit-converge`, 2026-12-18).

- [ ] T209 Chốt cách giữ bàn khi quét QR rồi ghi vào SPEC, `docs/REALTIME_TABLE_STATUS_API.md` theo BR2-10 (`partial`: làm một phần)
- [ ] T210 Thêm test đọc file `.xlsx` thật (hiện chỉ test `.csv`) theo BR2-13, BR2-16 (`partial`: làm một phần)
