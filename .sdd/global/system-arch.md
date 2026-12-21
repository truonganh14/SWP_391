# KIẾN TRÚC VÀ HỢP ĐỒNG CHUNG: DINEAURA

| Mục | Nội dung |
|---|---|
| Dự án | DineAura: quản lý nhà hàng, gọi món tại bàn qua QR (SWP391) |
| Phiên bản | **1.7.1** |
| Trạng thái | **DRAFT**, chờ duyệt ở mục 16. Đủ chữ ký thì đổi thành **APPROVED**, gắn tag git `spec/system/v1.6.1` |
| Chủ sở hữu | Trường Anh (trưởng nhóm) |
| Căn cứ | Đối chiếu API, mã yêu cầu và test với code `main` `8ecd22e` (2026-12-18) |
| Phạm vi | Phần dùng chung cho mọi WF: bối cảnh, phạm vi, vai trò, kiến trúc, quy ước API, phân quyền, dữ liệu, realtime, máy trạng thái, phi chức năng |
| Spec theo WF | [`wf1-auth`](../specs/wf1-auth/SPEC.md) · [`wf2-restaurant`](../specs/wf2-restaurant/SPEC.md) · [`wf3-menu-payment`](../specs/wf3-menu-payment/SPEC.md) · [`wf4-ordering`](../specs/wf4-ordering/SPEC.md) · [`wf5-inventory`](../specs/wf5-inventory/SPEC.md) |
| Tài liệu đi kèm | [`constitution.md`](constitution.md) (luật bất biến), [`AGENTS.md`](../../AGENTS.md), [`CLAUDE.md`](../../CLAUDE.md) |

> **Nguyên tắc của bản thỏa thuận này**
> 1. Đây là **nguồn sự thật duy nhất** cho giao tiếp giữa các phần: API, sự kiện realtime, trạng thái, phân quyền, dữ liệu. Frontend chỉ gọi những gì ghi ở đây. Backend không đổi những gì ghi ở đây khi chưa sửa spec.
> 2. Muốn đổi hợp đồng thì **sửa spec (file này hoặc spec của WF) trong cùng PR với code** và làm theo mục 15.
> 3. **Spec có trước, code theo spec.** Khi hai bên khác nhau thì coi là **lỗi của code** và sửa code. Chỉ sửa spec khi yêu cầu thật sự đổi, theo mục 15.
> 4. Khi AI sinh code sai: **sửa spec cho rõ rồi sinh lại**, không vá tay mà để spec cũ (theo playbook SDD).

**Cách đọc yêu cầu (EARS):** mỗi yêu cầu có mã `BRx-y` và loại trong ngoặc vuông:

| Loại | Mẫu câu | Dùng khi |
|---|---|---|
| `[U]` Luôn đúng | THE `<hệ thống>` SHALL `<hành vi>` | Luật áp dụng mọi lúc |
| `[E]` Sự kiện | WHEN `<sự kiện>`, THE `<hệ thống>` SHALL `<hành vi>` | Hành vi xảy ra tại một thời điểm |
| `[S]` Trạng thái | WHILE `<trạng thái>`, THE `<hệ thống>` SHALL `<hành vi>` | Hành vi kéo dài suốt một trạng thái |
| `[O]` Tuỳ chọn | WHERE `<tính năng được bật>`, THE `<hệ thống>` SHALL `<hành vi>` | Tính năng bật bằng cấu hình |
| `[X]` Không mong muốn | IF `<lỗi / điều kiện xấu>`, THEN THE `<hệ thống>` SHALL `<phản ứng>` | Xử lý lỗi |

SHALL = bắt buộc, SHOULD = nên có, MAY = tuỳ chọn. Mỗi yêu cầu được truy vết tới test: yêu cầu chung (`BR0`, `BR6`, `NFR`) ở mục 13, yêu cầu của WF ở mục Truy vết trong spec WF đó.

---
Ký hiệu cột Quyền trong các spec WF: O = OWNER, M = MANAGER, S = STAFF, K = KDS, A = ADMIN, G = khách, — = công khai.

## 1. Bối cảnh và mục tiêu

**Vấn đề:**
- Nhà hàng nhiều chi nhánh gọi món bằng giấy: nhân viên phải đi lại bàn ghi món, dễ sai món, bếp nhận món chậm.
- Khách phải chờ nhân viên mới gọi được món, gọi thêm hay tính tiền.
- Chủ nhà hàng không có số liệu doanh thu và món bán chạy theo từng chi nhánh.

**Mục tiêu:** khách tự gọi món bằng điện thoại qua QR tại bàn; nhân viên, bếp và thu ngân nhận thông tin ngay; chủ xem được doanh thu.

