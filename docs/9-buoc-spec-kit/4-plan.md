# Bước 4. Plan: kế hoạch kỹ thuật

**Để làm gì:** Chọn cách làm, đối chiếu với constitution, nêu rủi ro.

**Lời nói mẫu:**

> "Mỗi phần em chỉ một luồng chính, đi từ màn hình, qua controller, service, tới collection trong DB. Các PLAN này lập ngày 18/12, ghi lại thiết kế đang chạy."

## Công nghệ và cách chia lớp

| Phần | Công nghệ |
|---|---|
| Backend | Java 17, Spring Boot 3.3, cổng 3800 |
| Cơ sở dữ liệu | MongoDB |
| Màn quản lý, nhân viên, bếp | React + Vite, `admin-fe`, cổng 3001 |
| Màn khách | React + Vite, `customer-fe`, cổng 5173 |
| Realtime | Socket.IO cho đơn hàng, STOMP cho trạng thái bàn |

Mọi API đi theo một đường: **màn hình → Controller → Service → MongoDB → báo realtime**. Dưới đây là luồng chính của từng WF.

## WF1 Tài khoản

### Luồng chính: Đăng nhập

| # | Việc | Chạy ở đâu | Dữ liệu, sự kiện |
|---|---|---|---|
| 1 | Nhập email, mật khẩu | `LoginPage.tsx` |  |
| 2 | Gửi `POST /auth/login` | `AuthController.login` |  |
| 3 | Kiểm khoá tạm, rồi so mật khẩu bcrypt | `AuthService.login` | Đọc `users` |
| 4 | Sai thì tăng bộ đếm, đủ 5 lần thì khoá | `AuthService.wrongPassword` | `failedLoginAttempts`, `lockedUntil` |
| 5 | Đúng thì xoá bộ đếm, cấp hai token | `AuthService.login` | Access token 24 giờ, refresh token 30 ngày |
| 6 | Mỗi lần gọi API sau đó, kiểm khoá nhà hàng và gói | `PlanGuardInterceptor` | Đọc `restaurants` |

### Vì sao làm vậy

| Quyết định | Lý do |
|---|---|
| Thu hồi token bằng mốc `tokensValidAfter` trên tài khoản | Không cần lưu danh sách token; đổi mật khẩu hay khoá là mọi token cũ hết hiệu lực (BR1-11) |
| OTP lưu dạng băm, hết hạn bằng TTL index | Lộ DB cũng không đọc được mã (SEC-02, BR1-3) |
| Chặn khoá nhà hàng và hết hạn gói ở interceptor chung | Một chỗ áp dụng cho mọi API quản lý (BR1-19, BR1-20) |
| Thanh toán gói bằng VietQR, Casso báo về | [ADR-005](../../.sdd/rfcs/ADR-005-thanh-toan-goi-vietqr.md) |

### Rủi ro

| Rủi ro | Cách xử lý |
|---|---|
| Chạy nhiều instance thì giới hạn tần suất sai | Giữ một instance; muốn mở rộng thì chuyển sang kho dùng chung |

<details>
<summary>Đối chiếu với constitution</summary>

| Nhóm luật | Kết quả | Ghi chú |
|---|---|---|
| SEC-01 → SEC-06 | Đạt | Hôm nay thêm `@PreAuthorize` cho 8 API của `RestaurantController`, `UserController` (trước đó chỉ chặn bằng route trong `SecurityConfig`) |
| DATA, PAY-01 | Đạt | Tài khoản vừa tạo bị xoá cứng khi gửi OTP lỗi: chưa có dữ liệu nghiệp vụ nên không trái DATA-01 |
| ARCH-01 → ARCH-07 | Đạt |  |
| ENG-01 → ENG-06 | Một phần | BR1-16 → BR1-18 chưa viết theo EARS, chưa có AC (T106) |
| Ngoài phạm vi (mục 2.2) | Đạt |  |

</details>

Bản gốc: [PLAN.md](../../.sdd/specs/wf1-auth/PLAN.md)

## WF2 Nhà hàng, bàn

### Luồng chính: Khách quét QR vào bàn

