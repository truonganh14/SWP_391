# DineAura: hệ thống quản lý nhà hàng, gọi món qua QR

Đồ án SWP391: quản lý nhà hàng nhiều chi nhánh. Khách quét QR tại bàn để gọi món; nhân viên, bếp và thu ngân nhận thông tin ngay.

| Phần | Công nghệ | Cổng |
|---|---|---|
| Backend `src/` | Java 17, Spring Boot 3.3, MongoDB | 3800 |
| `admin-fe/` (Admin, Owner, Manager, Staff, KDS) | React 19, Vite, TypeScript | 3001 |
| `customer-fe/` (khách) | React 19, Vite, TypeScript | 5173 |

## Tài liệu đặc tả (SDD)

Dự án làm theo Spec-Driven Development (spec có trước, code theo spec). Cách trình bày với hội đồng: [`docs/HUONG_DAN_TRINH_BAY.md`](docs/HUONG_DAN_TRINH_BAY.md). Trước khi sửa code, đọc [`AGENTS.md`](AGENTS.md) và [`.sdd/README.md`](.sdd/README.md). Hợp đồng chung ở `.sdd/global/system-arch.md`, luật bất biến ở `.sdd/global/constitution.md`, spec từng WF ở `.sdd/specs/<wf>/SPEC.md`. Tài liệu tham khảo từng API, màn hình ở `docs/`.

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
- Swagger UI: http://localhost:3800/swagger-ui/index.html
- OpenAPI JSON: http://localhost:3800/api-docs
- Health: http://localhost:3800/actuator/health
- Socket.IO: http://localhost:3800 (chung port với API, đường dẫn `/socket.io/`)

Biến môi trường xem trong [.env.example](.env.example). Đặt `JWT_SECRET` khi deploy để các lần khởi động và các instance dùng cùng khóa. Nếu bỏ trống, ứng dụng tạo khóa tạm cho mỗi tiến trình.

Để chạy backend cùng Admin Frontend tại `http://localhost:3001`, bật profile phát triển:

```powershell
$env:SPRING_PROFILES_ACTIVE = 'dev'
.\mvnw.cmd spring-boot:run
```

Profile `dev` bổ sung origin Admin vào danh sách `CORS_ORIGINS`. Khi biến này chưa được đặt, profile cho phép `http://localhost:3000` và `http://localhost:5173` cho frontend local cùng với `http://localhost:3001`. Các môi trường khác dùng danh sách `CORS_ORIGINS` hiện có, mặc định là `http://localhost:3000`. Khai báo origin chính xác theo scheme, hostname và cổng. CORS hỗ trợ GET, POST, PUT, PATCH, DELETE, OPTIONS và các header Authorization, Content-Type, Accept.

## MongoDB Atlas cho môi trường phát triển

Profile `atlas` dùng Spring Data MongoDB để kết nối tới `dineaura_dev`. Đặt `MONGODB_URI` trong môi trường của backend bằng URI `mongodb+srv://` mà backend Express dùng cho `CONNECTION_STRING`. Spring Boot đọc biến môi trường trực tiếp. `.env.example` là file mẫu.

Trong PowerShell ở thư mục dự án, nhập URI qua lời nhắc ẩn và chạy backend:

```powershell
$env:MONGODB_URI = [System.Net.NetworkCredential]::new('', (Read-Host 'MongoDB Atlas URI' -AsSecureString)).Password
$env:SPRING_PROFILES_ACTIVE = 'dev,atlas'
.\mvnw.cmd spring-boot:run
```

Profile `dev` bật CORS cho Admin Frontend. Trong terminal thứ hai, chạy `npm.cmd run dev` từ `admin-fe`, rồi mở `http://localhost:3001`.

Trước lần chạy đầu, tạo file cấu hình riêng cho máy từ file mẫu. Vite không đọc `.env.example`, và các file `.env.*.local` không được commit (đã có trong `.gitignore`):

```powershell
Copy-Item admin-fe\.env.example admin-fe\.env.development.local
```

File này cần `VITE_API_BASE_URL` (backend) và `VITE_CUSTOMER_BASE_URL` (Customer Frontend, dùng để tạo mã QR bàn). Sửa giá trị trong file nếu máy bạn chạy cổng khác.

Xem trạng thái MongoDB tại `http://localhost:3800/actuator/health/readiness`. Sau khi khởi động lại Windows, nhập lại URI trong terminal backend nếu phiên chạy chưa được cấp biến môi trường.

Để xác minh Atlas từ backend, chạy lệnh sau trong terminal đã đặt `MONGODB_URI`:

```powershell
.\mvnw.cmd '-Dtest=MongoAtlasCheck' test
```

Lệnh gửi `ping` và đọc tối đa một document `branches` qua `MongoTemplate`. Kết quả chỉ hiển thị trạng thái, còn dữ liệu trả về được dùng để kiểm tra mapping `Branch`. Có thể dùng tài khoản Atlas có quyền `read` trên `dineaura_dev` để chạy phép kiểm tra. Nếu bị timeout, kiểm tra IP Access List của cluster và quyền của database user.