**Đo thành công (cho buổi bảo vệ):**

| Mã | Chỉ số | Ngưỡng |
|---|---|---|
| G-1 | Kịch bản demo toàn luồng (mục 12, AC-DEMO) chạy hết mà không cần F5 hay sửa tay dữ liệu | 10/10 bước |
| G-2 | Thời gian từ lúc khách bấm "Đặt món" tới lúc đơn hiện ở màn nhân viên (mạng LAN) | dưới 2 giây |
| G-3 | Test tự động qua hết | 100% |
| G-4 | Không có dữ liệu chéo giữa hai nhà hàng (thử bằng 2 tài khoản OWNER) | 0 lần lộ |

**Bối cảnh kỹ thuật:** Spring Boot 3.3, Java 17, MongoDB (Atlas khi dùng chung), React 19 + Vite 7, Socket.IO và STOMP cho realtime. Chạy demo **một instance** backend.

---

## 2. Phạm vi

### 2.1 Trong phạm vi

| WF | Tên | Nội dung chính | Phụ trách |
|---|---|---|---|
| WF1 | Tài khoản, phân quyền, quản trị | Đăng ký chủ nhà hàng, OTP email, đăng nhập/JWT, đổi/quên mật khẩu, ADMIN quản lý nhà hàng, tài khoản, gói | quang |
| WF2 | Nhà hàng, chi nhánh, nhân sự, bàn | Tạo nhà hàng, chi nhánh, gán Manager/Staff/KDS, phòng, bàn, QR bàn, trạng thái bàn realtime | Đức |
| WF3 | Thực đơn, thanh toán và doanh thu | Danh mục, món gốc, giá và ẩn món theo chi nhánh, báo hết món realtime, món bán chạy; hoá đơn theo phiên bàn, tiền mặt, VietQR, xác nhận chuyển khoản (thủ công hoặc Casso), in hoá đơn, báo cáo doanh thu | Tùng |
| WF4 | Gọi món và bếp | Khách vào bàn, giỏ chung, đặt/sửa/huỷ món, nhân viên duyệt, màn bếp, lịch sử đơn, gọi nhân viên | Trường Anh |
| WF5 | Quản lý kho nguyên liệu (**DRAFT, đã có code, chờ nghiệm thu**) | Nguyên liệu, nhà cung cấp, định lượng món, phiếu nhập, trừ kho khi duyệt món, chặn đặt quá tồn, tự báo hết món, hủy hàng, kiểm kê, giá vốn món | Linh |

> Từ 2026-12-16 (bản 1.3.0): thanh toán và doanh thu gộp vào **WF3**, **WF5 là Quản lý kho**. Luật thanh toán đổi số `BR5-1…17` → `BR3-17…33` (bảng tra ở spec WF3 mục 5). Trong code và tài liệu cũ (comment, class CSS `wf5-…`, biến `WF5_CASSO_ENABLED`, `docs/*_API.md`, ADR/RFC), chữ "WF5" vẫn có nghĩa là **thanh toán**; các tên đó giữ nguyên.

### 2.2 Ngoài phạm vi

| Không làm | Lý do |
|---|---|
| Gửi email hoá đơn (WF5-18 cũ, nay thuộc WF3) | Đã thống nhất cắt; in hoá đơn 80 mm là đủ cho demo |
| Nhân viên tạo đơn hộ khách (WF4-13) | Đã thống nhất cắt; khách tự gọi qua QR |
| In phiếu bếp (WF4-19) | Đã thống nhất cắt; dùng màn bếp |
| Tự động trích tiền để gia hạn gói | Owner xác nhận chuyển khoản VietQR theo từng kỳ |
| Đăng nhập bằng Google/Facebook, 2FA | Ngoài yêu cầu đồ án |
| Khách có tài khoản, tích điểm, đặt bàn trước | Khách chỉ cần nhập tên |
| Chạy nhiều instance backend | Khoá chống trùng thanh toán là khoá trong tiến trình, cộng index duy nhất ở DB |

### 2.3 Ranh giới không được tự quyết (người hoặc AI)