| # | Việc | Chạy ở đâu | Dữ liệu, sự kiện |
|---|---|---|---|
| 1 | Quét QR, mở link có mã nhà hàng, chi nhánh, bàn | Màn khách |  |
| 2 | Nhập tên, gửi `POST /api/customer/auth/{restaurantId}/{branchId}/{tableId}` | `CustomerController` |  |
| 3 | Kiểm bàn và chi nhánh còn hoạt động | `CustomerService.createGuest` | Đọc `branches`, `tables` |
| 4 | Bàn đã có phiên thì vào chung | `GuestSessionService.openOrGet` | Đọc `guestsessions` |
| 5 | Chưa có thì khoá nhà hàng, mở một phiên, giữ bàn | `TableStatusService.openGuestSessionForTable` | Ghi `guestsessions`, `tables.isAvailable = false` |
| 6 | Báo sơ đồ bàn | STOMP `TABLE_STATUS_CHANGED` | Màn `TableStatusDiagramPage.tsx` đổi màu bàn |

### Vì sao làm vậy

| Quyết định | Lý do |
|---|---|
| Cách ly nhà hàng ở service, lấy phạm vi từ DB | [ADR-002](../../.sdd/rfcs/ADR-002-cach-ly-tenant.md) |
| STOMP riêng cho trạng thái bàn | [ADR-001](../../.sdd/rfcs/ADR-001-realtime-socketio-va-stomp.md) |
| Mở phiên bàn chỉ qua `TableStatusService.openGuestSessionForTable` | Chạy trong khoá nên hai máy quét cùng lúc chỉ có một phiên, bàn được giữ và có sự kiện (BR2-10) |
| Đọc Excel ở trình duyệt, API kiểm lại toàn bộ | Người dùng thấy lỗi từng dòng trước khi gửi; API vẫn không tin dữ liệu gửi lên (BR2-13, BR2-14) |

### Rủi ro

| Rủi ro | Cách xử lý |
|---|---|
| Khách quét QR rồi bỏ đi, bàn bị giữ mãi | Nhân viên nhả bàn ở Sơ đồ bàn; có tự nhả hay không chờ quyết định |
| Nhiều người ghi cùng lúc trong một nhà hàng phải chờ khoá | Giữ đoạn code trong khoá ngắn |

<details>
<summary>Đối chiếu với constitution</summary>

| Nhóm luật | Kết quả | Ghi chú |
|---|---|---|
| SEC-01 → SEC-06 | Đạt | Số tài khoản trong nhật ký được che, có test |
| DATA, PAY-01 | Đạt | Nhập file lỗi giữa chừng thì xoá bản ghi vừa tạo, chưa có đơn nên không trái DATA-01 |
| ARCH-01 → ARCH-07 | Đạt | `branchCatalog.ts` gọi `fetch` tới danh mục công khai bên ngoài, không phải API của hệ thống |
| ENG-01 → ENG-06 | Đạt | Các luật BR2-13 → BR2-21 đã có test |
| Ngoài phạm vi (mục 2.2) | Đạt |  |

</details>

Bản gốc: [PLAN.md](../../.sdd/specs/wf2-restaurant/PLAN.md)

## WF3 Thực đơn, thanh toán

### Luồng chính: Thu tiền mặt

| # | Việc | Chạy ở đâu | Dữ liệu, sự kiện |
|---|---|---|---|
| 1 | Chọn bàn, xem hoá đơn | `PaymentsPage.js` | `GET /api/payments/sessions/{sessionId}/invoice` |
| 2 | Nhập tiền khách đưa, gửi `POST /api/payments/sessions/{sessionId}/cash` | `PaymentController` |  |
| 3 | Khoá theo phiên | `PaymentLifecycleService.payCash` | `SessionMutationLock` |
| 4 | Đã trả chưa, món xong chưa, tổng có đổi không, đủ tiền không | `PaymentLifecycleService.settleCash` | Đọc `orders`, `orderitems` |
| 5 | Ghi thanh toán | `PaymentLifecycleService.settleCash` | Ghi `payments`, `settlementKey` duy nhất |
| 6 | Đánh dấu đơn đã trả, đóng phiên, trả bàn về trống | `OrderPaymentHandoff`, `GuestPaymentHandoff` | Ghi `orders`, `guestsessions`, `tables` |
| 7 | Báo mọi màn | Socket.IO `order:paid` | Khách, nhân viên, chủ thấy ngay |

