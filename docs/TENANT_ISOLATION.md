# Cách ly dữ liệu nhà hàng (tenant isolation)

Tài liệu bàn giao Sprint 1, ID 4 (S-08, S-14).

## Từ JWT tới phạm vi nhà hàng

1. `JwtAuthFilter` kiểm tra chữ ký, thời hạn và loại access token. Filter lấy `sub` để đọc tài khoản đang hoạt động từ MongoDB rồi gắn `AuthUser` vào Spring Security.
2. `CurrentUser` lấy ID, role, nhà hàng và chi nhánh từ principal. JWT cũng có claim `role`, `restaurantId` và `branchId`. Quyền sử dụng giá trị mới đọc từ MongoDB, nhờ đó thay đổi phân công có hiệu lực ở request tiếp theo dù JWT cũ vẫn còn hạn.
3. Khi handler hoặc service gọi `TenantService`, `TenantResolver` xác minh phân công và lưu `TenantContext` bất biến vào thuộc tính của request. Context chứa `userId`, `role`, `scope`, `restaurantId` và tập `branchIds` được phân công trực tiếp. Với Owner, dùng `getAccessibleBranchIds()` để lấy danh sách chi nhánh thuộc nhà hàng.
4. `TenantAccessChecker` gọi `TenantQueries` với các điều kiện MongoDB phù hợp, rồi xác minh các liên kết cha–con. `ApiException` đi qua `GlobalExceptionHandler` và định dạng `ApiResponse` hiện có.

Context được tạo khi cần, nên tài khoản mới đăng ký có thể dùng `/api/users/me` trong lúc chờ tạo nhà hàng. Context gắn với vòng đời HTTP. Job nền cần nhận phạm vi đã được xác thực thông qua luồng riêng của job.

## Quyền theo vai trò

| Role | Phạm vi và cách kiểm tra |
| --- | --- |
| `ADMIN` | Phạm vi nền tảng. Endpoint quản trị phải kiểm tra role và gọi `validateAdminResourceAccess`. Checker ghi log lần yêu cầu và lần cấp quyền với ID quản trị viên, loại và ID tài nguyên. Module quản trị ghi thêm hành động và kết quả thực thi của nghiệp vụ. |
| `OWNER` | `User.restaurantId` phải trỏ tới nhà hàng có `Restaurant.ownerId` bằng ID đang đăng nhập. Tài khoản cũ thiếu liên kết được nhận diện nếu MongoDB có đúng một nhà hàng sở hữu. Owner được truy cập các chi nhánh còn tồn tại của nhà hàng và nhân sự thuộc nhà hàng. |
| `MANAGER` | Phải có `User.restaurantId` hợp lệ và xuất hiện trong `managerIds` của từng chi nhánh được giao. Các phân công được lọc theo nhà hàng và trạng thái xóa của chi nhánh. Có thể quản lý nhân sự STAFF/KDS thuộc chi nhánh được phân công nếu endpoint có quyền tương ứng. |
| `STAFF` | `User.branchId` phải trỏ tới chi nhánh còn tồn tại trong `User.restaurantId`. Role của endpoint quyết định thao tác cụ thể trong chi nhánh đó. |
| `KDS` | Dùng cùng nguồn phân công chi nhánh như STAFF. API bếp gọi `validateKitchenBranchAccess` rồi tiếp tục với truy vấn đơn hoặc dữ liệu bếp đã lọc theo cùng chi nhánh. |
| `CUSTOMER` | Role và GuestSession chưa có trong backend hiện tại. WF3 cần xây dựng cơ chế xác thực khách trước khi cấp quyền truy cập tenant. |

Đọc hồ sơ cá nhân dựa trên ID đã xác thực. Chỉnh `managerIds` là thao tác riêng. `validateManagerAssignment(branchId, managerId)` yêu cầu Owner, chi nhánh thuộc nhà hàng và đích là Manager đang hoạt động trong cùng nhà hàng. Khi lưu, module phải dùng cập nhật theo trường với điều kiện ID chi nhánh và ID nhà hàng. Khi vai trò hoặc nhà hàng của Manager thay đổi, module cấp quyền phải dọn các phân công cũ.

## API nội bộ

- `getCurrentUserId()`, `getCurrentRole()` đọc principal. `currentContext()` và `getCurrentRestaurantId()` yêu cầu phạm vi hợp lệ. ADMIN chọn tài nguyên thông qua luồng quản trị.
- `getAccessibleBranchIds()` cung cấp điều kiện lọc cho danh sách theo phạm vi. Quyền đọc danh sách vẫn thuộc về nghiệp vụ gọi hàm.
- `validateRestaurantAccess(id)` kiểm tra quyền Owner trên tài nguyên gốc. `validateBranchAccess(id)` kiểm tra chi nhánh cho Owner, Manager hoặc Staff.
- `validateResourceAccess(id, type)` hỗ trợ `RESTAURANT`, `BRANCH`, `ROOM`, `TABLE` và `USER`. `TenantAccessChecker.canAccessResource` cung cấp dạng boolean.
- `requireBranch(id)`, `requireRoom(id)`, `requireTable(id)` trả document đã qua truy vấn tenant và kiểm tra liên kết. Dùng DTO với các trường được phép trả về.
- `validateKitchenBranchAccess`, `validateManagerAssignment` và `validateAdminResourceAccess` dành cho các thao tác tương ứng.

Branch phải thuộc Restaurant. Room phải có đúng Restaurant và Branch. Table phải có đúng Restaurant, Branch và Room, trong đó Room cũng phải thuộc cặp Restaurant/Branch đó. Tài nguyên ngoài phạm vi, không tồn tại trong phạm vi hoặc có liên kết sai đều trả HTTP 403 với `FORBIDDEN`. JWT thiếu, sai hoặc hết hạn trả HTTP 401. Các lỗi kết nối MongoDB đi qua cơ chế xử lý 503 hiện có.