Những việc sau **phải hỏi người phụ trách** và sửa spec trước, không tự làm trong PR code:
- Đổi tên trường, tên collection, tên API, tên sự kiện socket, mã lỗi đã ghi ở đây.
- Thêm hoặc xoá vai trò, đổi bảng phân quyền mục 7.
- Thêm thư viện mới vào `pom.xml` hoặc `package.json`.
- Đổi cách tính tiền, thuế, làm tròn.
- Đổi thứ tự trạng thái món (mục 10.1) hoặc điều kiện thanh toán.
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
| `CASSO_LOOKUP_APP_ID`, `CASSO_LOOKUP_APP_SECRET` | (trống) | Tra cứu tên chủ tài khoản ngân hàng (BR1-18) |
| `PLATFORM_BILLING_BANK_BIN`, `PLATFORM_BILLING_ACCOUNT_NUMBER`, `PLATFORM_BILLING_ACCOUNT_NAME`, `PLATFORM_BILLING_CASSO_SECRET` | (trống) | Tài khoản nền tảng nhận tiền mua gói và khoá ký webhook (BR1-17) |
| `WF5_CASSO_ENABLED` | `false` | `true` thì bật webhook Casso (tên giữ từ khi thanh toán còn là WF5; nay thuộc WF3) |
| `RATE_LIMIT_ENABLED` | `true` | Giới hạn tần suất (OTP, gọi nhân viên…) |

**Biến môi trường frontend:** `admin-fe`: `VITE_API_BASE_URL`, `VITE_CUSTOMER_BASE_URL` (link nhúng trong QR bàn), `VITE_CLOUDINARY_CLOUD_NAME` và `VITE_CLOUDINARY_UPLOAD_PRESET` (tải ảnh món). `customer-fe`: `VITE_APP_API` (mặc định `/api`), `VITE_APP_SOCKET_URL`.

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
| Bàn: xem, giữ/nhả, bật/tắt, ưu tiên, chuyển khách sang bàn khác | | ✔ | ✔ | ✔ | | |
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
| Thống kê (`/api/payments/analytics/**`, `/api/payments/branches/{id}/analytics/**`) | | ✔ | ✔ | | | |
| Nhật ký hoạt động (`/audit-logs`) | | ✔ | ✔ | | | |
| Kho: danh mục nguyên liệu (xem), tồn kho | | ✔ | ✔ | ✔ | ✔ | |
| Kho: ghi hủy hàng, xem định lượng món | | ✔ | ✔ | | ✔ | |
| Kho: phiếu nhập, kiểm kê, chuyển kho, báo cáo, giá vốn; xem nhà cung cấp | | ✔ | ✔ | | | |
| Kho: sửa nguyên liệu, nhà cung cấp, định lượng; duyệt kiểm kê; báo cáo toàn chuỗi | | ✔ | | | | |
| `/api/customer/**`, `/api/customer/checkout/**` | | | | | | ✔ |

- **BR0-4 [U]:** THE backend SHALL kiểm tra quyền ở mọi API bằng `@PreAuthorize`, không dựa vào việc frontend ẩn nút.
- **BR0-5 [U]:** THE backend SHALL lọc mọi truy vấn của nhân viên theo nhà hàng hoặc chi nhánh của người gọi, lấy từ dữ liệu phân công hiện tại trong DB, không tin claim trong JWT.
- **BR0-6 [X]:** IF tài nguyên thuộc nhà hàng hoặc chi nhánh khác, THEN THE backend SHALL trả **404** (không lộ sự tồn tại) hoặc **403**. Chi tiết: `docs/TENANT_ISOLATION.md`.

### 7.2 Theo trang admin-fe (`admin-fe/src/app/roleAccess.ts`)