### Vì sao làm vậy

| Quyết định | Lý do |
|---|---|
| Món gốc dùng chung, chi nhánh chỉ lưu phần khác | Sửa món một lần cho cả chuỗi, chi nhánh vẫn có giá riêng (BR3-1, BR3-12) |
| Chặn trả tiền hai lần bằng khoá phiên và index duy nhất | DB là chốt cuối nếu hai yêu cầu tới cùng lúc (PAY-01, BR3-21) |
| Chụp tên, giá, thuế vào món lúc đặt | Đổi giá không làm đổi hoá đơn cũ (DATA-02, BR3-9) |
| Ghi nguồn hết món `MANUAL` / `INVENTORY` | Kho chỉ mở lại món do kho đóng (BR3-35) |

### Rủi ro

| Rủi ro | Cách xử lý |
|---|---|
| Casso chưa được chạy với tài khoản thật trong lần kiểm này | Có xác nhận chuyển khoản bằng tay (BR3-25) |
| Giá lẻ thập phân lọt vào DB | Xem T304 |

<details>
<summary>Đối chiếu với constitution</summary>

| Nhóm luật | Kết quả | Ghi chú |
|---|---|---|
| SEC-01 → SEC-06 | Đạt | Webhook Casso kiểm chữ ký HMAC; khoá Casso mã hoá AES-256 |
| DATA, PAY-01 | Đạt |  |
| ARCH-01 → ARCH-07 | Đạt | Tải ảnh gọi `fetch` thẳng tới Cloudinary, tra ngân hàng gọi danh mục công khai: không phải API của hệ thống |
| ENG-01 → ENG-06 | Một phần | ENG-02: giá món lưu kiểu `Double`, chưa phải số nguyên (T304) |
| Ngoài phạm vi (mục 2.2) | Đạt |  |

</details>

Bản gốc: [PLAN.md](../../.sdd/specs/wf3-menu-payment/PLAN.md)

## WF4 Gọi món, bếp

### Luồng chính: Từ đặt món tới lúc mang ra

| # | Việc | Chạy ở đâu | Dữ liệu, sự kiện |
|---|---|---|---|
| 1 | Khách bấm đặt, `POST /api/customer/orders/{restaurantId}/{branchId}` | `CustomerOrderService.createOrder` | Ghi `orders`, `orderitems` ở `pending`, chụp giá |
| 2 | Báo nhân viên | Socket.IO `order:create` | `StaffOrdersPage.tsx` |
| 3 | Nhân viên duyệt | `OrderService.confirm` | Kho không đủ thì từ chối (BR5-39). Đủ thì `pending` → `confirmed`, phát `order:confirm`, bếp kêu chuông |
| 4 | Trừ kho | `OrderStockService.syncStock` | Gọi WF5 ngay lúc duyệt (BR5-9). Ghi sổ lỗi thì món vẫn `confirmed`, 30 giây sau thử lại |
| 5 | Bếp bấm Bắt đầu nấu | `OrderService.moveStatus` | `confirmed` → `cooking`, không trừ kho thêm |
| 6 | Bếp bấm Nấu xong | `OrderService.moveStatus` | `cooking` → `ready`, báo nhân viên mang ra |
| 7 | Nhân viên mang ra | `OrderService.moveStatus` | `ready` → `served` |

### Vì sao làm vậy

| Quyết định | Lý do |
|---|---|
| Socket.IO cho đơn hàng | [ADR-001](../../.sdd/rfcs/ADR-001-realtime-socketio-va-stomp.md) |
| Giỏ chung có `version`, ghi lỗi thì đọc lại rồi thử tiếp | Hai khách thêm món cùng lúc không mất món của nhau (BR4-5) |
| Huỷ món là đổi trạng thái, không xoá | Giữ lịch sử để đối chiếu (BR4-10, BR4-18) |
| Trừ kho lỗi không chặn bếp | Lưu việc còn nợ vào món, thử lại mỗi 30 giây (BR4-25, [ADR-006](../../.sdd/rfcs/ADR-006-inventory.md)) |

### Rủi ro

