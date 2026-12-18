# Bước 6. Tasks: chia việc

**Để làm gì:** Chia kế hoạch thành việc nhỏ có mã, gắn với luật và file.

**Lời nói mẫu:**

> "Mỗi việc ghi rõ luật nào, file nào, nên ai cũng biết việc đó để làm gì."

## Cách đọc một việc

`- [x] T401 Test BR4-1, BR4-2 trong customer/GuestFlowIntegrationTest.java`

| Phần | Nghĩa |
|---|---|
| `[x]` | Code và test tự động đã có |
| `T401` | Mã việc, số đầu là số WF |
| `BR4-1, BR4-2` | Làm cho luật nào |
| Tên file | Sửa ở đâu |

Việc phát hiện sau khi soát lại code nằm ở [bước 9](9-converge.md).

## WF1 Tài khoản

### Một việc mẫu: T105

| Mục | Nội dung |
|---|---|
| Luật | SEC-03 |
| Vấn đề | 8 API thiếu `@PreAuthorize`: 6 của `RestaurantController`, 2 của `UserController` |
| Phải làm | Thêm khai báo quyền; viết test quét mọi controller |
| Xong khi | `ApiGuardTest` qua. Sau này quên khai báo là test rớt |

### Cả danh sách

Đã xong 6, chờ người làm 0.

- [x] T101 Test BR1-3, BR1-4, BR1-5 trong `auth/otp/OtpServiceTest.java`
- [x] T102 Test BR1-7, BR1-8, BR1-9 trong `auth/AuthServiceTest.java`, `admin/AdminUserServiceTest.java`
- [x] T103 Test BR1-11 → BR1-14 trong `auth/AuthServiceTest.java`, `security/JwtAuthFilterTest.java`, `mail/EmailServiceTest.java`
- [x] T104 Test BR1-20 trong `plan/PlanGuardInterceptorTest.java`
- [x] T105 Thêm `@PreAuthorize` cho 8 API trong `restaurant/RestaurantController.java`, `user/UserController.java`; test quét mọi controller ở `security/ApiGuardTest.java` (SEC-03, BR0-4)
- [x] T108 Tắt gửi email thật khi chạy test bằng `src/test/resources/config/application.yml`

Bản gốc: [TASKS.md](../../.sdd/specs/wf1-auth/TASKS.md)

## WF2 Nhà hàng, bàn

### Một việc mẫu: T207

| Mục | Nội dung |
|---|---|
| Luật | BR2-10 |
| Vấn đề | Khách quét QR tạo phiên thẳng vào DB, không qua khoá |
| Phải làm | Cho `GuestSessionService` mở phiên qua `TableStatusService` |
| Xong khi | 6 khách quét cùng lúc chỉ có một phiên, bàn không còn trống |

### Cả danh sách

Đã xong 8, chờ người làm 0.

- [x] T201 BR2-8: đã có test giải mã QR ở `admin-fe/tests/tableQr.test.mjs`, bổ sung truy vết
- [x] T202 Test BR2-13 → BR2-16 trong `table/RoomTableIntegrationTest.java`, `admin-fe/tests/roomExcelImport.test.mjs`
- [x] T203 Test BR2-17, BR2-19 trong `table/RoomTableIntegrationTest.java`
- [x] T204 Test BR2-18, BR2-21 trong `table/RoomTableIntegrationTest.java`, `branch/BranchStaffIntegrationTest.java`
- [x] T205 Khôi phục code bị mất khi merge `925f4e6` ở `admin-fe/src/features/{tables,branch-staff,branches}/`; 7 test admin-fe qua lại
- [x] T206 Sửa 4 test backend rớt: 3 test theo API và luật hiện hành, 1 test thiếu trường `autoAssignNewMenuItems`
- [x] T207 `customer/GuestSessionService.java` mở phiên qua `TableStatusService` (BR2-10, INV-1); test ở `customer/GuestFlowIntegrationTest.java`
- [x] T208 `admin-fe/src/features/tables/roomExcelImport.ts` không bỏ dấu khi so tên (BR2-17, BR2-19)

Bản gốc: [TASKS.md](../../.sdd/specs/wf2-restaurant/TASKS.md)

## WF3 Thực đơn, thanh toán

### Một việc mẫu: T303

| Mục | Nội dung |
|---|---|
| Luật | BR3-14 |
| Vấn đề | Luật ghi nhật ký thực đơn chưa có test |
| Phải làm | Viết 4 test: gán món, đổi giá, ẩn/hiện, hết món |
| Xong khi | `BranchMenuAuditLogTest` qua, lưu lại giá cũ thì không sinh nhật ký |