| Trang | Vai trò | Trang chủ theo vai trò |
|---|---|---|
| `/dashboard` | OWNER | OWNER → `/dashboard` |
| `/branches` | OWNER, MANAGER | MANAGER → `/branches` |
| `/dashboard/tables` (sơ đồ bàn) | OWNER, MANAGER, STAFF | Bếp không dùng: phiếu ở `/kds` đã có tên bàn |
| `/orders` (đơn theo bàn), `/order-history`, `/payments` | OWNER, MANAGER, STAFF | STAFF → `/orders` |
| `/payment-settings` (doanh thu và cấu hình), `/subscriptions` (xem gói nhà hàng) | OWNER | Menu Owner dùng `/payment-settings`; `/payments` chuyển về cùng màn |
| `/kds` (màn bếp) | OWNER, MANAGER, KDS | KDS → `/kds` |
| `/inventory` (kho nguyên liệu) | OWNER, MANAGER, STAFF, KDS | |
| `/seed` (nhập dữ liệu nhà hàng từ Excel) | OWNER | |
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
| `branches` | `restaurantId`, `name`, `address`, `phone`, `managerIds[]`, `customBankAccount`, `openningHours[]`, `autoAssignNewMenuItems` (mặc định `false`), `isActive`, `isDeleted` | Tên chi nhánh duy nhất trong nhà hàng (kể cả chi nhánh đã xoá mềm); chỉ tự gán món gốc mới cho chi nhánh khi bật cờ |
| `branch_staff_assignments` | `restaurantId`, `branchId`, `userId`, `role`, `status`, `assignedAt/By`, `removedAt/By` | Lịch sử gán nhân sự |
| `rooms` | `restaurantId`, `branchId`, `name`, `numberOfTable`, `isActive` | |
| `tables` | `restaurantId`, `branchId`, `roomId`, `name`, `capacity`, `isAvailable`, `isActive`, `isDeleted` | Bàn thuộc đúng chuỗi nhà hàng → chi nhánh → phòng |
| `categories` | `restaurantId`, `name`, `isActive` | Không xoá được khi còn món |
| `defaultmenuitems` (món gốc) | `restaurantId`, `categoryId`, `name`, `description`, `images[]`, `basePrice`, `tags[]`, `ingredients[]`, `isActive`, `isVegetarian`, `customTaxRate`, `isDeleted` | `basePrice > 0`; tên món duy nhất trong nhà hàng |
| `branchmenuitems` | `restaurantId`, `branchId`, `defaultMenuItemId`, `customPrice`, `hidden`, `dailyQuota`, `weeklyQuota`, `monthlyQuota` | Giá riêng, ẩn món và định mức suất bán theo chi nhánh |
| `branchmenuitemsoldouts` | `branchId`, `defaultMenuItemId`, `isSoldOut`, `businessDay`, `source` (`MANUAL` / `INVENTORY`) | Hết món theo ngày kinh doanh |
| `guestsessions` (phiên bàn) | `restaurantId`, `branchId`, `tableId`, `priority`, `hasOrder`, `endedAt` | Mỗi bàn **tối đa một** phiên đang mở (`endedAt = null`) |
| `guests` | `sessionId`, `name` | |
| `sessioncarts` (giỏ chung) | `version`, `items[]` (`menuItemId`, `quantity`, `addedBy`), `updatedBy` | Một giỏ mỗi phiên; `version` chống ghi đè |
| `orders` | `restaurantId`, `branchId`, `tableId`, `guestSessionId`, `isPaid`, `subtotal`, `taxAmount`, `total`, `note`, `staffId` | |
| `orderitems` | `orderId`, `menuItemId`, `nameSnapshot`, `priceSnapshot`, `taxRateSnapshot`, `quantity`, `note`, `status`, `createdBy`, `updatedBy`, `receivedAt` | Giá và thuế là **ảnh chụp** lúc đặt; `receivedAt` là lúc khách bấm "Đã nhận" (BR4-21) |
| `payments` | `paymentType`, `restaurantId`, `branchId`, `sessionId`, `method`, `paymentSuccess`, `amount`, `paidAt`, `staffId`, `onlineBankingDescription`, `invoice`, `cashReceived`, `change`, `receivingAccount`, `lastFailure`, `settlementKey`, `transactionKey`, `gatewayKey` | `settlementKey`, `transactionKey`, `gatewayKey` **duy nhất** (chặn thanh toán trùng) |
| `tasknotifs` | `restaurantId`, `branchId`, `type`, `title`, `description`, `refId`, `isTaken`, `takenById`, `takenByName`, `link` | Thông báo gọi nhân viên, đơn mới, món nấu xong, tồn kho thấp |
| `audit_logs` | `restaurantId`, `branchId`, `actorId`, `actorName`, `actorRole`, `category`, `action`, `description`, `targetType`, `targetId`, `before`, `after`, `changes[]` | Nhật ký theo chi nhánh; che số tài khoản, không ghi PIN hay khoá Casso (BR2-21) |

**Kho (WF5, đã có trong code):** `ingredients`, `suppliers`, `recipes`, `branch_stocks`, `stock_movements`, `stock_receipts`, `stock_counts`, `stock_transfers`. Trường và bất biến (INV5-1 → INV5-4) ở [spec WF5 mục 4](../specs/wf5-inventory/SPEC.md). Ghi kho dùng giao dịch nên MongoDB phải chạy replica set hoặc Atlas ([ADR-006](../rfcs/ADR-006-inventory.md)).

**Kỹ thuật:** `branch_mutation_locks` (khoá ghi theo nhà hàng), `table_status_revisions` (số phiên bản trạng thái bàn). Mô tả từng collection: [`docs/COLLECTIONS.md`](../../docs/COLLECTIONS.md).

**Bất biến dữ liệu:**
- **INV-1:** mỗi bàn có tối đa **một** phiên bàn đang mở.
- **INV-2:** mỗi phiên bàn có tối đa **một** payment thành công.
- **INV-3:** giá, tên, thuế suất của món trong đơn **không đổi** sau khi đặt, dù món gốc đổi giá.
- **INV-4:** tổng tiền đơn = tổng (`priceSnapshot × quantity`) của các món **không** `cancelled`, cộng thuế.
- **INV-5:** dữ liệu xoá theo kiểu **xoá mềm** (`isDeleted`, `isActive`, `endedAt`) cho chi nhánh, bàn, món; không xoá cứng bản ghi có lịch sử đơn.