| Rủi ro | Cách xử lý |
|---|---|
| Nhiều khách cùng quét phải chờ khoá của nhà hàng | Khoá chỉ dùng khi bàn chưa có phiên; khách vào sau đọc thẳng phiên đang mở |
| Điện thoại khách mất mạng | Vào lại bằng token còn hạn, tải lại giỏ và đơn qua REST (BR6-2) |

<details>
<summary>Đối chiếu với constitution</summary>

| Nhóm luật | Kết quả | Ghi chú |
|---|---|---|
| SEC-01 → SEC-06 | Đạt | API khách dùng `guestToken` qua `GuestAuthInterceptor`, không dùng `@PreAuthorize` |
| DATA, PAY-01 | Đạt |  |
| ARCH-01 → ARCH-07 | Đạt | Có test quét code cho ARCH-03 (chỉ `OrderEvents` phát sự kiện đơn) |
| ENG-01 → ENG-06 | Đạt | Mọi luật có test hoặc dấu ✋ |
| Ngoài phạm vi (mục 2.2) | Đạt |  |

</details>

Bản gốc: [PLAN.md](../../.sdd/specs/wf4-ordering/PLAN.md)

## WF5 Kho

### Luồng chính: Nhân viên duyệt món thì kho tự trừ

| # | Việc | Chạy ở đâu | Dữ liệu, sự kiện |
|---|---|---|---|
| 1 | Nhân viên bấm Duyệt đơn | `StaffOrdersPage.tsx` → `OrderService.confirm` | Kiểm tra tồn đủ (`InventoryService.requireStock`) |
| 2 | Lấy và chụp định lượng món | `OrderStockService.syncStock` | Đọc `recipes`, lưu vào món (`stockPlan`) |
| 3 | Món đã trừ đủ chưa? Đủ thì dừng; giảm hoặc huỷ thì cộng trả | `InventoryService.syncStock` | Cộng các dòng `CONSUME`, `RETURN` của món trong `stock_movements` |
| 4 | Ghi sổ và trừ tồn | `StockLedger.post` | Ghi `stock_movements`, `branch_stocks`, `audit_logs` |
| 5 | Tính số phần còn nấu được | `InventoryService.servings` | Lấy nguyên liệu ít phần nhất |
| 6 | Về 0 thì báo hết món | `InventoryService.changed` | Qua service WF3, phát `menuItem:soldOut`, nguồn `INVENTORY` |

### Vì sao làm vậy

| Quyết định | Lý do |
|---|---|
| Sổ kho chỉ thêm, tồn là bản tính sẵn | Đối soát được, sai thì ghi dòng điều chỉnh (INV5-1, INV5-3). [ADR-006](../../.sdd/rfcs/ADR-006-inventory.md) |
| `_id` dòng sổ là `type:refId:ingredientId` | DB chặn trừ kho hai lần (INV5-2) |
| Giá vốn bình quân gia quyền | Đủ cho đồ án, không cần quản lý theo lô (SPEC mục 2) |
| Trừ kho sau khi đổi trạng thái món, lỗi thì thử lại | Kho hỏng không làm dừng bếp (BR4-25) |

### Rủi ro

| Rủi ro | Cách xử lý |
|---|---|
| MongoDB chạy một node thường thì ghi kho lỗi | Dùng Atlas hoặc replica set, xem `docs/WF6-kho.md` |
| Nhà hàng khác múi giờ xem sai ngày trong báo cáo | Chốt T511 |

<details>
<summary>Đối chiếu với constitution</summary>

| Nhóm luật | Kết quả | Ghi chú |
|---|---|---|
| SEC-01 → SEC-06 | Đạt | STAFF, KDS không nhận giá vốn từ API tồn kho |
| DATA, PAY-01 | Đạt |  |
| ARCH-01 → ARCH-07 | Đạt | Báo hết món qua service của WF3, không ghi thẳng collection |
| ENG-01 → ENG-06 | Một phần | Chưa đo hiệu năng mục 6 (T512); BR5-18 chưa có test (T513) |
| Ngoài phạm vi (mục 2.2) | Đạt |  |

</details>

Bản gốc: [PLAN.md](../../.sdd/specs/wf5-inventory/PLAN.md)

---

[← Bước 3](3-clarify.md) | [Mục lục](README.md) | [Bước 5 →](5-checklist.md)
