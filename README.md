# DineAura Backend — Spring Boot Base Project

Khung dự án ban đầu cho backend DineAura: **Java 17 + Spring Boot 3.3 + MongoDB**.
Đã có sẵn phần nền (cấu hình, bảo mật JWT, định dạng response, xử lý lỗi, Swagger)
và một module mẫu (`auth`, `user`) để làm theo khi viết chức năng mới.

## Yêu cầu

- JDK 17 trở lên
- MongoDB chạy ở `localhost:27017` (hoặc đặt `MONGODB_URI`)
- Không cần cài Maven: dùng `mvnw` / `mvnw.cmd` có sẵn

## Chạy

```powershell
.\mvnw.cmd spring-boot:run
```

Hoặc build ra file jar rồi chạy:

```powershell
.\mvnw.cmd -DskipTests package
java -jar target\dineaura-be-1.0.0.jar
```

- API: http://localhost:3800
- Swagger UI: http://localhost:3800/api-docs
- Socket.IO: http://localhost:3800 (chung port với API, đường dẫn `/socket.io/`)

Biến môi trường xem trong [.env.example](.env.example). Khi deploy **bắt buộc** đổi `JWT_SECRET`.

Frontend Next.js chỉ cần trỏ `NEXT_PUBLIC_API_URL=http://localhost:3800`.

### Cổng và CORS (chạy backend + 2 frontend cùng lúc)

| Thành phần | Cổng | Cấu hình trỏ tới backend |
|---|---|---|
| Backend Spring Boot (API + Socket.IO) | `3800` (`PORT`) | – |
| Frontend chính Next.js (`dineaura-main-fe`) | `3000` | `.env.local`: `NEXT_PUBLIC_API_URL=http://localhost:3800` |
| Frontend khách Vite (`customer-fe`) | `5173` | `.env`: `VITE_APP_API=http://localhost:3800/api`, `VITE_APP_SOCKET_URL=http://localhost:3800` |

- **Dev:** không cần cấu hình CORS. Mặc định backend cho phép mọi cổng trên `localhost` và `127.0.0.1`
  (kể cả khi Next.js / Vite tự nhảy sang cổng khác vì cổng bị chiếm).
- **Deploy:** đặt `CORS_ORIGINS` = địa chỉ thật của frontend (nhiều địa chỉ cách nhau bằng dấu phẩy, hỗ trợ `*`
  cho tên miền con), ví dụ `CORS_ORIGINS=https://app.dineaura.vn,https://*.dineaura.vn`. Đặt thêm
  `FRONTEND_URL` để link xác thực email trỏ đúng trang.
- Thay đổi biến môi trường / `application.yml` phải **khởi động lại backend** mới có hiệu lực.
- Lỗi `Failed to fetch` / `blocked by CORS policy` trên trình duyệt: kiểm tra backend đang chạy ở cổng 3800 và
  origin của trang (thanh địa chỉ) có nằm trong `CORS_ORIGINS`.

## Cấu trúc thư mục

```
src/main/java/com/dineaura
├── DineauraApplication.java     # Điểm khởi động
├── controller/                  # Tầng web: nhận request, validate, trả ApiResponse
├── service/                     # Tầng nghiệp vụ: logic, kiểm tra quyền, ném ApiException
├── repository/                  # Tầng dữ liệu: MongoRepository (truy vấn MongoDB)
├── model/                       # Document MongoDB (kế thừa BaseDocument)
│   └── enums/                   #   Enum dùng chung (Role, OtpPurpose, ...)
├── dto/
│   ├── request/                 # Body request (record + validation)
│   └── response/                # Dữ liệu trả về (View/Response/Ref), ApiResponse, PageResult
├── exception/                   # ApiException, TooManyRequestsException, GlobalExceptionHandler
├── util/                        # Hàm tiện ích: Emails, Ids, Slugs, PasswordPolicy, MongoPaging
├── config/                      # @Configuration, *Properties, Swagger, AdminSeeder
├── security/                    # JWT filter, AuthUser, phân quyền, chặn theo gói (@RequirePlan)
├── ratelimit/                   # Giới hạn số lần gọi API (@RateLimit)
└── realtime/                    # Socket.IO (server, phòng, sự kiện)
```