---

## 9. Hợp đồng realtime

### 9.1 Socket.IO (`/socket.io/`, chung cổng 3800)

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
| `order:confirm` | Nhân viên duyệt đơn | Như trên | `tableId`, `orderId` |
| `order:cancel` | Nhân viên huỷ món | Như trên | `tableId`, `orderId`, `orderItemId`, `status` |
| `order:status` | Bếp đổi trạng thái / mang ra | Như trên | `tableId`, `orderId`, `orderItemId`, `status` |
| `order:paid` | Có kết quả thanh toán | Staff, KDS, Manager của chi nhánh + Owner + `session` | `sessionId`, `tableId`, `isSuccess`, `amount`, `message` |
| `session:moved` | Nhân viên chuyển khách sang bàn khác (BR2-23) | `session` được chuyển và `session` trống bị đóng ở bàn đích | `sessionId` (phiên được chuyển), `fromTableId`, `tableId`, `tableName` |
| `menuItem:soldOut` | Báo hết / còn món, ẩn / hiện món; số phần kho còn đặt được thay đổi (BR5-38) | Staff, KDS, Manager của chi nhánh + Owner + mọi phiên bàn đang mở của chi nhánh | `defaultMenuItemId`, `name`, `isSoldOut` hoặc `hidden` |
| `staff:call` | Khách gọi nhân viên | Staff của chi nhánh + Owner | Bàn, loại yêu cầu, ghi chú |
| `task-notif:created` | Có thông báo mới (gọi nhân viên, đơn mới, món nấu xong, tồn kho thấp) | Staff, Manager của chi nhánh + Owner (tồn kho thấp không gửi Staff) | `taskNotif` |
| `task-notif:taken` | Có người nhận thông báo, hoặc hệ thống tự đánh dấu (BR4-28, BR4-29) | Như `task-notif:created` | `branchId` |

Socket.IO chỉ đi một chiều từ server tới client: backend không nhận sự kiện nghiệp vụ nào do client gửi, mọi thay đổi đi qua API. Giỏ chung của bàn đồng bộ bằng `cart:updated`.

- **BR6-1 [X]:** IF kết nối socket không có token hợp lệ, THEN THE backend SHALL không cho vào phòng nào.
- **BR6-2 [U]:** THE frontend SHALL coi sự kiện là **tín hiệu tải lại** dữ liệu qua REST, không dựa hoàn toàn vào payload.
- **BR6-3 [E]:** WHEN có `order:confirm`, THE màn bếp SHALL kêu chuông. WHEN khách đặt đơn mới hoặc món chuyển `ready` (`task-notif:created` loại Đơn mới, Món xong), THE admin-fe của Staff, Manager, Owner SHALL kêu chuông ở **mọi trang**, một lần cho mỗi thông báo. Trình duyệt chặn âm thanh khi người dùng chưa bấm vào trang, nên admin-fe mở âm thanh ở lần bấm đầu tiên sau khi đăng nhập.

### 9.2 STOMP trạng thái bàn (WF2)

- Endpoint: `/ws/table-status`. Kênh: `/topic/branches/{branchId}/table-status`.
- Sự kiện: `TABLE_CREATED`, `TABLE_OCCUPIED`, `TABLE_AVAILABLE`, `TABLE_DISABLED`, `TABLE_ENABLED`, `TABLE_STATUS_CHANGED`, kèm `version` để bỏ qua bản cũ. Chi tiết xem `docs/REALTIME_TABLE_STATUS_API.md`.
- **BR6-4 [X]:** IF người đăng ký kênh không thuộc chi nhánh đó, dùng ký tự đại diện, hoặc token hết hạn, THEN THE backend SHALL từ chối đăng ký.

---

## 10. Máy trạng thái

### 10.1 Món trong đơn (WF4)

```
pending ──(nhân viên duyệt)──> confirmed ──(bếp nấu)──> cooking ──(nấu xong)──> ready ──(mang ra)──> served
   └──────────────(huỷ, chỉ khi pending/confirmed)──────────────> cancelled
```

Chuyển hợp lệ: chỉ các mũi tên trên. Mọi chuyển khác bị từ chối (BR4-7).

### 10.2 Bàn (WF2), xét theo thứ tự ưu tiên