## Ví dụ controller, service và repository

Ví dụ dành cho WF2 khi triển khai endpoint của họ. Khai báo role ở ranh giới nghiệp vụ để Staff chỉ được dùng những thao tác được cấp:

```java
@GetMapping("/api/tables/{tableId}")
@PreAuthorize("hasAnyRole('OWNER','MANAGER')")
public ResponseEntity<Map<String, Object>> table(@PathVariable String tableId) {
    return ApiResponse.ok(tableService.getTable(tableId));
}
```

Service sử dụng kiểm tra dùng chung và trả DTO:

```java
public TableSummary getTable(String tableId) {
    Table table = tenants.requireTable(tableId);
    return new TableSummary(table.getId(), table.getName(), table.getCapacity());
}
```

Với URL có cả `branchId` và `tableId`, đối chiếu chi nhánh trên document đã xác minh với chi nhánh trên URL. Với create, lấy các khóa ngoại từ cha đã xác minh. Với update/delete, đưa toàn bộ khóa phạm vi vào chính lệnh ghi:

```java
Table table = tenants.requireTable(tableId);
Query filter = Query.query(Criteria.where("id").is(table.getId())
        .and("restaurantId").is(table.getRestaurantId())
        .and("branchId").is(table.getBranchId())
        .and("roomId").is(table.getRoomId()));
UpdateResult result = mongo.updateFirst(filter, Update.update("name", validatedName), Table.class);
if (result.getMatchedCount() == 0) {
    throw ApiException.forbidden("Ban khong co quyen truy cap tai nguyen nay.");
}
```

Repository kiểu Spring Data có thể dùng `findByIdAndRestaurantIdAndBranchId` cho dữ liệu theo chi nhánh và `findByIdAndOwnerId` cho nhà hàng của Owner. Khi liệt kê, lọc theo `restaurantId` và tập `branchIds` từ server. Áp dụng cùng điều kiện cho count, phân trang và các aggregation. Các biểu thức truy vấn cần ánh xạ khóa ngoại theo `FieldType.OBJECT_ID` của model hiện có.

`UserService` là ví dụ đang chạy. `GET/PUT /api/users/me` lấy user ID từ `TenantService.getCurrentUserId()`. PUT cập nhật từng trường hồ sơ để giữ các phân công có thể đang được tác vụ quản trị cập nhật đồng thời.

## Ví dụ request

Với endpoint bảng ở trên, Manager của A1 gửi `GET /api/tables/{tableA1}` với access token hợp lệ sẽ nhận 200. Cùng token đó với `GET /api/tables/{tableA2}` nhận 403 nếu Manager chưa được phân công A2. Một bảng tham chiếu phòng thuộc A2, dù bản thân ghi A1, cũng nhận 403. Thiếu token nhận 401. Các URL bảng ở đây minh họa cách tích hợp cho WF2.

## Cách các workflow sử dụng

| Workflow | Cách áp dụng |
| --- | --- |
| WF1 | Restaurant và Subscription dùng phạm vi Owner. Luồng onboarding lần đầu dùng ID đã xác thực và kiểm soát quyền sở hữu khi tạo liên kết. Quản trị nền tảng dùng guard ADMIN rõ ràng và ghi nhật ký thao tác. |
| WF2 | Branch, Room và Table dùng các hàm `require*`. Menu và Category lọc theo phạm vi nhà hàng hoặc chi nhánh theo mô hình nghiệp vụ. Gán Manager qua guard phân công riêng. |
| WF3 | Xác thực thông tin QR và phiên lưu server, kiểm tra hạn, thu hồi, ràng buộc với khách và quan hệ Restaurant–Branch–Table. Lấy các ID đã xác thực từ phiên để giới hạn Customer Order, Guest và AI Conversation. |
| WF4 | Kiểm tra vai trò và chi nhánh cho Staff, Order và Task Notification. Luồng KDS xác minh chi nhánh bếp và lọc Order/OrderItem theo nhà hàng, chi nhánh và trạng thái bếp được phép. |
| WF5 | Payment, Invoice và Report lọc từ request đầu tiên cho đến các truy vấn tổng hợp. Kiểm tra Order và Invoice cùng nhà hàng/chi nhánh trước khi ghi hoặc trả kết quả. |

Các lỗi cần tránh gồm dùng `findById` hoặc `findAll` không giới hạn trong nghiệp vụ tenant, lấy tenant từ body/header, ghi toàn bộ document từ DTO, cho phép chuyển khóa ngoại tenant và trả trực tiếp document chứa dữ liệu nội bộ. Nếu nghiệp vụ cho phép đổi quan hệ trong cùng tenant, phải xác minh lại toàn bộ chuỗi cha–con. Với thao tác thay đổi nhiều document, thiết kế transaction hoặc điều kiện cập nhật đồng thời phù hợp để bảo toàn liên kết.

## Chạy kiểm thử

```powershell
$env:DINEAURA_TEST_MONGOD = 'C:\path\to\mongod.exe'
.\mvnw.cmd clean verify
```

Các kiểm thử tích hợp tự chạy `mongod` với cổng ngẫu nhiên và thư mục tạm. Bộ tenant dùng database `dineaura_tenant_test`. Khi thiếu `DINEAURA_TEST_MONGOD`, Maven báo các test cần MongoDB là skipped. Dùng bản sao mã nguồn để chạy `clean` nếu `target/` đang chứa dữ liệu MongoDB cục bộ cần giữ.