Phân tầng: `controller` → `service` → `repository` → `model`. Controller không gọi thẳng repository,
mọi truy cập dữ liệu đều đi qua service.

| Tầng | Quy ước đặt tên | Vai trò |
|---|---|---|
| `controller/` | `XxxController` | Nhận request, validate (`@Valid`), trả response qua `ApiResponse` |
| `service/` | `XxxService` | Logic nghiệp vụ, ném `ApiException` khi lỗi |
| `repository/` | `XxxRepository` | Truy vấn MongoDB (`MongoRepository`) |
| `model/` | `Xxx` | Document MongoDB, kế thừa `BaseDocument` |
| `dto/request/` | `XxxRequest` | Body request |
| `dto/response/` | `XxxView`, `XxxResponse` | Dữ liệu trả về |

Controller theo vai trò đặt tiền tố: `Admin…` (`/api/admin/**`), `Owner…` (`/api/owner/**`), còn lại dùng chung.

## Quy ước API (giữ giống backend Express cũ để frontend không phải sửa)

Thành công:

```json
{ "code": 200, "success": true, "message": "Success", "data": { } }
```

Lỗi (ném `ApiException` trong service, `GlobalExceptionHandler` tự format):

```json
{ "code": 404, "success": false, "message": "...", "errorCode": "USER_NOT_FOUND" }
```

- Id trả về cả `_id` lẫn `id` (frontend đọc được cả hai).
- Danh sách có phân trang: dùng `PageResult` và `ApiResponse.page(...)`.
- Field boolean đặt tên `isActive`, `isVerified`... `lombok.config` sinh `getIsActive()`
  nên JSON giữ đúng tên `isActive`.
- Khoá ngoại lưu dạng ObjectId: `@Field(targetType = FieldType.OBJECT_ID) String restaurantId;`

## Xác thực & phân quyền

- Header: `Authorization: Bearer <accessToken>`.
- Role: `ADMIN`, `OWNER`, `MANAGER`, `STAFF`, `KDS`.
- Route công khai khai báo trong `SecurityConfig` (`/auth/**`, Swagger). Mọi route khác cần đăng nhập.
- `/api/admin/**` chỉ dành cho `ADMIN`.
- Giới hạn role cho từng API: `@PreAuthorize("hasAnyRole('OWNER','MANAGER')")`.
- Lấy người dùng hiện tại: `@AuthenticationPrincipal AuthUser me`.
- Mật khẩu băm bằng BCrypt, đọc được hash `bcryptjs` của backend cũ.

### Bàn giao cho cả nhóm: bảo vệ route và gửi email (WF1)

Thứ tự kiểm tra của một request: `JwtAuthFilter` (token, role) → `@PreAuthorize` (role của route) →
`PlanGuardInterceptor` (gói dịch vụ). Các workflow khác chỉ cần **gắn annotation**, không viết lại logic.

```java
@PreAuthorize("hasAnyRole('OWNER','MANAGER')")      // chỉ role này gọi được
@RequirePlan                                        // nhà hàng phải có gói còn hạn
@RequirePlan(permissions = "KDS")                   // ... và gói phải có tính năng KDS (không phân biệt hoa thường)
@GetMapping
public ResponseEntity<Map<String, Object>> list(@AuthenticationPrincipal AuthUser me) { ... }
// me.id(), me.role(), me.restaurantId(), me.branchId(): luôn lọc dữ liệu theo me.restaurantId()
```

- `@RequirePlan` đặt được trên class (áp dụng cho mọi method) hoặc trên method. Super Admin không bị kiểm tra.
- Lỗi trả về 403 kèm `errorCode`: `NO_RESTAURANT`, `RESTAURANT_INACTIVE` (nhà hàng bị khoá), `NO_ACTIVE_PLAN`
  (chưa từng có gói), `PLAN_EXPIRED` (gói hết hạn), `PLAN_FEATURE_NOT_INCLUDED` (gói thiếu tính năng).
- Route **không** gắn `@RequirePlan`: Owner vẫn vào được khi hết hạn (để gia hạn); Manager / Staff / KDS bị chặn
  `PLAN_EXPIRED` (tắt bằng `APP_PLAN_GUARD_BLOCK_STAFF_WHEN_EXPIRED=false`), trừ `/api/users/me*`.