| Trạng thái | Điều kiện |
|---|---|
| `DISABLED` | Bàn bị xoá hoặc tắt, hoặc phòng hoặc chi nhánh tắt |
| `OCCUPIED` | Có phiên bàn đang mở **và phiên đã có đơn** (`hasOrder`) |
| `UNAVAILABLE` | Bàn đang được giữ: khách đã quét QR nhưng chưa đặt món, hoặc nhân viên giữ bàn |
| `AVAILABLE` | Còn lại |

### 10.3 Phiên bàn

`(chưa có)` → **mở** khi khách đầu tiên vào bàn, hoặc nhân viên giữ bàn → **đóng** (`endedAt`) khi thanh toán thành công, hoặc nhân viên nhả bàn mà không còn món dở. Phiên đang mở có thể **đổi bàn** trong cùng chi nhánh mà vẫn là phiên đó (BR2-23).

### 10.4 Thanh toán (WF3)

`yêu cầu online (chờ)` → `thành công` khi nhân viên xác nhận khớp tiền hoặc Casso báo khớp. Tiền mặt tạo thẳng giao dịch `thành công`. Phiên đã có giao dịch thành công thì mọi yêu cầu mới bị từ chối (BR3-21).

---

## 11. Yêu cầu phi chức năng

| Mã | Yêu cầu | Cách kiểm |
|---|---|---|
| NFR-1 Bảo mật | Mật khẩu bcrypt (BR1-1). Không commit mật khẩu, khoá, chuỗi kết nối DB; `.env*` nằm trong `.gitignore`. Khoá Casso mã hoá AES-256 (BR3-32) | Review PR, `git log` không có secret |
| NFR-2 Cách ly | Mọi truy vấn lọc theo nhà hàng / chi nhánh (BR0-5, BR0-6) | `TenantIsolationIntegrationTest` |
| NFR-3 Realtime | Thay đổi đơn hiện ở màn liên quan **không cần F5**, trễ dưới **2 giây** trong mạng LAN | Chạy tay AC-DEMO bước 5–7 |
| NFR-4 Nhất quán | Đặt/sửa đơn và thu tiền trên cùng phiên không chạy chồng nhau (`SessionMutationLock`); thanh toán trùng bị chặn bằng index duy nhất | `PaymentLifecycleServiceTest` |
| NFR-5 Giao diện khách | Dùng tốt trên màn hình rộng **375 px** trở lên; có tiếng Việt và tiếng Anh | Chạy tay trên điện thoại |
| NFR-6 Tần suất | OTP: 60 giây / 5 lần mỗi giờ. Đăng nhập sai: 5 lần thì khoá 15 phút. Gọi nhân viên: 60 giây | BR1-5, BR1-8, BR4-15 |
| NFR-7 Khả dụng | Backend khởi động được trước MongoDB và tự kết nối lại khi DB lên | `MongoRecoveryTest` |
| NFR-8 Kiến trúc | Controller không gọi thẳng repository; service không phụ thuộc controller | `MenuArchitectureLayeringTest` (WF3), xem `CONSTITUTION.md` ARCH-01 |

---

## 12. Nghiệm thu toàn luồng

Tiêu chí nghiệm thu từng WF nằm trong spec WF đó (mục 2).

### AC-DEMO: kịch bản toàn luồng ✋

| # | Bước | Kết quả mong đợi |
|---|---|---|
| 1 | Owner đăng ký, nhập OTP, đăng nhập | Vào Dashboard |
| 2 | Owner tạo nhà hàng, chi nhánh, phòng, bàn; khai báo ngân hàng mặc định | Bàn hiện ở Sơ đồ bàn, trạng thái `AVAILABLE` |
| 3 | Owner tạo danh mục, món; tạo tài khoản Staff, KDS | Staff, KDS đăng nhập, đổi mật khẩu lần đầu |
| 4 | Khách quét QR, nhập tên, thêm món vào giỏ (2 điện thoại cùng bàn) | Giỏ đồng bộ hai máy; bàn chuyển `UNAVAILABLE` (đang giữ) |
| 5 | Khách đặt đơn | Màn Đơn theo bàn của Staff hiện đơn trong 2 giây, Staff nghe chuông dù đang ở trang nào; bàn chuyển `OCCUPIED` |
| 6 | Staff duyệt | Màn bếp có món, có chuông |
| 7 | Bếp: Bắt đầu nấu → Nấu xong; Staff: Đã mang ra | Trạng thái món bên khách tự đổi; Staff nghe chuông khi `ready` |
| 8 | Khách thử sửa món đang nấu | Bị từ chối (BR4-9) |
| 9 | Khách thanh toán VietQR hoặc Staff thu tiền mặt | Hoá đơn khớp; xác nhận xong khách thấy "đã thanh toán"; bàn về `AVAILABLE` |
| 10 | Staff in hoá đơn; Owner xem doanh thu, món bán chạy | Số liệu khớp đơn vừa thanh toán |

