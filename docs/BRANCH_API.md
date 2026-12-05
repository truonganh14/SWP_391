# Branch Management API

Sprint 1 · ID 6 · Backend mặc định tại `http://localhost:3800`

| Phương thức | Đường dẫn | Role | Kết quả |
| --- | --- | --- | --- |
| GET | `/api/branches/` | OWNER, MANAGER | `200`, danh sách chi nhánh trong phạm vi |
| POST | `/api/branches/` | OWNER | `201`, chi nhánh mới |
| POST | `/api/branches/managers` | OWNER | `200`, xác nhận phân công |
| GET | `/api/branches/{id}` | OWNER, MANAGER | `200`, chi tiết chi nhánh |
| PUT | `/api/branches/{id}` | OWNER, MANAGER | `200`, chi nhánh đã cập nhật |
| DELETE | `/api/branches/{id}` | OWNER | `200`, xác nhận xóa mềm |
| PUT | `/api/branches/{id}/status` | OWNER | `200`, xác nhận trạng thái đã lưu |

Gửi `Authorization: Bearer <accessToken>` với mọi request và `Content-Type: application/json` khi có body. Hai endpoint danh sách và tạo dùng dấu `/` cuối URL. Danh sách trả mảng, theo API Express, và không có tham số phân trang. API quản trị trong Express dùng nhóm route riêng `/api/admin/branches`. Các route nghiệp vụ trên cấp quyền cho OWNER và MANAGER theo bảng. [Router Express](https://github.com/dineaura/dineaura-be/blob/main/routers/api/branch.route.js) · [Router Admin Express](https://github.com/dineaura/dineaura-be/blob/main/routers/api/admin/branch.admin.route.js) · [OpenAPI cũ](https://github.com/dineaura/dineaura-main-fe/blob/main/swagger-output.json)

## Model và phạm vi tenant

`branches` dùng ObjectId cho `_id`, `restaurantId` và phần tử của `managerIds`. Model lưu tên, địa chỉ, điện thoại, lịch `openningHours`, tài khoản ngân hàng nhúng, `isActive`, `isDeleted`, `isSeed` và timestamp. Response dùng DTO, trả cả `id` và `_id` dưới dạng chuỗi. GET danh sách trả `managerIds` dưới dạng các đối tượng `{_id, name, phone, role}` cùng tenant. POST tạo, GET chi tiết và PUT cập nhật trả `managerIds` dưới dạng chuỗi ID. DTO ngân hàng chỉ trả `bankName` và `accountName`. [Model Branch Express](https://github.com/dineaura/dineaura-be/blob/main/models/Branch.js)

JWT filter đọc lại tài khoản từ MongoDB và ID 4 xác thực tenant. OWNER thao tác trong Restaurant mình sở hữu. MANAGER thấy các chi nhánh được giao qua `Branch.managerIds`. Truy vấn Manager ràng buộc cả Restaurant và phân công hiện tại. ID chi nhánh hợp lệ nhưng ngoài phạm vi, đã xóa hoặc không tồn tại đều trả cùng mã `404 BRANCH_NOT_FOUND`. Các trường ngoài DTO, gồm `restaurantId`, `id`, `_id`, `managerIds`, `userId`, timestamp và cờ hệ thống, được bỏ qua. `branchId` và `managerId` trong API phân công đều được kiểm tra. [Tenant Isolation](TENANT_ISOLATION.md)

## Tạo và cập nhật

POST lấy Restaurant từ tenant đã xác thực, kiểm tra Restaurant hoạt động, quyền gói, hạn mức và tên trùng. Chi nhánh mới hoạt động, chưa xóa, có danh sách Manager rỗng và nhận timestamp từ MongoDB auditing. Nếu thiếu cấu hình ngân hàng tùy chỉnh, POST dùng tài khoản mặc định của Restaurant.

POST và PUT dùng chung quy tắc tên duy nhất theo Restaurant lấy từ phiên xác thực. Backend bỏ khoảng trắng ở đầu và cuối, sau đó so sánh tên chính xác và phân biệt chữ hoa với chữ thường như trước. Tên đã dùng ở Restaurant khác được phép. Chi nhánh đã xóa mềm vẫn giữ tên theo quy tắc POST hiện hành. PUT giữ nguyên tên của chính chi nhánh và các lần cập nhật bỏ qua trường tên vẫn hoạt động, kể cả khi dữ liệu cũ đã có tên trùng. Khi tạo hoặc đổi sang tên của chi nhánh khác trong cùng Restaurant, API trả `409 DUPLICATE_BRANCH` với thông báo `A branch already has this name.`

| Trường | Kiểm tra |
| --- | --- |
| `name`, `address` | Chuỗi không trắng. Bắt buộc khi tạo. |
| `phone` | Chuỗi số điện thoại, hỗ trợ dấu `+` đầu chuỗi và dấu phân cách phổ biến giữa các chữ số. Bắt buộc khi tạo. Router Branch Express chỉ kiểm tra trường bắt buộc, nên định dạng cụ thể do API Java kiểm tra. |
| `openningHours` | Mảng không rỗng khi tạo. Tên ngày tiếng Anh như `Monday`. Giờ theo 24h như `9:00` hoặc `09:00`. Đây là chính tả trường trong API cũ. |
| `customBankAccount` | tùy chọn, chỉ OWNER. Nhận `bankName`, `accountName`, `accountNumber`. Secret Casso, PIN và metadata mã hóa nằm ngoài DTO. |

PUT cập nhật từng trường được gửi. Trường bỏ qua hoặc gửi `null` giữ giá trị hiện tại. Mảng lịch rỗng khi PUT cũng giữ lịch cũ, theo Express. MANAGER cập nhật được tên, địa chỉ, điện thoại và giờ mở cửa của chi nhánh được phân công. Lệnh cập nhật ngân hàng của OWNER giữ các trường ngân hàng đang lưu nếu body bỏ qua. Backend chỉ cập nhật các trường được phép và `updatedAt`. [Controller Express](https://github.com/dineaura/dineaura-be/blob/main/controllers/branch.controller.js) · [Validation giờ Express](https://github.com/dineaura/dineaura-be/blob/main/helpers/index.js)

## Phân công, khóa và xóa mềm

- **Phân công.** Gửi `{"branchId":"6748762d9758a962e4dfbd81","managerId":"6748762d9758a962e4dfbd82"}`. ID 4 kiểm tra Manager đang hoạt động và cùng tenant. MongoDB thêm phân công bằng một cập nhật có điều kiện, trả `409 MANAGER_ALREADY_ASSIGNED` nếu đã có. `Branch.managerIds` là nguồn phân công nhiều chi nhánh. Java giữ `User.branchId` nguyên vì ID 4 dùng liên kết đó cho STAFF và KDS. Thao tác phân công dùng tài khoản sẵn có.
- **Khóa hoặc mở.** Gửi `{"isActive":false}` để khóa hoặc `{"isActive":true}` để mở. API chỉ cập nhật `isActive` và timestamp trên chi nhánh. Yêu cầu lặp với cùng trạng thái thành công. Theo Express, khi chuyển sang hoạt động, backend kiểm tra số bản ghi `isActive:true` với hạn mức của gói. Chi nhánh bị khóa vẫn xuất hiện trong danh sách quản lý và chiếm một suất tạo. Cờ Room, Table và dữ liệu liên quan được giữ nguyên.
- **Xóa mềm.** DELETE giữ document và đặt `isDeleted:true`. Backend kiểm tra dữ liệu liên quan trong cùng nhà hàng gồm Room, Table, tài khoản gắn chi nhánh, Order, Payment, phiên khách, menu chi nhánh, bản ghi hết món và thông báo tác vụ. Nếu có bản ghi liên quan, trả `409 BRANCH_HAS_DEPENDENCIES`. Chi nhánh đã xóa bị loại khỏi các API quản lý. Phân công lưu trên document được giữ để bảo toàn lịch sử.

Controller Express cập nhật `User.branchId` khi phân công và kiểm tra quota nhân sự. ID 4 của Java phân công qua `Branch.managerIds`, còn Task 6 chỉ phân công người dùng đã tồn tại, nên API Java không cập nhật `User.branchId` hoặc dùng quota tạo nhân sự. Xóa mềm Java kiểm tra dữ liệu liên quan theo yêu cầu Task 6. Ảnh hưởng của khóa đối với các luồng vận hành ngoài API quản lý cần được xác nhận theo RO01a–c. [Controller Express](https://github.com/dineaura/dineaura-be/blob/main/controllers/branch.controller.js)

## Subscription và ghi đồng thời

Mỗi thao tác dùng `restaurants.subscriptionId` và `subscriptionExpireTime` từ MongoDB. Gói tương ứng trong `subscriptions` phải còn hạn và có `manage_branch` trong `allowedRightKeys`. Model gói Express dùng liên kết và hạn trên Restaurant để thể hiện hiệu lực, không có cờ trạng thái riêng. POST và chuyển sang hoạt động đọc `numberOfBranch` từ gói. Hạn mức phải là số nguyên không âm do dữ liệu gói quy định. ID 5 tạo Restaurant với subscription rỗng, vì vậy cần có gói đã cấp trước khi gọi các endpoint Branch. Hành vi demo seed của Express không nằm trong luồng quản lý thông thường Java. [Model Subscription Express](https://github.com/dineaura/dineaura-be/blob/main/models/Subscription.js) · [Middleware quyền gói](https://github.com/dineaura/dineaura-be/blob/main/middlewares/rightMiddleware.js) · [API Subscription Express](https://github.com/dineaura/dineaura-be/blob/main/routers/api/subscription.route.js)

POST áp dụng điều kiện đếm của Express. Chỉ bản ghi đồng thời có `isDeleted:true` và `isActive:false` được loại khỏi quota. Do đó, xóa một chi nhánh vẫn mang cờ hoạt động sẽ giữ suất theo công thức cũ. `Restaurant.numberOfBranches` được đồng bộ từ kết quả đếm sau thao tác thay đổi. Quyết định hạn mức luôn đọc collection `branches`. Chưa xác minh được văn bản BR-05 về chính sách chính thức, và chưa tìm thấy RO01 hay RO01a–c. [Controller Express](https://github.com/dineaura/dineaura-be/blob/main/controllers/branch.controller.js)

MongoDB standalone dùng collection `branch_mutation_locks` để tuần tự hóa tạo, cập nhật có gửi tên, đổi trạng thái và xóa theo từng Restaurant giữa các instance Java. Với POST và PUT có tên, kiểm tra trùng và ghi dữ liệu nằm trong cùng phạm vi khóa. Nếu phải chờ quá ba giây do khóa bận, API trả `409 BRANCH_MUTATION_BUSY`. Khóa không hết hạn tự động để tránh hai instance đồng thời ghi khi một lệnh chạy lâu. Nếu tiến trình dừng giữa chừng, quản trị viên cần xác nhận thao tác giữ khóa đã thực sự kết thúc trước khi giải phóng đúng bản ghi khóa theo `_id` và `token`. Nếu ghi Branch thành công nhưng bộ đếm chưa đồng bộ, lần ghi thành công tiếp theo tính lại từ collection. Các luồng khác nếu ghi trực tiếp vào collection `branches` cần dùng cùng cơ chế phối hợp để bảo đảm tên duy nhất và duy trì hạn mức. FIX-02 giữ dữ liệu cũ và chưa tạo unique index. Bước đó cần kiểm kê và xử lý nhóm tên trùng trước. Các luồng tạo dữ liệu con cần phối hợp quyền ghi theo Branch khi được tích hợp.

### Điều kiện bổ sung unique index

Controller Express cũ kiểm tra tên khi tạo bằng cặp `(restaurantId, name)` trên toàn bộ chi nhánh của Restaurant, gồm cả chi nhánh đã xóa mềm. [Controller Express](https://github.com/dineaura/dineaura-be/blob/main/controllers/branch.controller.js)

Unique index trên `(restaurantId, name)` cần bao gồm cả chi nhánh đã xóa mềm vì các bản ghi đó vẫn giữ tên. Partial index chỉ áp dụng cho chi nhánh chưa xóa sẽ bỏ sót xung đột giữa chi nhánh đang dùng và chi nhánh đã xóa. Trước khi triển khai index, cần kiểm tra index hiện có và nhóm trùng theo cặp khóa trong dữ liệu thực tế, bao gồm bản ghi đã xóa mềm và bản ghi thiếu trường. Việc xử lý các nhóm trùng cần được quyết định trước khi tạo index. Khi đưa index vào sử dụng, backend cần ánh xạ lỗi trùng từ index này sang `409 DUPLICATE_BRANCH`. [MongoDB Unique Indexes](https://www.mongodb.com/docs/manual/core/index-unique/)

FIX-01 cần duy trì quyền sở hữu độc quyền trong suốt bước kiểm tra và ghi, kể cả khi một tiến trình bị chậm hoặc phải phục hồi sau sự cố. Cơ chế giải phóng khóa phải tiếp tục xác thực token của tiến trình giữ khóa.

## Ví dụ cho frontend

Tạo chi nhánh bằng `POST /api/branches/`.

```json
{
  "name": "Riverside",
  "address": "18 Nguyen Hue",
  "phone": "0901234567",
  "openningHours": [{"dayOfWeek": "Monday", "openTime": "09:00", "closeTime": "18:00"}]
}
```

`201 Created`

```json
{
  "code": 201,
  "success": true,
  "message": "Branch created successfully!",
  "data": {
    "id": "6748762d9758a962e4dfbd81",
    "_id": "6748762d9758a962e4dfbd81",
    "restaurantId": "6748762d9758a962e4dfbd80",
    "managerIds": [],
    "name": "Riverside",
    "address": "18 Nguyen Hue",
    "phone": "0901234567",
    "openningHours": [{"dayOfWeek": "Monday", "openTime": "09:00", "closeTime": "18:00"}],
    "customBankAccount": null,
    "isActive": true,
    "isDeleted": false,
    "isSeed": false,
    "createdAt": "2026-12-05T10:00:00Z",
    "updatedAt": "2026-12-05T10:00:00Z"
  }
}
```

Dùng GET danh sách để hiển thị trang quản lý, và GET chi tiết để điền form chỉnh sửa. PUT chỉnh trường vận hành bằng body như `{"phone":"0909999999"}`. Với phân công, đổi trạng thái và xóa, response trả `data:null`. Tải lại danh sách hoặc chi tiết sau khi nhận xác nhận. Frontend xử lý lỗi qua `errorCode` ổn định thay vì so khớp `message`.

| HTTP | `errorCode` |
| --- | --- |
| 400 | `BAD_REQUEST`, `VALIDATION_ERROR`, `INVALID_ID` |
| 401 | `NOT_LOGGED_IN`, `INVALID_TOKEN`, `TOKEN_EXPIRED`, `USER_NOT_FOUND` |
| 403 | `FORBIDDEN`, `ACCOUNT_BANNED` |
| 404 | `BRANCH_NOT_FOUND`, `RESTAURANT_NOT_FOUND` |
| 409 | `SUBSCRIPTION_NOT_FOUND`, `SUBSCRIPTION_INVALID`, `SUBSCRIPTION_EXPIRED`, `MAX_BRANCHES_REACHED`, `RESTAURANT_INACTIVE`, `DUPLICATE_BRANCH`, `MANAGER_ALREADY_ASSIGNED`, `BRANCH_HAS_DEPENDENCIES`, `BRANCH_MUTATION_BUSY` |
| 500 | `INTERNAL_SERVER_ERROR` |
| 503 | `DATABASE_UNAVAILABLE` |

```json
{"code":409,"success":false,"message":"The subscription branch limit has been reached.","data":null,"errorCode":"MAX_BRANCHES_REACHED"}
```

Swagger UI tại `/swagger-ui/index.html` có nhóm **Branch**. Chọn **Authorize** và nhập access token. JSON tại `/api-docs` chứa schema, mã lỗi và ví dụ.

## Kiểm thử

```powershell
$env:DINEAURA_TEST_MONGOD = 'C:\path\to\mongod.exe'
.\mvnw.cmd verify
```

Integration test khởi động MongoDB trên cổng ngẫu nhiên và database `dineaura_branch_test`. Kiểm thử đồng thời sử dụng hai instance Java với cùng MongoDB kiểm thử. Khi thiếu `DINEAURA_TEST_MONGOD`, JUnit bỏ qua các bài cần MongoDB. Hãy chạy trong worktree hoặc bản sao mã nguồn khi thư mục `target/` của workspace đang chứa binary hoặc dữ liệu MongoDB cần giữ.