## MongoDB và kiểm thử phục hồi

- URI mặc định là `mongodb://localhost:27017/dineaura`. Đặt `MONGODB_URI` để đổi URI hoặc ghi đè các tùy chọn driver.
- Spring Boot quản lý một MongoClient và pool kết nối. Driver kiểm tra server mỗi 2 giây, chờ chọn server tối đa 3 giây, mở socket tối đa 2 giây, chờ đọc socket hoặc chờ pool tối đa 3 giây mỗi giai đoạn. Đây là các giới hạn riêng, có thể cộng dồn nếu thao tác phải thử lại.
- Driver retry các thao tác đọc được hỗ trợ khi gặp lỗi tạm thời. Retry ghi áp dụng cho thao tác đủ điều kiện trên replica set hoặc sharded cluster. Backend không tự phát lại request ghi và không tạo client khác khi server khởi động lại.
- MongoDB chưa chạy hoặc ngừng lâu sẽ làm health và readiness trả HTTP 503, còn liveness phản ánh tiến trình ứng dụng. Mạng gián đoạn ngắn có thể phục hồi trong lần retry của driver. Server phản hồi chậm sẽ bị giới hạn bởi timeout đọc socket. Timeout chỉ cho biết ứng dụng không kết nối hoặc đọc được trong thời hạn, nên cần log hệ điều hành hoặc MongoDB để phân biệt server bị tắt với lỗi mạng.
- Lần đăng ký tạo index unique khai báo trên email nếu chưa có. Việc này diễn ra trước khi ghi user để ứng dụng có thể khởi động khi MongoDB đang tắt.

Chạy kiểm thử tích hợp với một bản `mongod` cục bộ. Test tự khởi động và dừng tiến trình riêng, dùng port ngẫu nhiên và giữ lại thư mục dữ liệu tạm cùng log MongoDB để kiểm tra khi cần.

```powershell
$env:DINEAURA_TEST_MONGOD = 'C:\path\to\mongod.exe'
.\mvnw.cmd verify
```

Nếu file `mongod` hoặc thư mục dữ liệu MongoDB nằm trong `target/`, dùng `verify` để tránh Maven `clean` xóa chúng.

## Cấu trúc thư mục

```
src/main/java/com/dineaura
├── DineauraApplication.java     # Điểm khởi động
├── config/                      # Cấu hình chung (AppProperties, Swagger)
├── security/                    # JWT, filter xác thực, phân quyền, CORS
├── common/                      # Response chuẩn, exception, phân trang, BaseDocument
├── auth/                        # Đăng ký, OTP, đăng nhập, đổi và quên mật khẩu
│   └── dto/
├── user/                        # Tài khoản, GET/PUT /api/users/me
├── branch/ table/ …             # WF2: chi nhánh, phòng, bàn, trạng thái bàn
├── menu/ payment/               # WF3: thực đơn, thanh toán, doanh thu
├── customer/ order/             # WF4: khách gọi món, đơn hàng, bếp
└── inventory/                   # WF5: kho nguyên liệu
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
{ "code": 404, "success": false, "message": "...", "data": null, "errorCode": "USER_NOT_FOUND" }
```

- Id trả về cả `_id` lẫn `id` (frontend đọc được cả hai).
- Danh sách có phân trang: dùng `PageResult` và `ApiResponse.page(...)`.
- Field boolean đặt tên `isActive`, `isVerified`... `lombok.config` sinh `getIsActive()`
  nên JSON giữ đúng tên `isActive`.
- Khoá ngoại lưu dạng ObjectId: `@Field(targetType = FieldType.OBJECT_ID) String restaurantId;`

## Xác thực và phân quyền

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

## Realtime (Socket.IO)

- Server `socket.io-server-java` chạy **trong Tomcat, chung port với API** tại `/socket.io/` (giống backend Express cũ),
  tương thích `socket.io-client` v4. Frontend trỏ socket tới đúng URL API: `http://localhost:3800`.
- Long-polling đi qua servlet `/socket.io/*`, websocket qua endpoint Jakarta WebSocket `/socket.io/` (`realtime/SocketConfig`).
- Kết nối: `io(url, { auth: { token } })` với access token nhân viên hoặc `guestToken` của khách.
  Token sai / hết hạn -> `connect_error`; token hết hạn khi đang kết nối thì server tự ngắt.
- Phòng (`realtime/SocketRooms`): `user:{id}`, `restaurant:{ROLE}:{restaurantId}`, `branch:{ROLE}:{branchId}`, `session:{sessionId}`.
- Tên sự kiện giữ như backend cũ (`realtime/SocketEvents`): `order:create`, `order:update`,
  `staff:call`, `task-notif:created`... Giỏ hàng chung của bàn đồng bộ bằng `cart:updated`; client không gửi sự kiện, mọi thay đổi đi qua API.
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