---

## 13. Truy vết yêu cầu chung (yêu cầu → test)

Đường dẫn test tính từ `src/test/java/com/dineaura/`. Truy vết `BR1`–`BR5` nằm trong mục 3 của spec WF tương ứng.

| Yêu cầu | Test tự động |
|---|---|
| BR0-2 | `common/GlobalExceptionHandlerTest#returnsServiceUnavailableWithoutLeakingDriverDetails` |
| BR0-4 | `security/ApiGuardTest` (mọi controller trừ nhóm công khai), `menu/Wf3MenuApiIntegrationTest#allWf3ControllersDeclarePreAuthorizeGuards` |
| BR0-5, BR0-6 | `common/tenant/TenantIsolationIntegrationTest` (10 test), `common/tenant/TenantResolverTest` |
| BR0-7, BR0-8 | `admin-fe/tests/roleAccess.test.mjs` |
| BR6-1 | `customer/GuestFlowIntegrationTest#socketIoAcceptsOnlyValidTokens` |
| BR6-4 | `realtime/TableStatusRealtimeSecurityTest` (3 test) |
| NFR-7 | `MongoRecoveryTest` (2 test) |
| NFR-8 | `menu/MenuArchitectureLayeringTest` (4 test) |

### 13.1 Việc còn mở (ưu tiên)

| Ưu tiên | Việc | Task | Người quyết |
|---|---|---|---|
| Cao | Múi giờ báo cáo kho: spec WF5 ghi hai cách khác nhau | T511 | Linh |
| Trung bình | Xác nhận quét QR chỉ giữ bàn, có đơn mới `OCCUPIED` | T209 | Đức |
| Trung bình | Giá món lưu `Double`, ENG-02 yêu cầu VND số nguyên | T304 | Tùng |
| Trung bình | Đo hiệu năng trừ kho và báo cáo kho | T512 | Linh |
| Trung bình | Nghiệm thu tay WF5 và các tiêu chí ✋ | T407, T502 → T508 | Trường Anh, Linh |
| Thấp | Câu chữ và luật nhỏ cần chốt | T106, T107, T210, T305, T306, T408, T409, T509, T513 | Phụ trách WF |

Chi tiết ở `TASKS.md` của từng WF và [`.sdd/reviews/`](../reviews/README.md).

---

## 14. Định nghĩa "xong" (Definition of Done)

Một thay đổi được coi là **xong** khi đủ cả 4 lớp:

1. **Tự động:** `./mvnw test` qua hết với biến `DINEAURA_TEST_MONGOD` trỏ tới `mongod` (đo ngày 2026-12-18 trên nhánh `feature/thong-bao-goi-nhan-vien`: **333/333**; thiếu biến thì test tích hợp bị bỏ qua); `admin-fe`: `npm test` (cùng ngày: **134/134**) và `npm run build`; `customer-fe`: `npm run lint` và `npm run build`.
2. **Theo spec:** mỗi yêu cầu `BR` bị chạm tới có code tương ứng; thêm luật mới thì **thêm test** và thêm dòng vào mục Truy vết của spec WF; không có code cho tính năng ở mục 2.2.
3. **Theo constitution:** không vi phạm luật ở `.sdd/global/constitution.md` (không secret, có kiểm quyền, có lọc tenant).
4. **Nghiệm thu:** chạy tay tiêu chí ✋ liên quan ở mục Nghiệm thu của spec WF; PR có mô tả, không xung đột với `main`, được ít nhất một thành viên khác xem.

---

## 15. Quy trình thay đổi hợp đồng

1. Ai cần đổi API, sự kiện, trạng thái, dữ liệu hoặc phân quyền thì **sửa spec trước, rồi mới code**; hai phần nằm trong cùng PR, commit spec đứng trước commit code. Phần chung sửa file này, phần riêng sửa `.sdd/specs/<wf>/SPEC.md`. Mô tả PR ghi: "Đổi hợp đồng: BRx-y …".
2. Thay đổi **làm vỡ** bên khác (đổi tên trường, xoá API, đổi mã lỗi, đổi tên sự kiện) cần **người phụ trách bên bị ảnh hưởng duyệt** trước khi merge.
3. Thay đổi chỉ **thêm** (API mới, trường mới không bắt buộc) chỉ cần một người review như bình thường.
4. Spec đã **APPROVED** không sửa trong sprint: phát sinh ghi vào `SPEC_addendum.md` cạnh spec, gộp vào bản sau.
5. Mỗi lần đổi: tăng phiên bản (MAJOR khi làm vỡ, MINOR khi thêm, PATCH khi sửa chữ), ghi vào `CHANGELOG.md` cạnh spec; sau khi merge gắn tag `spec/<tên>/v<phiên bản>`.
6. Quyết định kiến trúc mới (đổi công nghệ, đổi cách tổ chức code, ngoại lệ với constitution) ghi thành ADR trong `.sdd/rfcs/`.
7. Code sửa gấp (hotfix) làm khác spec: phải cập nhật spec trong vòng **24 giờ**.