### Cả danh sách

Đã xong 3, chờ người làm 0.

- [x] T301 Test BR3-7, BR3-8 trong `menu/SoldOutOrderBlockingTest.java`
- [x] T302 Test BR3-24 trong `payment/PaymentLifecycleServiceTest.java`
- [x] T303 Test BR3-14 trong `menu/BranchMenuAuditLogTest.java` (gán món, giá, ẩn/hiện, hết món)

Bản gốc: [TASKS.md](../../.sdd/specs/wf3-menu-payment/TASKS.md)

## WF4 Gọi món, bếp

### Một việc mẫu: T402

| Mục | Nội dung |
|---|---|
| Luật | BR4-5 |
| Vấn đề | Chưa có test cho hai khách sửa giỏ cùng lúc |
| Phải làm | Giả lập giỏ bị máy khác sửa trước |
| Xong khi | `SessionCartServiceTest` qua: món của khách kia vẫn còn |

### Cả danh sách

Đã xong 6, chờ người làm 1.

- [x] T401 Test BR4-1, BR4-2 trong `customer/GuestFlowIntegrationTest.java`
- [x] T402 Test BR4-3, BR4-4, BR4-5 trong `customer/SessionCartServiceTest.java`, `customer/GuestFlowIntegrationTest.java`
- [x] T403 Test BR4-11 trong `customer/GuestFlowIntegrationTest.java`, `order/OrderServiceTest.java`
- [x] T404 Test BR4-12, BR4-13, BR4-14 trong `order/OrderServiceTest.java`
- [x] T405 Test BR4-15, BR4-16 trong `customer/CallStaffTest.java`
- [x] T406 Test Socket.IO từ chối kết nối không có token hợp lệ (BR6-1) trong `customer/GuestFlowIntegrationTest.java`
- [ ] T407 Chạy tay AC4-1, BR4-22, BR4-23 trên điện thoại và màn bếp ✋

Bản gốc: [TASKS.md](../../.sdd/specs/wf4-ordering/TASKS.md)

## WF5 Kho

### Một việc mẫu: T510

| Mục | Nội dung |
|---|---|
| Luật | BR5-2 → BR5-23 |
| Vấn đề | Nhiều mã lỗi kho chưa có test |
| Phải làm | Viết 6 test: khai báo, phiếu nhập, nấu, cảnh báo, kiểm kê, chuyển kho |
| Xong khi | `InventoryIntegrationTest` qua trên MongoDB tạm |

### Cả danh sách

Đã xong 8, chờ người làm 3.

- [x] T502 Nguyên liệu, nhà cung cấp, định lượng (BR5-1 → BR5-5): code trên `main`, **chờ nghiệm thu**
- [x] T503 Sổ kho, tồn đầu kỳ, phiếu nhập, giá vốn (BR5-6 → BR5-8): code trên `main`, **chờ nghiệm thu**
- [x] T504 Trừ kho khi nấu, tự báo hết và mở lại món (BR5-9 → BR5-15): code trên `main`, **chờ nghiệm thu**
- [x] T505 Màn hình kho ở `admin-fe/src/features/inventory/`: code trên `main`, **chờ nghiệm thu**
- [x] T506 Cảnh báo tồn thấp, hủy hàng, kiểm kê (BR5-16 → BR5-20): code trên `main`, **chờ nghiệm thu**
- [x] T507 Báo cáo kho, giá vốn, lãi gộp (BR5-24 → BR5-26): code trên `main`, **chờ nghiệm thu**
- [x] T508 Chuyển kho (BR5-21, BR5-22): code trên `main`, **chờ nghiệm thu**
- [x] T510 Test mã lỗi và luật còn thiếu trong `inventory/InventoryIntegrationTest.java`: BR5-2 → BR5-5, BR5-7, BR5-8, BR5-11, BR5-12, BR5-15 → BR5-17, BR5-19 → BR5-23
- [ ] T501 Duyệt phạm vi và hợp đồng với WF3, WF4; ký SPEC mục 9
- [ ] T509 Chốt mã HTTP cho lỗi xung đột trạng thái (SPEC mục 5.6); đổi thì sửa cả admin-fe
- [ ] Chạy tay AC5-1 → AC5-8 để nghiệm thu T502 → T508 ✋

Bản gốc: [TASKS.md](../../.sdd/specs/wf5-inventory/TASKS.md)

---

[← Bước 5](5-checklist.md) | [Mục lục](README.md) | [Bước 7 →](7-analyze.md)
