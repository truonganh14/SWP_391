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

## Cấu trúc thư mục

```
src/main/java/com/dineaura
├── DineauraApplication.java     # Điểm khởi động
├── config/                      # Cấu hình chung (AppProperties, Swagger)
├── security/                    # JWT, filter xác thực, phân quyền, CORS
├── common/                      # Response chuẩn, exception, phân trang, BaseDocument
├── auth/                        # Module mẫu: signup / login / refresh / logout
│   └── dto/
└── user/                        # Module mẫu: model User, GET/PUT /api/users/me
    └── dto/
```

Mỗi module (feature) gồm các lớp sau:

| Lớp | Vai trò |
|---|---|
| `XxxController` | Nhận request, validate (`@Valid`), trả response qua `ApiResponse` |
| `XxxService` | Logic nghiệp vụ, ném `ApiException` khi lỗi |
| `XxxRepository` | Truy vấn MongoDB (`MongoRepository`) |
| `Xxx` (model) | Document MongoDB, kế thừa `BaseDocument` |
| `dto/` | Request/response record, tách khỏi model |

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

## Thêm một module mới (ví dụ: `branch`)

1. Tạo package `com.dineaura.branch`.
2. `Branch extends BaseDocument` với `@Document("branches")`.
3. `BranchRepository extends MongoRepository<Branch, String>`.
4. `dto/CreateBranchRequest` (record + annotation validation).
5. `BranchService`: logic, kiểm tra quyền sở hữu, ném `ApiException`.
6. `BranchController` với `@RequestMapping("/api/branches")`, trả `ApiResponse.ok(...)`.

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

Link QR mẫu: `/customer/menu/{restaurantId}/{branchId}?tableId={tableId}&roomId={roomId}`. Backend cần `CORS_ORIGINS=http://localhost:5173`.

## Chưa có trong base (làm khi cần)

- Xác thực email / OTP / quên mật khẩu (cần cấu hình SMTP)
- Lưu và thu hồi refresh token (hiện token stateless, logout chỉ xoá phía client)
- Các module nghiệp vụ: nhà hàng, chi nhánh, bàn, menu, đơn hàng, thanh toán, báo cáo