---

## 16. Xác nhận của các bên

| WF | Phụ trách | Đồng ý (ký / ngày) |
|---|---|---|
| WF1: Tài khoản, phân quyền, quản trị | | |
| WF2: Nhà hàng, chi nhánh, nhân sự, bàn | Đức | |
| WF3: Thực đơn, thanh toán và doanh thu | Tùng | |
| WF4: Gọi món và bếp | Trường Anh | |
| WF5: Quản lý kho nguyên liệu | Linh | |
| Trưởng nhóm | Trường Anh | |

Mỗi WF ký thêm ở mục 5 trong spec của mình.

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
| `SESSION_NOT_OPEN` | 409 | 2 | Phiên khách không còn mở ở bàn này (đã đóng hoặc đã chuyển) |
| `TARGET_TABLE_OCCUPIED` | 409 | 2 | Bàn muốn chuyển tới còn món của khách khác |
| `MENU_ITEM_NOT_FOUND` | 400 | 3/4 | Món không tồn tại hoặc không bán ở chi nhánh |
| `MENU_ITEM_SOLD_OUT` | 400 | 3/4 | Món đã hết trong ngày |
| `CART_CONFLICT` | 409 | 4 | Giỏ đang được người khác cập nhật, thử lại |
| `NOT_ALLOW_UPDATE` | 400 | 4 | Món đã vào bếp hoặc phiên đã thanh toán |
| `ITEM_NOT_SERVED` | 400 | 4 | Khách xác nhận đã nhận món chưa được mang ra |
| `TASK_ALREADY_TAKEN` | 409 | 4 | Người khác đã nhận thông báo này |
| `ORDER_PAID` | 400 | 4 | Đơn đã thanh toán, không sửa được |
| `BILL_NOT_READY` | 409 | 3 | Còn món chưa xong |
| `BILL_CHANGED` | 409 | 3 | Hoá đơn đã thay đổi, tải lại |
| `INSUFFICIENT_CASH` | 400 | 3 | Tiền khách đưa ít hơn tổng |
| `AMOUNT_MISMATCH` | 409 | 3 | Tiền chuyển khoản không khớp |
| `SESSION_ALREADY_PAID` / `PAYMENT_ALREADY_SETTLED` | 409 | 3 | Phiên / yêu cầu đã được thanh toán |
| `BANK_NOT_CONFIGURED` | 409 | 3 | Chưa khai báo tài khoản nhận tiền |
| `MENU_ITEM_INSUFFICIENT_STOCK` | 400 | 3/4/5 | Vượt số suất còn lại theo định mức, hoặc vượt số phần kho còn nấu được (BR5-38, BR5-39) |
| `INVALID_MENU_QUOTA` | 400 | 3 | Định mức ngày / tuần / tháng không hợp lệ |
| `SUBSCRIPTION_EXPIRED` | 409 | 1 | Gói hết hạn, OWNER và MANAGER không dùng được API quản lý |
| `RESTAURANT_INACTIVE` | 409 | 1 | Nhà hàng bị ADMIN khoá |
| `INVALID_CASSO_SIGNATURE` | 401 | 3 | Chữ ký webhook Casso sai hoặc hết hạn |

## Phụ lục B. Tài liệu chi tiết liên quan

`.sdd/global/constitution.md`, `AGENTS.md`, `CLAUDE.md`, `docs/WF4-luong-code.md` (nút nào gọi code nào của WF4), `docs/WF3-thanh-toan.md` (phần thanh toán của WF3, trước là `docs/WF5.md`), `.sdd/specs/wf5-inventory/SPEC.md` (dữ liệu, API và mã lỗi của kho), `docs/WF6-kho.md` (cách dùng và kịch bản nghiệm thu kho), `docs/SPEC_KIT.md` (dùng GitHub Spec Kit), `docs/TENANT_ISOLATION.md`, `docs/REALTIME_TABLE_STATUS_API.md`, `docs/BRANCH_API.md`, `docs/BRANCH_STAFF_API.md`, `docs/ROOM_TABLE_API.md`, `docs/RESTAURANT_API.md`, `docs/DEFAULT_BANK_ACCOUNT_API.md`, `docs/BRANCH_BANK_ACCOUNT_API.md`, `docs/TABLE_QR.md`.
