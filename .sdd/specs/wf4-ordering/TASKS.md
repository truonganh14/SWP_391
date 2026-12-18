# Danh sách công việc (Tasks): WF4 Gọi món và bếp

**Đầu vào (Input)**: [SPEC.md](./SPEC.md), [PLAN.md](./PLAN.md)

Dấu `[x]`: code và test tự động đã có trong repo. Mã task không dùng lại. Đường dẫn test backend tính từ `src/test/java/com/dineaura/`, code từ `src/main/java/com/dineaura/`.

## Giai đoạn 1 (Phase 1): Làm ngày 2026-12-18

- [x] T401 Test BR4-1, BR4-2 trong `customer/GuestFlowIntegrationTest.java`
- [x] T402 Test BR4-3, BR4-4, BR4-5 trong `customer/SessionCartServiceTest.java`, `customer/GuestFlowIntegrationTest.java`
- [x] T403 Test BR4-11 trong `customer/GuestFlowIntegrationTest.java`, `order/OrderServiceTest.java`
- [x] T404 Test BR4-12, BR4-13, BR4-14 trong `order/OrderServiceTest.java`
- [x] T405 Test BR4-15, BR4-16 trong `customer/CallStaffTest.java`
- [x] T406 Test Socket.IO từ chối kết nối không có token hợp lệ (BR6-1) trong `customer/GuestFlowIntegrationTest.java`

## Giai đoạn 2 (Phase 2): Cần người làm

- [ ] T407 Chạy tay AC4-1, BR4-22, BR4-23 trên điện thoại và màn bếp ✋

## Phase 3: Convergence

Việc còn lệch sau khi so code với spec và plan (`/speckit-converge`, 2026-12-18).

- [ ] T408 Chốt câu chữ BR4-5 theo quyết định về việc tự thử lại theo BR4-5 (`partial`: làm một phần)
- [ ] T409 Bổ sung phòng tắt và mã `ROOM_INACTIVE` vào BR4-2 nếu đồng ý theo BR4-2 (`partial`: làm một phần)
- [x] T410 Hiện thông báo khách gọi trên admin-fe của Staff, test trong `admin-fe/tests/taskNotif.test.mjs` theo BR4-26 (`missing`: thiếu)
- [x] T411 Nối nút chuông với dữ liệu thật: API và test trong `tasknotif/TaskNotifIntegrationTest.java`, giao diện trong `admin-fe/src/features/notifications/` theo BR4-27, BR4-28, BR4-29 (`missing`: thiếu)
