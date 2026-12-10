# ĐẶC TẢ HỆ THỐNG DINEAURA: BẢN THỎA THUẬN KỸ THUẬT (WF1–WF5)

| Mục | Nội dung |
|---|---|
| Dự án | DineAura: quản lý nhà hàng, gọi món tại bàn qua QR (SWP391) |
| Phiên bản | **1.1.0** |
| Trạng thái | **DRAFT**, chờ các bên duyệt ở mục 17. Khi đủ chữ ký: đổi thành **APPROVED**, gắn tag git `spec/system/v1.1.0` |
| Chủ sở hữu | Trường Anh (trưởng nhóm) |
| Căn cứ | Code nhánh `main`, commit `282d662` (sau PR #13) |
| Phạm vi | Toàn hệ thống: Backend (Spring Boot), `admin-fe`, `customer-fe` |
| Tài liệu đi kèm | [`CONSTITUTION.md`](CONSTITUTION.md) (luật bất biến), [`../CLAUDE.md`](../CLAUDE.md) (bối cảnh cho AI agent) |

> **Nguyên tắc của bản thỏa thuận này**
> 1. Đây là **nguồn sự thật duy nhất** cho giao tiếp giữa các phần: API, sự kiện realtime, trạng thái, phân quyền, dữ liệu. Frontend chỉ gọi những gì ghi ở đây. Backend không đổi những gì ghi ở đây khi chưa sửa spec.
> 2. Muốn đổi hợp đồng thì **sửa file này trong cùng PR với code** và làm theo mục 16.
> 3. Khi spec và code khác nhau, coi là **lỗi**. Bên làm khác spec phải sửa code, hoặc cập nhật spec theo mục 16.
> 4. Khi AI sinh code sai: **sửa spec cho rõ rồi sinh lại**, không vá tay mà để spec cũ (theo playbook SDD).

**Cách đọc yêu cầu (EARS):** mỗi yêu cầu có mã `BRx-y` và loại trong ngoặc vuông:

| Loại | Mẫu câu | Dùng khi |
|---|---|---|
| `[U]` Luôn đúng | THE `<hệ thống>` SHALL `<hành vi>` | Luật áp dụng mọi lúc |
| `[E]` Sự kiện | WHEN `<sự kiện>`, THE `<hệ thống>` SHALL `<hành vi>` | Hành vi xảy ra tại một thời điểm |
| `[S]` Trạng thái | WHILE `<trạng thái>`, THE `<hệ thống>` SHALL `<hành vi>` | Hành vi kéo dài suốt một trạng thái |
| `[O]` Tuỳ chọn | WHERE `<tính năng được bật>`, THE `<hệ thống>` SHALL `<hành vi>` | Tính năng bật bằng cấu hình |
| `[X]` Không mong muốn | IF `<lỗi / điều kiện xấu>`, THEN THE `<hệ thống>` SHALL `<phản ứng>` | Xử lý lỗi |

SHALL = bắt buộc, SHOULD = nên có, MAY = tuỳ chọn. Mỗi yêu cầu được truy vết tới test ở mục 14.

---

## 1. Bối cảnh và mục tiêu

**Vấn đề:**
- Nhà hàng nhiều chi nhánh gọi món bằng giấy: nhân viên phải đi lại bàn ghi món, dễ sai món, bếp nhận món chậm.
- Khách phải chờ nhân viên mới gọi được món, gọi thêm hay tính tiền.
- Chủ nhà hàng không có số liệu doanh thu và món bán chạy theo từng chi nhánh.

**Mục tiêu:** khách tự gọi món bằng điện thoại qua QR tại bàn; nhân viên, bếp và thu ngân nhận thông tin ngay; chủ xem được doanh thu.

**Đo thành công (cho buổi bảo vệ):**

| Mã | Chỉ số | Ngưỡng |
|---|---|---|
| G-1 | Kịch bản demo toàn luồng (mục 13, AC-DEMO) chạy hết mà không cần F5 hay sửa tay dữ liệu | 10/10 bước |
| G-2 | Thời gian từ lúc khách bấm "Đặt món" tới lúc đơn hiện ở màn nhân viên (mạng LAN) | dưới 2 giây |
| G-3 | Test tự động qua hết | 100% |
| G-4 | Không có dữ liệu chéo giữa hai nhà hàng (thử bằng 2 tài khoản OWNER) | 0 lần lộ |

**Bối cảnh kỹ thuật:** Spring Boot 3.3, Java 17, MongoDB (Atlas khi dùng chung), React 19 + Vite 7, Socket.IO và STOMP cho realtime. Chạy demo **một instance** backend.

---

## 2. Phạm vi

### 2.1 Trong phạm vi

| WF | Tên | Nội dung chính | Phụ trách |
|---|---|---|---|
| WF1 | Tài khoản, phân quyền, quản trị | Đăng ký chủ nhà hàng, OTP email, đăng nhập/JWT, đổi/quên mật khẩu, ADMIN quản lý nhà hàng, tài khoản, gói | (chưa điền) |
| WF2 | Nhà hàng, chi nhánh, nhân sự, bàn | Tạo nhà hàng, chi nhánh, gán Manager/Staff/KDS, phòng, bàn, QR bàn, trạng thái bàn realtime | Đức |
| WF3 | Thực đơn và báo cáo món | Danh mục, món gốc, giá và ẩn món theo chi nhánh, báo hết món realtime, món bán chạy | Tùng |
| WF4 | Gọi món và bếp | Khách vào bàn, giỏ chung, đặt/sửa/huỷ món, nhân viên duyệt, màn bếp, lịch sử đơn, gọi nhân viên | Trường Anh |
| WF5 | Thanh toán và doanh thu | Hoá đơn theo phiên bàn, tiền mặt, VietQR, xác nhận chuyển khoản (thủ công hoặc Casso), in hoá đơn, báo cáo doanh thu | Linh |

### 2.2 Ngoài phạm vi

| Không làm | Lý do |
|---|---|
| Gửi email hoá đơn (WF5-18) | Đã thống nhất cắt; in hoá đơn 80 mm là đủ cho demo |
| So sánh doanh thu nhiều kỳ (WF5-21/22) | Đã thống nhất cắt; báo cáo một khoảng ngày là đủ |
| Nhân viên tạo đơn hộ khách (WF4-13) | Đã thống nhất cắt; khách tự gọi qua QR |
| In phiếu bếp (WF4-19) | Đã thống nhất cắt; dùng màn bếp |
| Thanh toán gói dịch vụ online | ADMIN kích hoạt gói thủ công |
| Đăng nhập bằng Google/Facebook, 2FA | Ngoài yêu cầu đồ án |
| Khách có tài khoản, tích điểm, đặt bàn trước | Khách chỉ cần nhập tên |
| Chạy nhiều instance backend | Khoá chống trùng thanh toán là khoá trong tiến trình, cộng index duy nhất ở DB |
| Trang "Cấu Hình Thanh Toán" (`/payment-settings`) | Đang là trang giữ chỗ; ngân hàng khai báo ở màn **Thanh Toán** |

### 2.3 Ranh giới không được tự quyết (người hoặc AI)

Những việc sau **phải hỏi người phụ trách** và sửa spec trước, không tự làm trong PR code:
- Đổi tên trường, tên collection, tên API, tên sự kiện socket, mã lỗi đã ghi ở đây.
- Thêm hoặc xoá vai trò, đổi bảng phân quyền mục 7.
- Thêm thư viện mới vào `pom.xml` hoặc `package.json`.
- Đổi cách tính tiền, thuế, làm tròn.
- Đổi thứ tự trạng thái món (mục 11.1) hoặc điều kiện thanh toán.
- Thêm tính năng ở mục 2.2.

---

## 3. Thuật ngữ

| Thuật ngữ | Nghĩa |
|---|---|
| Nhà hàng (restaurant) | Một chủ (OWNER) có đúng một nhà hàng; mọi dữ liệu thuộc về một nhà hàng (tenant) |
| Chi nhánh (branch) | Điểm bán thuộc nhà hàng; số chi nhánh giới hạn theo gói |
| Phòng (room) / Bàn (table) | Khu vực và bàn trong chi nhánh; mỗi bàn có một mã QR |
| Phiên bàn (guest session) | Một lượt khách ngồi bàn, mở khi khách đầu tiên quét QR, đóng khi thanh toán xong |
| Khách (guest) | Người quét QR, nhập tên, nhận `guestToken`; không cần tài khoản |
| Giỏ chung (session cart) | Giỏ hàng dùng chung cho mọi khách trong cùng phiên bàn |
| Đơn (order) / Món trong đơn (order item) | Một lần đặt gồm nhiều món; trạng thái tính theo **từng món** |
| Hoá đơn (invoice) | Tổng hợp mọi món chưa huỷ của phiên bàn, có thuế |
| Payment | Một giao dịch thanh toán (tiền mặt hoặc online) gắn với một phiên bàn |
| Ngày kinh doanh (business day) | Ngày dùng để reset "hết món"; món báo hết chỉ hết trong ngày đó |

---

## 4. Vai trò người dùng

| Vai trò | Ai | Phạm vi dữ liệu |
|---|---|---|
| `ADMIN` | Quản trị nền tảng | Mọi nhà hàng (chỉ khu `/api/admin/**`) |
| `OWNER` | Chủ nhà hàng | Nhà hàng của mình và mọi chi nhánh |
| `MANAGER` | Quản lý | Các chi nhánh được gán |
| `STAFF` | Nhân viên phục vụ, thu ngân | Chi nhánh được gán |
| `KDS` | Tài khoản bếp | Chi nhánh được gán |
| Khách | Người quét QR | Một phiên bàn, xác thực bằng `guestToken` |
| Hệ thống | Tác vụ tự động, Casso | Webhook Casso; reset hết món theo ngày |

**Không phải vai trò:** khách có tài khoản đăng nhập, nhân viên giao hàng, nhà cung cấp.

---

## 5. Kiến trúc và môi trường

| Thành phần | Công nghệ | Cổng dev |
|---|---|---|
| Backend | Spring Boot 3.3, Java 17, MongoDB | `3800` (REST, Socket.IO tại `/socket.io/`, STOMP tại `/ws/table-status`) |
| admin-fe | React 19 + Vite | `3001` |
| customer-fe | React + Vite | `5173` (proxy `/api`, `/socket.io` → backend) |

**Biến môi trường backend (không commit giá trị thật):**

| Biến | Mặc định | Ý nghĩa |
|---|---|---|
| `MONGODB_URI` | `mongodb://localhost:27017/dineaura` | Chuỗi kết nối DB (Atlas khi dùng chung) |
| `SPRING_PROFILES_ACTIVE` | (trống) | `dev` cho phép CORS từ 3000, 3001, 5173 |
| `CORS_ORIGINS` | `http://localhost:3000` | Origin được phép gọi API |
| `JWT_SECRET` | (tạm sinh mỗi lần chạy) | Khoá ký JWT. Đặt cố định để token còn hiệu lực sau khi khởi động lại |
| `JWT_ACCESS_TTL` / `JWT_REFRESH_TTL` | `PT24H` / `P30D` | Hạn access token / refresh token |
| `MAIL_HOST`, `MAIL_PORT`, `MAIL_USERNAME`, `MAIL_PASSWORD`, `MAIL_FROM` | (trống) | SMTP gửi OTP. Không đặt `MAIL_HOST` thì OTP chỉ in ra log |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | (trống) | Tạo tài khoản ADMIN lúc khởi động |
| `CASSO_MASTER_KEY` | (trống) | 64 ký tự hex, mã hoá khoá Casso trong DB |
| `WF5_CASSO_ENABLED` | `false` | `true` thì bật webhook Casso |
| `RATE_LIMIT_ENABLED` | `true` | Giới hạn tần suất (OTP, gọi nhân viên…) |

**Biến môi trường frontend:** `admin-fe`: `VITE_API_BASE_URL`, `VITE_CUSTOMER_BASE_URL` (link nhúng trong QR bàn). `customer-fe`: `VITE_APP_API` (mặc định `/api`), `VITE_APP_SOCKET_URL`.

---

## 6. Quy ước chung của API

### 6.1 Định dạng phản hồi

Mọi API REST trả **cùng một khung**:

```json
{ "code": 200, "success": true, "message": "Success", "data": { } }
```

- Danh sách có phân trang thêm `pagination` và `total`.
- Lỗi: `success: false`, `data: null`, thêm `errorCode` (chuỗi IN_HOA, ổn định, dùng để FE xử lý):

```json
{ "code": 409, "success": false, "message": "Chưa cấu hình tài khoản nhận chuyển khoản.", "data": null, "errorCode": "BANK_NOT_CONFIGURED" }
```

### 6.2 Mã HTTP

| Mã | Khi nào |
|---|---|
| 200 / 201 | Thành công / tạo mới |
| 400 | Dữ liệu sai (`INVALID_FIELDS`, `INVALID_OTP`, `NOT_ALLOW_UPDATE`…) |
| 401 | Chưa đăng nhập, token sai/hết hạn, sai mật khẩu (`INVALID_CREDENTIALS`) |
| 403 | Không đủ quyền, tài khoản chưa xác thực/bị khoá |
| 404 | Không tìm thấy **hoặc** thuộc nhà hàng khác |
| 409 | Xung đột trạng thái (`BILL_NOT_READY`, `BILL_CHANGED`, `SESSION_ALREADY_PAID`…) |
| 429 | Vượt giới hạn tần suất, tài khoản khoá tạm (`ACCOUNT_TEMPORARILY_LOCKED`) |
| 503 | Dịch vụ ngoài lỗi (gửi email `EMAIL_SEND_FAILED`), DB không phản hồi |

- **BR0-1 [U]:** THE backend SHALL trả mọi phản hồi theo khung 6.1, kể cả lỗi.
- **BR0-2 [X]:** IF xảy ra lỗi không lường trước, THEN THE backend SHALL trả thông báo chung, không lộ stack trace hay chi tiết driver DB.
- **BR0-3 [U]:** THE frontend SHALL hiển thị `message` của backend khi có, và chỉ dùng câu chung khi không có `message`.

### 6.3 Xác thực

| Loại | Header | Lấy từ | Hạn |
|---|---|---|---|
| Nhân viên (mọi vai trò) | `Authorization: Bearer <accessToken>` | `POST /auth/login` | 24 giờ (refresh 30 ngày qua `POST /auth/refresh`) |
| Khách | `Authorization: Bearer <guestToken>` | `POST /api/customer/auth/{restaurantId}/{branchId}/{tableId}` | 12 giờ, gắn với một phiên bàn |

### 6.4 Quy ước dữ liệu

- ID: chuỗi ObjectId 24 ký tự hex.
- Thời gian: ISO-8601, **UTC** (`2026-12-10T07:00:00Z`). Tham số ngày dùng `yyyy-MM-dd`.
- Tiền: **VND, số nguyên** (đồng). Tổng hoá đơn làm tròn đến đồng.
- Trạng thái món: chữ thường (`pending`, `confirmed`…). Enum khác: IN_HOA (`OCCUPIED`, `OWNER`…).
- Tài liệu API tự sinh: `GET /api-docs` (OpenAPI), kiểm tra sống: `GET /actuator/health`.

---

## 7. Phân quyền

### 7.1 Theo API (backend là nơi kiểm tra cuối cùng)

| Nhóm API | ADMIN | OWNER | MANAGER | STAFF | KDS | Khách |
|---|:-:|:-:|:-:|:-:|:-:|:-:|
| `/api/admin/**` (nhà hàng, tài khoản, gói) | ✔ | | | | | |
| `/api/restaurants/**` (nhà hàng, ngân hàng mặc định) | | ✔ | | | | |
| Chi nhánh: xem, sửa thông tin vận hành | | ✔ | ✔ | | | |
| Chi nhánh: tạo, xoá, bật/tắt, ngân hàng riêng | | ✔ | | | | |
| Nhân sự chi nhánh (`/staff`) | | ✔ | ✔ | | | |
| Gán Manager (`PUT /manager`) | | ✔ | | | | |
| Phòng, bàn: tạo, sửa, chuyển phòng | | ✔ | ✔ | | | |
| Bàn: xem, giữ/nhả, bật/tắt, ưu tiên | | ✔ | ✔ | ✔ | | |
| Trạng thái bàn (`/table-status`) | | ✔ | ✔ | ✔ | ✔ | |
| Danh mục, món gốc: thêm, sửa, xoá | | ✔ | | | | |
| Món gốc: xem | | ✔ | ✔ | | ✔ | |
| Menu chi nhánh: xem | | ✔ | ✔ | ✔ | ✔ | |
| Menu chi nhánh: đổi giá | | ✔ | ✔ | | | |
| Menu chi nhánh: ẩn món, báo hết món | | ✔ | ✔ | | ✔ | |
| Món bán chạy | | ✔ | ✔ | | | |
| Đơn theo bàn, duyệt, sửa/huỷ món, lịch sử | | ✔ | ✔ | ✔ | | |
| Hàng đợi bếp, đổi trạng thái món | | ✔ | ✔ | ✔ | ✔ | |
| Thu tiền, hoá đơn (`/api/payments/**`) | | ✔ | ✔ | ✔ | | |
| Báo cáo doanh thu (`/api/payments/reports`) | | ✔ | ✔ | | | |
| `/api/customer/**`, `/api/customer/checkout/**` | | | | | | ✔ |

- **BR0-4 [U]:** THE backend SHALL kiểm tra quyền ở mọi API bằng `@PreAuthorize`, không dựa vào việc frontend ẩn nút.
- **BR0-5 [U]:** THE backend SHALL lọc mọi truy vấn của nhân viên theo nhà hàng hoặc chi nhánh của người gọi, lấy từ dữ liệu phân công hiện tại trong DB, không tin claim trong JWT.
- **BR0-6 [X]:** IF tài nguyên thuộc nhà hàng hoặc chi nhánh khác, THEN THE backend SHALL trả **404** (không lộ sự tồn tại) hoặc **403**. Chi tiết: `docs/TENANT_ISOLATION.md`.

### 7.2 Theo trang admin-fe (`admin-fe/src/roleAccess.ts`)

| Trang | Vai trò | Trang chủ theo vai trò |
|---|---|---|
| `/dashboard` | OWNER | OWNER → `/dashboard` |
| `/branches` | OWNER, MANAGER | MANAGER → `/branches` |
| `/dashboard/tables` (sơ đồ bàn) | OWNER, MANAGER, STAFF, KDS | |
| `/orders` (đơn theo bàn), `/order-history`, `/payments` | OWNER, MANAGER, STAFF | STAFF → `/orders` |
| `/kds` (màn bếp) | OWNER, MANAGER, KDS | KDS → `/kds` |
| `/change-password` | Mọi vai trò | |
| Trang còn lại (`/menu`, `/reports`, `/settings`…) | OWNER | ADMIN → `/admin/dashboard` |

- **BR0-7 [U]:** THE admin-fe SHALL chỉ hiện ở menu trái những trang vai trò được vào.
- **BR0-8 [X]:** IF người dùng gõ thẳng URL trang không được phép, THEN THE admin-fe SHALL hiện "Không có quyền truy cập".

---

## 8. Mô hình dữ liệu (MongoDB)

Chỉ liệt kê trường có ý nghĩa nghiệp vụ. Mọi document có thêm `_id`, `createdAt`, `updatedAt`. Trường `isSeed` đánh dấu dữ liệu mẫu.

| Collection | Trường chính | Ràng buộc |
|---|---|---|
| `users` | `email`, `password` (bcrypt), `name`, `phone`, `role`, `status`, `isVerified`, `isFirstLogin`, `restaurantId`, `branchId`, `failedLoginAttempts`, `lockedUntil`, `tokensValidAfter`, `lastLoginAt` | `email` **duy nhất** |
| `otps` | `email`, `purpose` (xác thực email / đặt lại mật khẩu), `codeHash`, `attempts`, `sentAt`, `expiresAt` | Duy nhất theo (`email`, `purpose`); TTL index tự xoá khi hết hạn |
| `restaurants` | `name`, `slug`, `ownerId`, `subscriptionId`, `subscriptionExpireTime`, `defaultBankAccount`, `status`, `settings`, `numberOfBranches` | Một OWNER một nhà hàng; `slug` duy nhất |
| `subscriptions` (gói) | `name`, `numberOfBranch`, `allowedRightKeys`, `price`, `numberOfMonths`, `isActive` | |
| `branches` | `restaurantId`, `name`, `address`, `phone`, `managerIds[]`, `customBankAccount`, `openningHours[]`, `isActive`, `isDeleted` | Tên chi nhánh duy nhất trong nhà hàng (kể cả chi nhánh đã xoá mềm) |
| `branch_staff_assignments` | `restaurantId`, `branchId`, `userId`, `role`, `status`, `assignedAt/By`, `removedAt/By` | Lịch sử gán nhân sự |
| `rooms` | `restaurantId`, `branchId`, `name`, `numberOfTable`, `isActive` | |
| `tables` | `restaurantId`, `branchId`, `roomId`, `name`, `capacity`, `isAvailable`, `isActive`, `isDeleted` | Bàn thuộc đúng chuỗi nhà hàng → chi nhánh → phòng |
| `categories` | `restaurantId`, `name`, `isActive` | Không xoá được khi còn món |
| `defaultmenuitems` (món gốc) | `restaurantId`, `categoryId`, `name`, `description`, `images[]`, `basePrice`, `tags[]`, `ingredients[]`, `isActive`, `isVegetarian`, `customTaxRate`, `isDeleted` | `basePrice > 0`; tên món duy nhất trong nhà hàng |
| `branchmenuitems` | `restaurantId`, `branchId`, `defaultMenuItemId`, `customPrice`, `hidden` | Giá riêng và ẩn món theo chi nhánh |
| `branchmenuitemsoldouts` | `branchId`, `defaultMenuItemId`, `isSoldOut`, `businessDay` | Hết món theo ngày kinh doanh |
| `guestsessions` (phiên bàn) | `restaurantId`, `branchId`, `tableId`, `priority`, `endedAt` | Mỗi bàn **tối đa một** phiên đang mở (`endedAt = null`) |
| `guests` | `sessionId`, `name` | |
| `sessioncarts` (giỏ chung) | `version`, `items[]` (`menuItemId`, `quantity`, `addedBy`), `updatedBy` | Một giỏ mỗi phiên; `version` chống ghi đè |
| `orders` | `restaurantId`, `branchId`, `tableId`, `guestSessionId`, `isPaid`, `subtotal`, `taxAmount`, `total`, `note`, `staffId` | |
| `orderitems` | `orderId`, `menuItemId`, `nameSnapshot`, `priceSnapshot`, `taxRateSnapshot`, `quantity`, `note`, `status`, `createdBy`, `updatedBy` | Giá và thuế là **ảnh chụp** lúc đặt |
| `payments` | `paymentType`, `restaurantId`, `branchId`, `sessionId`, `method`, `paymentSuccess`, `amount`, `paidAt`, `staffId`, `onlineBankingDescription`, `invoice`, `cashReceived`, `change`, `receivingAccount`, `lastFailure`, `settlementKey`, `transactionKey`, `gatewayKey` | `settlementKey`, `transactionKey`, `gatewayKey` **duy nhất** (chặn thanh toán trùng) |
| `tasknotifs` | `restaurantId`, `branchId`, `title`, `description`, `isTaken`, `takenById`, `link` | Thông báo gọi nhân viên |

**Bất biến dữ liệu:**
- **INV-1:** mỗi bàn có tối đa **một** phiên bàn đang mở.
- **INV-2:** mỗi phiên bàn có tối đa **một** payment thành công.
- **INV-3:** giá, tên, thuế suất của món trong đơn **không đổi** sau khi đặt, dù món gốc đổi giá.
- **INV-4:** tổng tiền đơn = tổng (`priceSnapshot × quantity`) của các món **không** `cancelled`, cộng thuế.
- **INV-5:** dữ liệu xoá theo kiểu **xoá mềm** (`isDeleted`, `isActive`, `endedAt`) cho chi nhánh, bàn, món; không xoá cứng bản ghi có lịch sử đơn.

---

## 9. Yêu cầu chức năng theo từng WF

Ký hiệu cột Quyền: O = OWNER, M = MANAGER, S = STAFF, K = KDS, A = ADMIN, G = khách, — = công khai.

### 9.1 WF1: Tài khoản, phân quyền, quản trị

| Method | Đường dẫn | Quyền | Chức năng |
|---|---|---|---|
| POST | `/auth/signup` | — | Đăng ký chủ nhà hàng, gửi OTP |
| POST | `/auth/verify-email` | — | Xác thực email bằng OTP |
| POST | `/auth/resend-verify-email` | — | Gửi lại OTP |
| POST | `/auth/login` | — | Đăng nhập, trả `accessToken`, `refreshToken`, `user`, `isFirstLogin` |
| POST | `/auth/refresh` | — | Cấp access token mới |
| POST | `/auth/logout` | Đã đăng nhập | Thu hồi mọi token |
| POST | `/auth/forgot-password` | — | Gửi OTP đặt lại mật khẩu |
| POST | `/auth/reset-password` | — | Đặt lại mật khẩu bằng OTP |
| PUT | `/api/users/me/password` | Đã đăng nhập | Đổi mật khẩu (trả token mới) |
| GET / PUT | `/api/users/me` | Đã đăng nhập | Xem / sửa hồ sơ |
| GET | `/api/admin/dashboard` | A | Số liệu tổng |
| GET | `/api/admin/restaurants`, `/{id}` | A | Danh sách / chi tiết nhà hàng |
| PATCH | `/api/admin/restaurants/{id}/status` | A | Khoá / mở nhà hàng |
| POST | `/api/admin/restaurants/{id}/plan` | A | Kích hoạt / gia hạn gói (thủ công) |
| GET | `/api/admin/users`, `/{id}` | A | Danh sách / chi tiết tài khoản |
| PATCH | `/api/admin/users/{id}/status` | A | Khoá / mở tài khoản |
| POST | `/api/admin/users/{id}/unlock` | A | Mở khoá tạm do nhập sai mật khẩu |
| GET/POST/PUT/DELETE | `/api/admin/plans/**` | A | Quản lý gói (xoá chỉ khi chưa nhà hàng nào dùng) |

- **BR1-1 [U]:** THE hệ thống SHALL lưu mật khẩu bằng bcrypt và yêu cầu mật khẩu dài **8–72 ký tự**, có cả chữ và số.
- **BR1-2 [E]:** WHEN chủ nhà hàng đăng ký, THE hệ thống SHALL tạo tài khoản OWNER chưa xác thực và gửi OTP **6 chữ số** tới email.
- **BR1-3 [U]:** THE OTP SHALL hết hạn sau **10 phút**.
- **BR1-4 [X]:** IF OTP bị nhập sai **5 lần**, THEN THE hệ thống SHALL huỷ OTP đó và trả `OTP_TOO_MANY_ATTEMPTS`; OTP hết hạn trả `OTP_EXPIRED`; OTP sai trả `INVALID_OTP`.
- **BR1-5 [X]:** IF người dùng xin gửi lại OTP trong vòng **60 giây** kể từ lần gửi trước, hoặc quá **5 lần trong 1 giờ** cho cùng email, THEN THE hệ thống SHALL từ chối với mã 429.
- **BR1-6 [X]:** IF email chưa xác thực, THEN THE hệ thống SHALL từ chối đăng nhập với `ACCOUNT_NOT_VERIFIED`.
- **BR1-7 [X]:** IF tài khoản bị khoá bởi ADMIN, THEN THE hệ thống SHALL từ chối đăng nhập với `ACCOUNT_BANNED`.
- **BR1-8 [X]:** IF nhập sai mật khẩu **5 lần liên tiếp**, THEN THE hệ thống SHALL khoá tạm tài khoản **15 phút** và trả `ACCOUNT_TEMPORARILY_LOCKED` (429). Mỗi lần sai trước đó trả `INVALID_CREDENTIALS` kèm số lần còn lại.
- **BR1-9 [E]:** WHEN ADMIN bấm mở khoá, THE hệ thống SHALL xoá khoá tạm ngay.
- **BR1-10 [S]:** WHILE `isFirstLogin = true` (tài khoản do chủ tạo cho nhân viên), THE admin-fe SHALL bắt đổi mật khẩu trước khi dùng các trang khác.
- **BR1-11 [E]:** WHEN người dùng đổi mật khẩu, đặt lại mật khẩu, đăng xuất, hoặc bị ADMIN khoá, THE hệ thống SHALL thu hồi mọi token đã cấp trước đó (`tokensValidAfter`).
- **BR1-12 [X]:** IF đăng ký bằng email đã có tài khoản đã xác thực, THEN THE hệ thống SHALL trả `EMAIL_EXISTS` (409).
- **BR1-13 [X]:** IF yêu cầu quên mật khẩu cho email không tồn tại hoặc bị khoá, THEN THE hệ thống SHALL vẫn trả thành công và không gửi OTP (không lộ email nào có tài khoản).
- **BR1-14 [X]:** IF gửi email qua SMTP lỗi, THEN THE hệ thống SHALL trả `EMAIL_SEND_FAILED` (503).
- **BR1-15 [O]:** WHERE không cấu hình `MAIL_HOST`, THE hệ thống SHALL ghi OTP ra log thay vì gửi email (chỉ dùng khi dev).

### 9.2 WF2: Nhà hàng, chi nhánh, nhân sự, bàn

| Method | Đường dẫn | Quyền | Chức năng |
|---|---|---|---|
| POST / GET / PUT | `/api/restaurants/`, `/owned` | O | Tạo / xem / sửa nhà hàng của mình |
| GET / PUT | `/api/restaurants/bank-account` | O | Tài khoản ngân hàng mặc định (dùng cho WF5) |
| GET | `/api/branches/` | O, M | Danh sách chi nhánh (Manager: chi nhánh được gán) |
| POST | `/api/branches/` | O | Tạo chi nhánh (trong giới hạn gói) |
| GET / PUT | `/api/branches/{id}` | O, M | Xem / sửa chi nhánh (chỉ O sửa ngân hàng) |
| DELETE | `/api/branches/{id}` | O | Xoá mềm |
| PUT | `/api/branches/{id}/status` | O | Bật / tắt chi nhánh |
| GET / PUT / DELETE | `/api/branches/{branchId}/bank-account` | O (GET: O, M) | Ngân hàng riêng của chi nhánh |
| POST | `/api/branches/managers` | O | Thêm Manager |
| GET/POST/PUT/PATCH/DELETE | `/api/branches/{branchId}/staff/**` | O, M | Nhân sự chi nhánh (Staff, KDS), gán / gỡ, khoá |
| PUT | `/api/branches/{branchId}/manager` | O | Đổi Manager của chi nhánh |
| GET / POST / PUT | `/api/rooms/**` | O, M (GET: + S) | Phòng: tạo, đổi tên, bật/tắt |
| GET / PUT | `/api/tables/**` (xem, giữ/nhả, bật/tắt một bàn, ưu tiên) | O, M, S | Vận hành bàn |
| POST / PUT | `/api/tables/` (tạo), `/{id}` (sửa), `/change-room`, `/bulk-deactive` | O, M | Quản lý bàn |
| GET | `/api/branches/{branchId}/table-status`, `/{tableId}` | O, M, S, K | Ảnh chụp trạng thái bàn |

- **BR2-1 [U]:** THE hệ thống SHALL cho mỗi OWNER đúng **một** nhà hàng.
- **BR2-2 [X]:** IF tạo chi nhánh vượt số chi nhánh của gói, hoặc gói đã hết hạn, THEN THE hệ thống SHALL từ chối. Chi nhánh đang tắt hay đã xoá mềm **vẫn tính** vào hạn mức.
- **BR2-3 [X]:** IF tên chi nhánh trùng một chi nhánh khác của cùng nhà hàng (kể cả đã xoá mềm), THEN THE hệ thống SHALL từ chối.
- **BR2-4 [U]:** THE hệ thống SHALL cho một Manager quản lý nhiều chi nhánh; Staff và KDS gán vào chi nhánh cụ thể.
- **BR2-5 [X]:** IF Manager cố tạo Manager khác, nâng quyền một tài khoản, hoặc tự khoá chính mình, THEN THE hệ thống SHALL từ chối.
- **BR2-6 [X]:** IF chuyển bàn sang phòng khác chi nhánh hoặc phòng đang tắt, THEN THE hệ thống SHALL từ chối toàn bộ yêu cầu và không đổi bàn nào.
- **BR2-7 [X]:** IF nhả bàn khi bàn còn món chưa xong, THEN THE hệ thống SHALL từ chối.
- **BR2-8 [U]:** THE QR bàn SHALL chứa link `VITE_CUSTOMER_BASE_URL/?restaurantId=…&branchId=…&roomId=…&tableId=…`.
- **BR2-9 [E]:** WHEN trạng thái bàn đổi, THE hệ thống SHALL phát sự kiện STOMP kèm `version` (mục 10.2), chỉ sau khi đã ghi DB thành công.
- **BR2-10 [X]:** IF hai khách quét QR cùng một bàn trống cùng lúc, THEN THE hệ thống SHALL chỉ mở **một** phiên bàn và phát **một** sự kiện `TABLE_OCCUPIED` (INV-1).

### 9.3 WF3: Thực đơn và báo cáo món

| Method | Đường dẫn | Quyền | Chức năng |
|---|---|---|---|
| GET | `/api/categories` | O, M, S, K | Danh mục |
| POST / PUT / DELETE | `/api/categories/**` (+ `/activate`, `/deactivate`) | O | Quản lý danh mục |
| GET | `/api/default-menu-items`, `/{id}` | O, M, K | Món gốc |
| POST / PUT / DELETE | `/api/default-menu-items/**` (+ `/activate`, `/deactivate`) | O | Quản lý món gốc (xoá mềm) |
| GET | `/api/branches/{branchId}/menu` | O, M, S, K | Menu chi nhánh: giá hiệu lực, trạng thái hết món |
| PUT / DELETE | `/api/branches/{branchId}/menu/{id}/price` | O, M | Đặt / bỏ giá riêng chi nhánh |
| PUT | `/api/branches/{branchId}/menu/{id}/hidden` | O, M, K | Ẩn / hiện món tại chi nhánh |
| PUT | `/api/branches/{branchId}/menu/{id}/sold-out` | O, M, K | Báo hết món trong ngày (phát `menuItem:soldOut`) |
| GET | `/api/branches/{branchId}/menu/top-items`, `/api/menu/top-items` | O, M | Món bán chạy |

- **BR3-1 [U]:** THE giá hiệu lực của món tại chi nhánh SHALL là giá riêng chi nhánh nếu có (> 0), ngược lại là giá gốc.
- **BR3-2 [U]:** THE menu cho khách SHALL chỉ gồm món đang bật, không bị ẩn ở chi nhánh, thuộc danh mục đang bật.
- **BR3-3 [X]:** IF giá món gốc hoặc giá riêng ≤ 0, THEN THE hệ thống SHALL từ chối.
- **BR3-4 [X]:** IF tạo món trùng tên với món khác của cùng nhà hàng, THEN THE hệ thống SHALL từ chối.
- **BR3-5 [X]:** IF xoá danh mục còn món, THEN THE hệ thống SHALL từ chối.
- **BR3-6 [E]:** WHEN Owner, Manager hoặc KDS báo hết / còn món, THE hệ thống SHALL phát `menuItem:soldOut` tới nhân viên chi nhánh, Owner và mọi phiên bàn đang mở của chi nhánh.
- **BR3-7 [S]:** WHILE món đang hết trong ngày kinh doanh, THE hệ thống SHALL vẫn hiện món cho khách nhưng không cho thêm vào giỏ hay đặt.
- **BR3-8 [X]:** IF khách thêm hoặc đặt món đang hết, THEN THE hệ thống SHALL trả `MENU_ITEM_SOLD_OUT`.
- **BR3-9 [E]:** WHEN khách đặt món, THE hệ thống SHALL chụp lại tên, giá hiệu lực và thuế suất vào món trong đơn (INV-3).
- **BR3-10 [U]:** THE báo cáo món bán chạy SHALL xếp theo số lượng giảm dần và bỏ qua món đã huỷ.
- **BR3-11 [X]:** IF khoảng ngày báo cáo sai định dạng hoặc ngày bắt đầu sau ngày kết thúc, THEN THE hệ thống SHALL trả 400.

### 9.4 WF4: Gọi món và bếp

**Phía khách (`guestToken`, trừ API vào bàn):**

| Method | Đường dẫn | Chức năng |
|---|---|---|
| POST | `/api/customer/auth/{restaurantId}/{branchId}/{tableId}` | Khách nhập tên (`{ "name" }`, tối đa 50 ký tự), nhận `guestToken`; mở phiên nếu bàn chưa có |
| GET | `/api/customer/restaurants/{restaurantId}/{branchId}` | Thông tin nhà hàng, chi nhánh |
| GET | `/api/customer/tables/{branchId}` | Danh sách bàn theo phòng |
| GET | `/api/customer/menu/{restaurantId}/{branchId}` | Menu cho khách (BR3-1, BR3-2) |
| GET / DELETE | `/api/customer/cart` | Xem / xoá giỏ chung |
| POST | `/api/customer/cart/items` | Thêm món vào giỏ chung |
| PUT | `/api/customer/cart/items/{menuItemId}` | Đặt số lượng (0 = bỏ) |
| POST | `/api/customer/orders/{restaurantId}/{branchId}` | Đặt đơn: `{ tableId, note, orderItems: [{ menuItemId, quantity≥1, note, createdBy }] }` |
| GET | `/api/customer/orders/{tableId}` | Các đơn của phiên hiện tại |
| PUT | `/api/customer/orders/{orderId}` | Sửa món chưa nấu: `{ orderItems: [{ orderItemId, quantity≥0, note, updatedBy }] }` |
| DELETE | `/api/customer/orders/orderItem/{orderItemId}` | Xoá món chưa nấu |
| POST | `/api/customer/call-staff` | Gọi nhân viên: `{ requestType, note }` |

**Phía nhân viên (`/api/branches/{branchId}`):**

| Method | Đường dẫn | Quyền | Chức năng |
|---|---|---|---|
| GET | `/orders/active` | O, M, S | Đơn chưa thanh toán của chi nhánh |
| PUT | `/orders/{orderId}/confirm` | O, M, S | Duyệt: mọi món `pending` → `confirmed` |
| PUT | `/orders/items/{itemId}` | O, M, S | Sửa số lượng / ghi chú món chưa nấu |
| PUT | `/orders/items/{itemId}/cancel` | O, M, S | Huỷ món chưa nấu |
| GET | `/orders?date=yyyy-MM-dd` | O, M, S | Lịch sử đơn theo ngày (mặc định hôm nay) |
| GET | `/kitchen/items` | O, M, S, K | Hàng đợi bếp: món `confirmed`/`cooking`/`ready`, đặt trước lên trước |
| PUT | `/kitchen/items/{itemId}/status` | O, M, S, K | `{ "status": "cooking" \| "ready" \| "served" }` |

- **BR4-1 [E]:** WHEN khách nhập tên ở bàn chưa có phiên mở, THE hệ thống SHALL mở phiên bàn mới và cấp `guestToken` hạn **12 giờ**; nếu bàn đã có phiên mở thì cho khách vào phiên đó.
- **BR4-2 [X]:** IF bàn, chi nhánh hoặc nhà hàng đang tắt, hoặc bàn không thuộc chi nhánh trong link, THEN THE hệ thống SHALL từ chối khách vào bàn.
- **BR4-3 [U]:** THE giỏ hàng SHALL dùng chung cho mọi khách cùng phiên bàn.
- **BR4-4 [E]:** WHEN giỏ chung thay đổi, THE hệ thống SHALL phát `cart:updated` tới mọi khách cùng phiên.
- **BR4-5 [X]:** IF hai khách sửa giỏ cùng lúc và bản giỏ đã cũ, THEN THE hệ thống SHALL trả `CART_CONFLICT` (409) thay vì ghi đè.
- **BR4-6 [U]:** THE trạng thái món SHALL đi đúng thứ tự `pending → confirmed → cooking → ready → served`, mỗi lần **một bước** (mục 11.1).
- **BR4-7 [X]:** IF yêu cầu đổi trạng thái món nhảy cóc hoặc lùi bước, THEN THE hệ thống SHALL từ chối.
- **BR4-8 [S]:** WHILE món ở `pending` hoặc `confirmed`, THE hệ thống SHALL cho khách và nhân viên sửa số lượng, ghi chú, hoặc huỷ món (luật chung `OrderItem.requireEditable()`).
- **BR4-9 [X]:** IF sửa hoặc huỷ món đã `cooking`, `ready` hoặc `served`, THEN THE hệ thống SHALL trả `NOT_ALLOW_UPDATE`.
- **BR4-10 [U]:** THE món `cancelled` SHALL vẫn nằm trong đơn để tra cứu nhưng không tính tiền (INV-4).
- **BR4-11 [X]:** IF phiên bàn đã thanh toán, THEN THE hệ thống SHALL từ chối mọi thao tác thêm, sửa, xoá món với `NOT_ALLOW_UPDATE` hoặc `ORDER_PAID`.
- **BR4-12 [E]:** WHEN nhân viên duyệt đơn, THE hệ thống SHALL chuyển mọi món `pending` của đơn sang `confirmed` và phát `order:confirm`.
- **BR4-13 [U]:** THE hàng đợi bếp SHALL gồm món `confirmed`, `cooking`, `ready` của chi nhánh, món đặt trước đứng trước.
- **BR4-14 [U]:** THE hệ thống SHALL phát mọi sự kiện đơn hàng qua **một chỗ duy nhất** là `OrderEvents.send` (mục 10.1).
- **BR4-15 [X]:** IF một phiên gọi nhân viên lần nữa trong vòng **60 giây**, THEN THE hệ thống SHALL từ chối (429). Loại yêu cầu hợp lệ: `WET_TISSUES`, `REFILL_WATER`, `GENERAL_ASSISTANCE`, `CASH_PAYMENT`.
- **BR4-16 [E]:** WHEN khách gọi nhân viên, THE hệ thống SHALL tạo thông báo và phát `staff:call` tới Staff của chi nhánh và Owner.
- **BR4-17 [X]:** IF khách dùng `guestToken` của phiên khác hoặc đã hết hạn, THEN THE hệ thống SHALL trả 401 và không trả dữ liệu đơn.

### 9.5 WF5: Thanh toán và doanh thu

| Method | Đường dẫn | Quyền | Chức năng |
|---|---|---|---|
| GET | `/api/customer/bill` | G | Hoá đơn tạm tính của phiên |
| POST | `/api/customer/payment/pay-online` | G | Tạo yêu cầu chuyển khoản, trả `payment`, `bankAccount`, `qrUrl` (VietQR) |
| GET | `/api/customer/checkout/{paymentId}` | G | Trạng thái thanh toán: `{ paymentSuccess, amount, lastFailure }` |
| GET | `/api/payments/context` | O, M, S | Chi nhánh người dùng được thao tác |
| GET | `/api/payments/branches/{branchId}/tables`, `/tables/{tableId}/sessions` | O, M, S | Chọn bàn, phiên (gồm phiên vừa đóng để in lại) |
| GET | `/api/payments/sessions/{sessionId}/invoice` | O, M, S | Hoá đơn của phiên |
| POST | `/api/payments/sessions/{sessionId}/cash` | O, M, S | Thu tiền mặt: `{ received, expectedTotal }` |
| POST | `/api/payments/sessions/{sessionId}/qr` | O, M, S | Tạo VietQR cho bàn |
| GET | `/api/payments/sessions/{sessionId}/transfers` | O, M, S | Các yêu cầu chuyển khoản của phiên |
| POST | `/api/payments/{paymentId}/confirm` | O, M, S | Xác nhận chuyển khoản thủ công: `{ amount, bankReference }` |
| GET | `/api/payments/reports?from=yyyy-MM-dd&to=yyyy-MM-dd&branchId=` | O, M | Báo cáo doanh thu (Manager: chỉ chi nhánh được gán) |
| POST | `/api/payments/casso/webhook` | — (ký HMAC) | Casso báo giao dịch (chỉ khi `WF5_CASSO_ENABLED=true`) |

- **BR5-1 [X]:** IF còn món chưa huỷ chưa ở `ready` hoặc `served`, THEN THE hệ thống SHALL từ chối thanh toán với `BILL_NOT_READY`.
- **BR5-2 [X]:** IF số tiền gửi lên (`expectedTotal`) khác tổng hoá đơn hiện tại, THEN THE hệ thống SHALL trả `BILL_CHANGED` để người dùng tải lại hoá đơn.
- **BR5-3 [E]:** WHEN thu tiền mặt với `received ≥ total`, THE hệ thống SHALL ghi payment thành công với `change = received − total`.
- **BR5-4 [X]:** IF `received < total`, THEN THE hệ thống SHALL trả `INSUFFICIENT_CASH` và không ghi payment.
- **BR5-5 [X]:** IF phiên đã có payment thành công, THEN THE hệ thống SHALL từ chối mọi yêu cầu thanh toán mới với `SESSION_ALREADY_PAID`; gửi lại cùng yêu cầu thì trả lại kết quả cũ, không tạo payment thứ hai (INV-2).
- **BR5-6 [U]:** THE tài khoản nhận tiền SHALL là ngân hàng riêng của chi nhánh nếu có, ngược lại là ngân hàng mặc định của nhà hàng; mỗi yêu cầu chụp lại tài khoản nhận tại thời điểm tạo.
- **BR5-7 [X]:** IF chưa có tài khoản nhận tiền nào, THEN THE hệ thống SHALL trả `BANK_NOT_CONFIGURED` (409).
- **BR5-8 [U]:** THE nội dung chuyển khoản SHALL có dạng `DA` + 10 ký tự hex viết hoa, dùng để đối soát.
- **BR5-9 [X]:** IF nhân viên xác nhận chuyển khoản với số tiền khác hoá đơn, THEN THE hệ thống SHALL trả `AMOUNT_MISMATCH`, lưu lý do vào `lastFailure` và không đóng phiên.
- **BR5-10 [O]:** WHERE `WF5_CASSO_ENABLED=true`, THE hệ thống SHALL nhận webhook Casso và tự xác nhận giao dịch khớp số tài khoản, số tiền và nội dung.
- **BR5-11 [X]:** IF chữ ký `X-Casso-Signature` (HMAC-SHA512) sai, bị sửa, hoặc lệch quá **10 phút**, THEN THE hệ thống SHALL trả `INVALID_CASSO_SIGNATURE` và bỏ qua giao dịch.
- **BR5-12 [E]:** WHEN thanh toán thành công, THE hệ thống SHALL (1) đánh dấu các đơn đã thanh toán, (2) đóng phiên bàn và đưa bàn về `AVAILABLE`, (3) phát `order:paid`.
- **BR5-13 [X]:** IF khách đọc trạng thái payment của phiên khác, THEN THE hệ thống SHALL từ chối.
- **BR5-14 [U]:** THE báo cáo doanh thu SHALL chỉ tính payment thành công, tách tiền mặt / chuyển khoản; Manager chỉ thấy chi nhánh được gán.
- **BR5-15 [U]:** THE màn Thanh Toán SHALL in được hoá đơn khổ **80 mm**, kể cả của phiên vừa đóng.
- **BR5-16 [U]:** THE khoá Casso SHALL được lưu mã hoá AES-256 bằng `CASSO_MASTER_KEY` và không bao giờ trả về qua API.

---

## 10. Hợp đồng realtime

### 10.1 Socket.IO (`/socket.io/`, chung cổng 3800)

Kết nối gửi token trong `auth: { token }`: access token với nhân viên, `guestToken` với khách. Backend tự xếp kết nối vào các phòng:

| Phòng | Ai vào |
|---|---|
| `user:{userId}` | Từng tài khoản nhân viên |
| `branch:{ROLE}:{branchId}` | Staff, KDS, Manager của chi nhánh |
| `restaurant:OWNER:{restaurantId}` | Chủ nhà hàng |
| `session:{sessionId}` | Mọi khách cùng phiên bàn |

| Sự kiện | Khi nào | Gửi tới | Payload chính |
|---|---|---|---|
| `cart:updated` | Giỏ chung thay đổi | `session` | Giỏ mới |
| `order:create` | Khách đặt đơn | Staff, KDS, Manager của chi nhánh + Owner + `session` | `tableId`, `orderId` |
| `order:update` | Sửa món (khách hoặc nhân viên) | Như trên | `tableId`, `orderId`, `orderItemId` |
| `order-item:deleted` | Khách xoá món | Như trên | `tableId`, `orderId`, `orderItemId` |
| `order:confirm` | Nhân viên duyệt đơn | Như trên | `tableId`, `orderId` |
| `order:cancel` | Nhân viên huỷ món | Như trên | `tableId`, `orderId`, `orderItemId`, `status` |
| `order:status` | Bếp đổi trạng thái / mang ra | Như trên | `tableId`, `orderId`, `orderItemId`, `status` |
| `order:paid` | Có kết quả thanh toán | Staff, KDS, Manager của chi nhánh + Owner + `session` | `sessionId`, `tableId`, `isSuccess`, `amount`, `message` |
| `menuItem:soldOut` | Báo hết / còn món, ẩn / hiện món | Staff, KDS, Manager của chi nhánh + Owner + mọi phiên bàn đang mở của chi nhánh | `defaultMenuItemId`, `name`, `isSoldOut` hoặc `hidden` |
| `staff:call` | Khách gọi nhân viên | Staff của chi nhánh + Owner | Bàn, loại yêu cầu, ghi chú |

- **BR6-1 [X]:** IF kết nối socket không có token hợp lệ, THEN THE backend SHALL không cho vào phòng nào.
- **BR6-2 [U]:** THE frontend SHALL coi sự kiện là **tín hiệu tải lại** dữ liệu qua REST, không dựa hoàn toàn vào payload.
- **BR6-3 [E]:** WHEN có `order:confirm`, THE màn bếp SHALL kêu chuông. WHEN món chuyển `ready`, THE màn nhân viên SHALL kêu chuông.

### 10.2 STOMP trạng thái bàn (WF2)

- Endpoint: `/ws/table-status`. Kênh: `/topic/branches/{branchId}/table-status`.
- Sự kiện: `TABLE_OCCUPIED`, `TABLE_AVAILABLE`, `TABLE_DISABLED`… kèm `version` để bỏ qua bản cũ. Chi tiết xem `docs/REALTIME_TABLE_STATUS_API.md`.
- **BR6-4 [X]:** IF người đăng ký kênh không thuộc chi nhánh đó, dùng ký tự đại diện, hoặc token hết hạn, THEN THE backend SHALL từ chối đăng ký.

---

## 11. Máy trạng thái

### 11.1 Món trong đơn (WF4)

```
pending ──(nhân viên duyệt)──> confirmed ──(bếp nấu)──> cooking ──(nấu xong)──> ready ──(mang ra)──> served
   └──────────────(huỷ, chỉ khi pending/confirmed)──────────────> cancelled
```

Chuyển hợp lệ: chỉ các mũi tên trên. Mọi chuyển khác bị từ chối (BR4-7).

### 11.2 Bàn (WF2), xét theo thứ tự ưu tiên

| Trạng thái | Điều kiện |
|---|---|
| `DISABLED` | Bàn bị xoá hoặc tắt, hoặc phòng hoặc chi nhánh tắt |
| `OCCUPIED` | Có phiên bàn đang mở |
| `UNAVAILABLE` | Bàn được đánh dấu không sẵn sàng |
| `AVAILABLE` | Còn lại |

### 11.3 Phiên bàn

`(chưa có)` → **mở** khi khách đầu tiên vào bàn, hoặc nhân viên giữ bàn → **đóng** (`endedAt`) khi thanh toán thành công, hoặc nhân viên nhả bàn mà không còn món dở.

### 11.4 Thanh toán (WF5)

`yêu cầu online (chờ)` → `thành công` khi nhân viên xác nhận khớp tiền hoặc Casso báo khớp. Tiền mặt tạo thẳng giao dịch `thành công`. Phiên đã có giao dịch thành công thì mọi yêu cầu mới bị từ chối (BR5-5).

---

## 12. Yêu cầu phi chức năng

| Mã | Yêu cầu | Cách kiểm |
|---|---|---|
| NFR-1 Bảo mật | Mật khẩu bcrypt (BR1-1). Không commit mật khẩu, khoá, chuỗi kết nối DB; `.env*` nằm trong `.gitignore`. Khoá Casso mã hoá AES-256 (BR5-16) | Review PR, `git log` không có secret |
| NFR-2 Cách ly | Mọi truy vấn lọc theo nhà hàng / chi nhánh (BR0-5, BR0-6) | `TenantIsolationIntegrationTest` |
| NFR-3 Realtime | Thay đổi đơn hiện ở màn liên quan **không cần F5**, trễ dưới **2 giây** trong mạng LAN | Chạy tay AC-DEMO bước 5–7 |
| NFR-4 Nhất quán | Đặt/sửa đơn và thu tiền trên cùng phiên không chạy chồng nhau (`SessionMutationLock`); thanh toán trùng bị chặn bằng index duy nhất | `PaymentLifecycleServiceTest` |
| NFR-5 Giao diện khách | Dùng tốt trên màn hình rộng **375 px** trở lên; có tiếng Việt và tiếng Anh | Chạy tay trên điện thoại |
| NFR-6 Tần suất | OTP: 60 giây / 5 lần mỗi giờ. Đăng nhập sai: 5 lần thì khoá 15 phút. Gọi nhân viên: 60 giây | BR1-5, BR1-8, BR4-15 |
| NFR-7 Khả dụng | Backend khởi động được trước MongoDB và tự kết nối lại khi DB lên | `MongoRecoveryTest` |
| NFR-8 Kiến trúc | Controller không gọi thẳng repository; service không phụ thuộc controller | `MenuArchitectureLayeringTest` (WF3), xem `CONSTITUTION.md` ARCH-01 |

---

## 13. Tiêu chí nghiệm thu (Given–When–Then)

Mỗi tiêu chí ghi luật nó kiểm. Tiêu chí có dấu ✋ kiểm bằng tay; còn lại có test tự động (mục 14).

### WF1
- **AC1-1** (BR1-6): **Given** tài khoản OWNER chưa nhập OTP, **When** đăng nhập đúng mật khẩu, **Then** nhận 403 `ACCOUNT_NOT_VERIFIED`.
- **AC1-2** (BR1-8): **Given** tài khoản đã xác thực, **When** nhập sai mật khẩu 5 lần liên tiếp, **Then** lần thứ 5 nhận 429 `ACCOUNT_TEMPORARILY_LOCKED`, và đăng nhập đúng trong 15 phút sau vẫn bị từ chối.
- **AC1-3** (BR1-4): **Given** OTP vừa gửi, **When** nhập sai 5 lần rồi nhập đúng, **Then** lần sai thứ 5 nhận `OTP_TOO_MANY_ATTEMPTS` và lần nhập đúng sau đó vẫn bị từ chối (phải xin mã mới).
- **AC1-4** (BR1-11): **Given** người dùng đang đăng nhập ở hai máy, **When** đổi mật khẩu ở máy A, **Then** token cũ ở máy B nhận 401.
- **AC1-5** (BR1-13): **Given** email không có tài khoản, **When** gọi quên mật khẩu, **Then** nhận 200 và không có email nào được gửi.

### WF2
- **AC2-1** (BR2-2): **Given** gói cho 2 chi nhánh và đã có 2 (1 đang tắt), **When** tạo chi nhánh thứ 3, **Then** bị từ chối.
- **AC2-2** (BR2-7): **Given** bàn có món `cooking`, **When** nhân viên nhả bàn, **Then** bị từ chối và bàn vẫn `OCCUPIED`.
- **AC2-3** (BR2-10): **Given** bàn trống, **When** hai khách quét QR cùng lúc, **Then** chỉ có một phiên bàn và một sự kiện `TABLE_OCCUPIED`.
- **AC2-4** (BR0-6): **Given** OWNER A và chi nhánh của OWNER B, **When** A gọi API xem chi nhánh của B, **Then** nhận 404.

### WF3
- **AC3-1** (BR3-1): **Given** món gốc 50.000đ và giá riêng chi nhánh 45.000đ, **When** khách xem menu chi nhánh đó, **Then** thấy 45.000đ.
- **AC3-2** (BR3-6, BR3-8): **Given** khách đang mở menu, **When** KDS báo hết món X, **Then** màn khách cập nhật không cần F5, và thêm X vào giỏ nhận `MENU_ITEM_SOLD_OUT`.
- **AC3-3** (BR3-10): **Given** món A bán 5 (huỷ 2), món B bán 4, **When** xem món bán chạy, **Then** B đứng trên A (A tính 3).

### WF4
- **AC4-1** (BR4-4) ✋: **Given** hai điện thoại cùng bàn, **When** máy 1 thêm món, **Then** giỏ máy 2 cập nhật trong 2 giây.
- **AC4-2** (BR4-6, BR4-7): **Given** món `confirmed`, **When** bếp đặt thẳng `ready`, **Then** bị từ chối; đặt `cooking` thì được.
- **AC4-3** (BR4-9): **Given** món `cooking`, **When** khách sửa số lượng, **Then** nhận `NOT_ALLOW_UPDATE`.
- **AC4-4** (BR4-10, INV-4): **Given** đơn 2 món 100.000đ và 50.000đ, thuế 10%, **When** huỷ món 50.000đ, **Then** tổng đơn là 110.000đ.
- **AC4-5** (BR4-11): **Given** phiên đã thanh toán, **When** khách đặt thêm món, **Then** bị từ chối.
- **AC4-6** (BR4-15): **Given** khách vừa gọi nhân viên, **When** gọi lần nữa sau 30 giây, **Then** nhận 429.

### WF5
- **AC5-1** (BR5-1): **Given** còn một món `cooking`, **When** thu tiền, **Then** nhận `BILL_NOT_READY`.
- **AC5-2** (BR5-3): **Given** hoá đơn 185.000đ, **When** thu tiền mặt 200.000đ, **Then** payment thành công, tiền thừa 15.000đ, bàn về `AVAILABLE`, mọi màn nhận `order:paid`.
- **AC5-3** (BR5-2, BR5-4): **Given** hoá đơn 185.000đ, **When** thu 150.000đ, **Then** nhận `INSUFFICIENT_CASH`; **When** gửi `expectedTotal` 180.000đ, **Then** nhận `BILL_CHANGED`.
- **AC5-4** (BR5-5): **Given** phiên đã thanh toán, **When** gửi lại cùng yêu cầu thanh toán, **Then** không có payment thứ hai.
- **AC5-5** (BR5-6, BR5-7): **Given** chi nhánh có ngân hàng riêng, **When** tạo VietQR, **Then** QR dùng tài khoản chi nhánh với đúng số tiền hoá đơn; **Given** không có ngân hàng nào, **Then** nhận `BANK_NOT_CONFIGURED`.
- **AC5-6** (BR5-9): **Given** yêu cầu chuyển khoản 185.000đ, **When** nhân viên xác nhận 180.000đ, **Then** nhận `AMOUNT_MISMATCH` và phiên vẫn mở.
- **AC5-7** (BR5-11): **Given** webhook Casso, **When** chữ ký bị sửa hoặc quá 10 phút, **Then** bị từ chối.

### AC-DEMO: kịch bản toàn luồng ✋

| # | Bước | Kết quả mong đợi |
|---|---|---|
| 1 | Owner đăng ký, nhập OTP, đăng nhập | Vào Dashboard |
| 2 | Owner tạo nhà hàng, chi nhánh, phòng, bàn; khai báo ngân hàng mặc định | Bàn hiện ở Sơ đồ bàn, trạng thái `AVAILABLE` |
| 3 | Owner tạo danh mục, món; tạo tài khoản Staff, KDS | Staff, KDS đăng nhập, đổi mật khẩu lần đầu |
| 4 | Khách quét QR, nhập tên, thêm món vào giỏ (2 điện thoại cùng bàn) | Giỏ đồng bộ hai máy; bàn chuyển `OCCUPIED` |
| 5 | Khách đặt đơn | Màn Đơn theo bàn của Staff hiện đơn trong 2 giây |
| 6 | Staff duyệt | Màn bếp có món, có chuông |
| 7 | Bếp: Bắt đầu nấu → Nấu xong; Staff: Đã mang ra | Trạng thái món bên khách tự đổi; Staff nghe chuông khi `ready` |
| 8 | Khách thử sửa món đang nấu | Bị từ chối (BR4-9) |
| 9 | Khách thanh toán VietQR hoặc Staff thu tiền mặt | Hoá đơn khớp; xác nhận xong khách thấy "đã thanh toán"; bàn về `AVAILABLE` |
| 10 | Staff in hoá đơn; Owner xem doanh thu, món bán chạy | Số liệu khớp đơn vừa thanh toán |

---

## 14. Ma trận truy vết (yêu cầu → test)

Đường dẫn test tính từ `src/test/java/com/dineaura/`. **CHƯA CÓ TEST** là khoảng trống cần bổ sung (mục 14.1).

| Yêu cầu | Test tự động |
|---|---|
| BR0-2 | `common/GlobalExceptionHandlerTest#returnsServiceUnavailableWithoutLeakingDriverDetails` |
| BR0-4 | `menu/Wf3MenuApiIntegrationTest#allWf3ControllersDeclarePreAuthorizeGuards` (chỉ WF3) |
| BR0-5, BR0-6 | `common/tenant/TenantIsolationIntegrationTest` (10 test), `common/tenant/TenantResolverTest` |
| BR0-7, BR0-8 | `admin-fe/tests/roleAccess.test.mjs` |
| BR1-1 | `user/UserServiceTest#createOperationalAccountRequiresValidPasswordAndHashesWithBcrypt` |
| BR1-2, BR1-6 | `restaurant/RestaurantIntegrationTest#signupLoginAndCreateWithDefaultsAndTrustedOwner` (luồng thành công) |
| BR1-3, BR1-4, BR1-5 | **CHƯA CÓ TEST** |
| BR1-7, BR1-8, BR1-9 | **CHƯA CÓ TEST** |
| BR1-10 | `branch/BranchStaffIntegrationTest#createManagerStaffKdsValidationsAndWf1Login` |
| BR1-11, BR1-12, BR1-13, BR1-14 | **CHƯA CÓ TEST** |
| BR2-1 | `restaurant/RestaurantIntegrationTest#duplicateSlugAndConcurrentOnboardingKeepOneRestaurantPerOwner` |
| BR2-2 | `branch/BranchIntegrationTest#ownerCreatesInVerifiedTenantAndQuotaUsesRealCount`, `#rejectsMissingExpiredAndUnentitledSubscriptionsAndLockedRestaurants`, `#simultaneousCreatesAcrossInstancesCannotOverrunPlan` |
| BR2-3 | `branch/BranchIntegrationTest#softDeletedBranchStillReservesItsNameForCreateAndRename`, `branch/BranchServiceTest` |
| BR2-4 | `branch/BranchIntegrationTest#assignmentIsAtomicAndOneManagerCanBeAssignedToMultipleBranches` |
| BR2-5 | `branch/BranchStaffServiceTest#managerCannotCreateManagerAndInvalidRolesAreRejected`, `#updateBlocksPrivilegeEscalationAndAllowsStaffToKdsChange`, `#updateStatusBlocksSelfLockAdminBannedAndConflictingPayload` |
| BR2-6 | `table/RoomTableIntegrationTest#movesBulkWithinOneBranchAndLeavesDataIntactAfterInvalidRequests` |
| BR2-7 | `table/RoomTableIntegrationTest#handlesAvailabilitySessionsAndProtectsTablesWithActiveOrderItems`, `table/TableStatusServiceTest#blocksPaymentReleaseWhenActiveOrderItemsRemainWithoutEmittingEvent` |
| BR2-8 | **CHƯA CÓ TEST** ✋ |
| BR2-9 | `table/TableStatusServiceTest#opensGuestSessionSynchronizesTableAndPublishesOccupiedEventAfterCommit`, `#doesNotEmitEventWhenDatabaseUpdateFails` |
| BR2-10 | `table/TableStatusRealtimeIntegrationTest#concurrentQrScansCreateOnlyOneOpenGuestSessionAndEmitOneOccupiedEvent` |
| BR3-1, BR3-2 | `menu/MenuAvailabilityServiceTest#customerViewHidesHiddenItemsAndInactiveCategoriesAndAppliesCustomPrice_BR15_BR16`, `menu/BranchMenuItemServiceTest#updateCustomPriceAndResetToDefaultPrice_BM02` |
| BR3-3 | `menu/DefaultMenuItemServiceTest#createRejectsZeroOrNegativePrice_BR17`, `menu/Wf3MenuApiIntegrationTest#branchMenuRejectsInvalidPriceAndSoldOutReturns200` |
| BR3-4 | `menu/DefaultMenuItemServiceTest#createRejectsDuplicateDishName_R002a` |
| BR3-5 | `menu/CategoryServiceTest#deleteBlockedWhenCategoryHasItems` |
| BR3-6 | `menu/BranchMenuItemServiceTest#soldOutAllowsKdsUserAndEmitsRealtimeToKdsStaffManagerOwnerAndOpenSessions_KDS03` |
| BR3-7, BR3-8 | **CHƯA CÓ TEST** (chặn đặt món hết) |
| BR3-9 | `order/OrderRulesTest#orderTotalSkipsCancelledItemsAndAddsTax` (tính từ ảnh chụp giá) |
| BR3-10, BR3-11 | `menu/MenuAnalyticsServiceTest` (3 test) |
| BR4-1, BR4-2 | **CHƯA CÓ TEST** (khách vào bàn) |
| BR4-3, BR4-4, BR4-5 | **CHƯA CÓ TEST** (giỏ chung) |
| BR4-6, BR4-7 | `order/OrderRulesTest#itemMovesForwardOneStepAtATime`, `#itemCannotSkipStepsOrGoBack` |
| BR4-8, BR4-9 | `order/OrderRulesTest#onlyItemsNotYetCookingCanBeEdited` |
| BR4-10 | `order/OrderRulesTest#orderTotalSkipsCancelledItemsAndAddsTax` |
| BR4-11 | **CHƯA CÓ TEST** |
| BR4-12, BR4-13, BR4-14 | **CHƯA CÓ TEST** (`OrderService`) |
| BR4-15, BR4-16 | **CHƯA CÓ TEST** (`CallStaffThrottle`) |
| BR4-17 | `customer/GuestTokenServiceTest` (ký và kiểm token), `payment/GuestPaymentStatusTest` |
| BR5-1 | `payment/PaymentLifecycleServiceTest#rejectsCheckoutWhileFoodIsCooking` |
| BR5-2, BR5-4 | `payment/PaymentLifecycleServiceTest#rejectsInsufficientCashAndStaleTotals` |
| BR5-3, BR5-12 | `payment/PaymentLifecycleServiceTest#calculatesChangeAndPublishesThePaidOrderHandoff`, `table/TableStatusServiceTest#releasesTableAndPublishesAvailableEventOnValidPaymentSucceededContract` |
| BR5-5 | `payment/PaymentLifecycleServiceTest#keepsAnExistingSettlementOnRetry` |
| BR5-6 | `payment/PaymentBankServiceTest#prefersBranchBankAndBuildsVietQrWithTheInvoiceAmount`, `branch/BranchBankAccountServiceTest#resolvesCustomInheritedAndNoneWithoutDecryptingCassoToken` |
| BR5-7 | `branch/BranchBankAccountIntegrationTest#returnsNoneWhenNeitherBranchNorRestaurantHasBankAccount` (tầng tra cứu ngân hàng) |
| BR5-8 | **CHƯA CÓ TEST** |
| BR5-9 | `payment/PaymentLifecycleServiceTest#rejectsDifferentTransferAmountAndStoresFailure`, `#staffConfirmsTransferWithoutCassoAndStoresTheBankReference` |
| BR5-10, BR5-11 | `payment/CassoWebhookTest` (2 test) |
| BR5-13 | `payment/GuestPaymentStatusTest#guestSeesSettledStatusAndCannotReadAnotherSessionsPayment` |
| BR5-14 | `payment/PaymentRevenueServiceTest#scopesManagerToBranchAndTotalsPaidCashOnlineAndProducts` |
| BR5-15 | ✋ in thử |
| BR5-16 | `security/CassoTokenEncryptionServiceTest` (4 test), `customer/GuestTokenServiceTest#publicBankAccountKeepsAccountNumberButNotCassoToken` |
| BR6-1 | **CHƯA CÓ TEST** (Socket.IO) |
| BR6-4 | `realtime/TableStatusRealtimeSecurityTest` (3 test) |
| NFR-7 | `MongoRecoveryTest` (2 test) |
| NFR-8 | `menu/MenuArchitectureLayeringTest` (3 test) |

### 14.1 Khoảng trống cần bổ sung test (ưu tiên)

| Ưu tiên | Yêu cầu | Lý do ưu tiên | Người phụ trách |
|---|---|---|---|
| Cao | BR1-3 → BR1-9, BR1-11 (OTP, khoá đăng nhập, thu hồi token) | Bảo mật, hội đồng hay hỏi | WF1 |
| Cao | BR4-11 (chặn sửa đơn sau khi thanh toán) | Liên quan tiền | WF4 + WF5 |
| Cao | BR3-8 (chặn đặt món đã hết) | Lỗi khách thấy ngay | WF3 + WF4 |
| Trung bình | BR4-3 → BR4-5 (giỏ chung, xung đột) | Có tranh chấp đồng thời | WF4 |
| Trung bình | BR4-12 → BR4-16 (`OrderService`, gọi nhân viên) | Luồng chính của demo | WF4 |
| Thấp | BR5-8, BR6-1, BR1-12 → BR1-14 | Đã chạy tay được | WF5, WF4, WF1 |

---

## 15. Định nghĩa "xong" (Definition of Done)

Một thay đổi được coi là **xong** khi đủ cả 4 lớp:

1. **Tự động:** `./mvnw test` qua hết với biến `DINEAURA_TEST_MONGOD` trỏ tới `mongod` (hiện tại **177/177**; thiếu biến thì test tích hợp bị bỏ qua); `admin-fe`: `npm test` (hiện tại **73/73**) và `npm run build`; `customer-fe`: `npm run lint` và `npm run build`.
2. **Theo spec:** mỗi yêu cầu `BR` bị chạm tới có code tương ứng; thêm luật mới thì **thêm test** và thêm dòng vào mục 14; không có code cho tính năng ở mục 2.2.
3. **Theo constitution:** không vi phạm luật ở `docs/CONSTITUTION.md` (không secret, có kiểm quyền, có lọc tenant).
4. **Nghiệm thu:** chạy tay tiêu chí ✋ liên quan ở mục 13; PR có mô tả, không xung đột với `main`, được ít nhất một thành viên khác xem.

---

## 16. Quy trình thay đổi hợp đồng

1. Ai cần đổi API, sự kiện, trạng thái, dữ liệu hoặc phân quyền thì **sửa `docs/SPEC.md` trong cùng PR** với code, ghi ở mô tả PR: "Đổi hợp đồng: BRx-y …".
2. Thay đổi **làm vỡ** bên khác (đổi tên trường, xoá API, đổi mã lỗi, đổi tên sự kiện) cần **người phụ trách bên bị ảnh hưởng duyệt** trước khi merge.
3. Thay đổi chỉ **thêm** (API mới, trường mới không bắt buộc) chỉ cần một người review như bình thường.
4. Mỗi lần đổi: tăng phiên bản (MAJOR khi làm vỡ, MINOR khi thêm, PATCH khi sửa chữ), ghi vào mục 18; sau khi merge gắn tag `spec/system/v<phiên bản>`.
5. Code sửa gấp (hotfix) làm khác spec: phải cập nhật spec trong vòng **24 giờ**.

---

## 17. Xác nhận của các bên

| WF | Phụ trách | Đồng ý (ký / ngày) |
|---|---|---|
| WF1: Tài khoản, phân quyền, quản trị | | |
| WF2: Nhà hàng, chi nhánh, nhân sự, bàn | Đức | |
| WF3: Thực đơn và báo cáo món | Tùng | |
| WF4: Gọi món và bếp | Trường Anh | |
| WF5: Thanh toán và doanh thu | Linh | |
| Trưởng nhóm | Trường Anh | |

---

## 18. Lịch sử phiên bản

| Phiên bản | Ngày | Người sửa | Nội dung |
|---|---|---|---|
| 1.0 | 2026-12-10 | Trường Anh | Bản đầu, lập từ code `main` `282d662` |
| 1.1.0 | 2026-12-10 | Trường Anh | Theo playbook SDD: thêm bối cảnh và chỉ số thành công, lý do ngoài phạm vi và ranh giới không tự quyết, mô hình dữ liệu và bất biến, viết lại luật theo EARS, nghiệm thu Given–When–Then, ma trận truy vết tới test, Definition of Done 4 lớp |

---

## Phụ lục A. Mã lỗi thường gặp

| `errorCode` | HTTP | WF | Ý nghĩa |
|---|---|---|---|
| `INVALID_CREDENTIALS` | 401 | 1 | Sai email hoặc mật khẩu (kèm số lần thử còn lại) |
| `ACCOUNT_TEMPORARILY_LOCKED` | 429 | 1 | Khoá tạm 15 phút do sai mật khẩu 5 lần |
| `ACCOUNT_NOT_VERIFIED` | 403 | 1 | Chưa xác thực email |
| `ACCOUNT_BANNED` | 403 | 1 | Tài khoản bị khoá |
| `EMAIL_EXISTS` | 409 | 1 | Email đã dùng |
| `INVALID_OTP` | 400 | 1 | OTP sai |
| `OTP_EXPIRED` / `OTP_TOO_MANY_ATTEMPTS` | 400 | 1 | OTP hết hạn / nhập sai 5 lần, phải xin mã mới |
| `TOO_MANY_REQUESTS` | 429 | 1/4 | Gửi OTP hoặc gọi nhân viên quá nhanh |
| `EMAIL_SEND_FAILED` | 503 | 1 | Gửi email lỗi (SMTP) |
| `TOKEN_REVOKED` | 401 | 1 | Phiên đăng nhập đã bị thu hồi |
| `RESTAURANT_NOT_ACTIVE` / `BRANCH_NOT_ACTIVE` | 400 | 2 | Nhà hàng / chi nhánh đang tắt |
| `TABLE_NOT_FOUND` | 404 | 2/4 | Bàn không tồn tại hoặc không thuộc chi nhánh |
| `MENU_ITEM_NOT_FOUND` | 400 | 3/4 | Món không tồn tại hoặc không bán ở chi nhánh |
| `MENU_ITEM_SOLD_OUT` | 400 | 3/4 | Món đã hết trong ngày |
| `CART_CONFLICT` | 409 | 4 | Giỏ đang được người khác cập nhật, thử lại |
| `NOT_ALLOW_UPDATE` | 400 | 4 | Món đã vào bếp hoặc phiên đã thanh toán |
| `ORDER_PAID` | 400 | 4 | Đơn đã thanh toán, không sửa được |
| `BILL_NOT_READY` | 409 | 5 | Còn món chưa xong |
| `BILL_CHANGED` | 409 | 5 | Hoá đơn đã thay đổi, tải lại |
| `INSUFFICIENT_CASH` | 400 | 5 | Tiền khách đưa ít hơn tổng |
| `AMOUNT_MISMATCH` | 409 | 5 | Tiền chuyển khoản không khớp |
| `SESSION_ALREADY_PAID` / `PAYMENT_ALREADY_SETTLED` | 409 | 5 | Phiên / yêu cầu đã được thanh toán |
| `BANK_NOT_CONFIGURED` | 409 | 5 | Chưa khai báo tài khoản nhận tiền |
| `INVALID_CASSO_SIGNATURE` | 401 | 5 | Chữ ký webhook Casso sai hoặc hết hạn |

## Phụ lục B. Tài liệu chi tiết liên quan

`docs/CONSTITUTION.md`, `CLAUDE.md`, `docs/WF4-luong-code.md` (nút nào gọi code nào của WF4), `WF5.md`, `docs/TENANT_ISOLATION.md`, `docs/REALTIME_TABLE_STATUS_API.md`, `docs/BRANCH_API.md`, `docs/BRANCH_STAFF_API.md`, `docs/ROOM_TABLE_API.md`, `docs/RESTAURANT_API.md`, `docs/DEFAULT_BANK_ACCOUNT_API.md`, `docs/BRANCH_BANK_ACCOUNT_API.md`, `docs/TABLE_QR_CODE.md`.