- Giới hạn số lần gọi theo IP cho API nhạy cảm: `@RateLimit(limit = 10, windowSeconds = 600)`.

**Gửi email dùng chung** (`EmailService`, bean `@Service` — inject qua constructor):

```java
private final EmailService emailService;
emailService.send("khach@example.com", "[DineAura] Tiêu đề", "Nội dung văn bản thuần");
```

- Chạy bất đồng bộ (`@Async`), **không bao giờ ném lỗi** ra ngoài (SMTP lỗi chỉ ghi log) nên không làm hỏng request.
- Chưa đặt `MAIL_HOST` thì **không gửi thật**, chỉ in nội dung email ra log (dùng khi dev).
- Có sẵn mẫu: `sendOtp(to, purpose, code, ttl)` (xác thực / quên mật khẩu) và `sendStaffAccount(...)`.
  Cần mẫu email mới thì thêm một method vào `EmailService` theo cùng khuôn rồi gọi `deliver(...)`.

## Thêm một chức năng mới (ví dụ: `branch`)

Mỗi tầng thêm một file vào đúng package của tầng đó (không tạo package riêng cho từng tính năng):

1. `model/Branch.java`: `Branch extends BaseDocument` với `@Document("branches")`.
2. `repository/BranchRepository.java`: `extends MongoRepository<Branch, String>`.
3. `dto/request/CreateBranchRequest.java`: record + annotation validation (và `dto/response/BranchView.java` nếu cần).
4. `service/BranchService.java`: logic, kiểm tra quyền sở hữu, ném `ApiException`.
5. `controller/BranchController.java` với `@RequestMapping("/api/branches")`, trả `ApiResponse.ok(...)`.

Danh sách API backend cũ cần làm tiếp nằm trong `swagger-output.json` của repo frontend.

## Realtime (Socket.IO)

- Server `socket.io-server-java` chạy **trong Tomcat, chung port với API** tại `/socket.io/` (giống backend Express cũ),
  tương thích `socket.io-client` v4. Frontend trỏ socket tới đúng URL API: `http://localhost:3800`.
- Long-polling đi qua servlet `/socket.io/*`, websocket qua endpoint Jakarta WebSocket `/socket.io/` (`realtime/SocketConfig`).
- Kết nối: `io(url, { auth: { token } })` với access token nhân viên hoặc `guestToken` của khách.
  Token sai / hết hạn -> `connect_error`; token hết hạn khi đang kết nối thì server tự ngắt.
- Phòng (`realtime/SocketRooms`): `user:{id}`, `restaurant:{ROLE}:{restaurantId}`, `branch:{ROLE}:{branchId}`, `session:{sessionId}`.
- Tên sự kiện giữ như backend cũ (`realtime/SocketEvents`): `order:create`, `order:update`, `order-item:deleted`,
  `staff:call`, `task-notif:created`... Khách gửi `order-item:create` / `order-item:update` để đồng bộ giỏ hàng cùng bàn.
- Phát sự kiện từ service: inject `RealtimeNotifier` rồi gọi `notifier.emit(SocketEvents.X, data, SocketRooms.branchRole(Role.STAFF, branchId), ...)`.

## Frontend khách hàng (`customer-fe/`)

React 19 + Vite + TypeScript, trang gọi món qua QR (WF4).

```bash
cd customer-fe
cp .env.example .env   # API + Socket.IO cung port 3800
npm ci
npm run dev            # http://localhost:5173
```

Link QR mẫu: `/customer/menu/{restaurantId}/{branchId}?tableId={tableId}&roomId={roomId}`. Dev không cần cấu hình CORS (xem mục "Cổng và CORS" ở trên).

## Chưa có trong base (làm khi cần)

- Xác thực email / OTP / quên mật khẩu (cần cấu hình SMTP)
- Lưu và thu hồi refresh token (hiện token stateless, logout chỉ xoá phía client)
- Các module nghiệp vụ: nhà hàng, chi nhánh, bàn, menu, đơn hàng, thanh toán, báo cáo
