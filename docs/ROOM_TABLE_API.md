# API quản lý phòng và bàn

Sprint 1 · ID 7 · Backend mặc định tại `http://localhost:3800`

## Xác thực và phân quyền

Gửi `Authorization: Bearer <accessToken>` cho mọi request và `Content-Type: application/json` khi có body. Owner chỉ truy cập nhà hàng sở hữu. Manager truy cập các chi nhánh có tài khoản của mình trong `Branch.managerIds`. Staff chỉ thao tác trên `User.branchId` đã xác minh. Admin và KDS dùng quyền riêng của các module tương ứng.

Owner và Manager cần gói còn hạn có `manage_room` hoặc `manage_table` tương ứng. Staff dùng các quyền theo endpoint như Express. Hai API danh sách Room hỗ trợ Owner theo yêu cầu ID 7. Manager cũng có thể dùng danh sách theo chi nhánh được phân công. Mỗi route kiểm tra role, mỗi thao tác kiểm tra chuỗi liên kết nhà hàng, chi nhánh, phòng và bàn. ID từ client chỉ dùng để chọn tài nguyên. [Phân quyền Room Express](https://github.com/dineaura/dineaura-be/blob/main/routers/api/room.route.js) · [Phân quyền Table Express](https://github.com/dineaura/dineaura-be/blob/main/routers/api/table.route.js) · [Tenant isolation](TENANT_ISOLATION.md)

## Phòng (Room)

| Method | Endpoint | Quyền | Request | `data` |
| --- | --- | --- | --- | --- |
| GET | `/api/rooms/` | Owner, Manager, Staff | Query `branchId` tùy chọn | Danh sách phòng |
| POST | `/api/rooms/` | Owner, Manager | `{branchId, name}` | Phòng mới, HTTP 200 |
| GET | `/api/rooms/{branchId}` | Owner, Manager | ID chi nhánh | Danh sách phòng |
| PUT | `/api/rooms/{roomId}` | Owner, Manager | `{name}` | Phòng đã đổi tên |
| PUT | `/api/rooms/{roomId}/deactive` | Owner, Manager | ID phòng | Phòng với `isActive: false` |
| PUT | `/api/rooms/{roomId}/active` | Owner, Manager | ID phòng | Phòng với `isActive: true` |
| PUT | `/api/rooms/bulk-deactive` | Owner, Manager | `{roomIds}` | Số bản ghi được khớp và thay đổi |

POST xác minh chi nhánh đang hoạt động, đặt `numberOfTable: 0` và `isActive: true`. Manager được phân công đúng một chi nhánh có thể bỏ qua `branchId`. Manager được phân công nhiều chi nhánh cần gửi ID cụ thể. Các API danh sách trả cả phòng đang tắt. Thao tác bật/tắt chỉ ghi trạng thái phòng. [Controller Room Express](https://github.com/dineaura/dineaura-be/blob/main/controllers/room.controller.js)

## Bàn (Table)

| Method | Endpoint | Quyền | Request | `data` |
| --- | --- | --- | --- | --- |
| GET | `/api/tables/` | Owner, Manager, Staff | Query `branchId` tùy chọn | Nhóm `{id, roomName, numberOfTable, tables}` |
| POST | `/api/tables/` | Owner, Manager | `{roomId, name, capacity, branchId?}` | Bàn mới, HTTP 201 |
| GET | `/api/tables/{roomId}` | Owner, Manager, Staff | ID phòng | Danh sách bàn phẳng |
| PUT | `/api/tables/{tableId}` | Owner, Manager | `{name?, capacity?, roomId?, isActive?}` | Bàn đã cập nhật |
| PUT | `/api/tables/change-room` | Owner, Manager | `{roomId, tableIds}` | Số bản ghi được khớp và thay đổi |
| PUT | `/api/tables/change-availability` | Owner, Manager, Staff | `{tableId, isAvailable}` | Bàn đã cập nhật |
| PUT | `/api/tables/transfer-session` | Owner, Manager, Staff | `{tableId, guestSessionId, targetTableId}` | `{sessionId, fromTableId, tableId, tableName}` |
| PUT | `/api/tables/{tableId}/deactive` | Owner, Manager, Staff | ID bàn | Bàn với `isActive: false` |
| PUT | `/api/tables/{tableId}/active` | Owner, Manager, Staff | ID bàn | Bàn với `isActive: true` |
| PUT | `/api/tables/bulk-deactive` | Owner, Manager | `{tableIds}` | Số bản ghi được khớp và thay đổi |
| PUT | `/api/tables/{tableId}/priority` | Owner, Manager, Staff | `{priority}` | Phiên khách vừa cập nhật |

POST yêu cầu phòng và chi nhánh đích đang hoạt động. Gửi `branchId` để đối chiếu với phòng nếu giao diện đã chọn chi nhánh. Backend lấy ID nhà hàng và chi nhánh từ phòng đã xác minh. `isActive` và `isAvailable` mặc định là `true`. PUT chỉ áp dụng trường có giá trị. Chuyển phòng bằng PUT đơn hoặc `change-room` cần phòng đích hoạt động trong cùng chi nhánh. Các bản ghi đã có phòng đích được tính vào `matchedCount` và giữ nguyên. [Controller Table Express](https://github.com/dineaura/dineaura-be/blob/main/controllers/table.controller.js)

Gửi `isAvailable: false` để đánh dấu bàn đang được giữ. Khi đổi từ trống sang được giữ, API mở phiên khách nếu chưa có. Khi đổi về `true`, API đóng phiên nếu các đơn trong phiên không còn món khác trạng thái `cancelled`, theo điều kiện trong Express. Bàn, phòng và chi nhánh phải đang hoạt động khi giữ bàn. Bật/tắt riêng cập nhật `isActive`. Các trạng thái được lưu độc lập. [Controller Table Express](https://github.com/dineaura/dineaura-be/blob/main/controllers/table.controller.js) · [OrderItem Express](https://github.com/dineaura/dineaura-be/blob/main/models/OrderItem.js)

`priority` là số hữu hạn lưu trên phiên đang mở trong `guestsessions`. API tạo phiên nếu cần. Danh sách bàn dạng nhóm lấy giá trị từ phiên đang mở và trả `0` nếu chưa có. Nếu dữ liệu cũ có nhiều phiên đang mở cho một bàn, API dùng phiên sớm nhất theo `createdAt`, rồi theo `_id`. [Model GuestSession Express](https://github.com/dineaura/dineaura-be/blob/main/models/GuestSession.js)

## Dữ liệu và thao tác hàng loạt

- `rooms` lưu `_id`, `restaurantId`, `branchId`, `name`, `numberOfTable`, `isActive`, `isSeed`, `createdAt` và `updatedAt`.
- `tables` lưu `_id`, `restaurantId`, `branchId`, `roomId`, `name`, `capacity`, `isAvailable`, `isActive`, `isSeed`, `createdAt` và `updatedAt`.
- Các khóa được lưu dưới dạng BSON ObjectId. DTO trả `id` và `_id` dạng chuỗi. Request chỉ ghi các trường trong DTO. Backend thiết lập thời gian audit và cờ seed.
- `numberOfTable` đếm tất cả bàn có liên kết đúng tới phòng, kể cả bàn đã tắt. Công thức này theo truy vấn danh sách nhóm Express, vốn đếm toàn bộ bàn trong mỗi nhóm. Route bật/tắt Express ghi vào trường `numberOfTables`. Route chuyển hàng loạt Express lấy tổng theo chi nhánh. Java đếm theo phòng từ collection `tables`, đồng bộ bộ đếm chi nhánh sau thao tác tạo/chuyển và dùng dữ liệu hiện tại khi trả danh sách phòng. [Danh sách nhóm và ghi bộ đếm trong Express](https://github.com/dineaura/dineaura-be/blob/main/controllers/table.controller.js)
- Hai API bulk deactivate từ chối ID trùng sau khi chuẩn hóa. `change-room` gộp ID trùng như Express. Tất cả ID được kiểm tra trước khi ghi, và truy vấn ghi lọc theo nhà hàng, chi nhánh và ID đã xác minh. Có thể bao gồm các chi nhánh được cấp quyền trong cùng nhà hàng khi tắt hàng loạt.
- Thay đổi dùng khóa MongoDB theo nhà hàng có sẵn từ ID 6 để tuần tự hóa giữa nhiều instance. MongoDB standalone vẫn ghi theo từng document. Lỗi hạ tầng có thể xảy ra giữa ghi dữ liệu chính và đồng bộ bộ đếm hoặc phiên khách. Gọi lại PUT chuyển phòng giúp đồng bộ lại bộ đếm của cả chi nhánh. Room GET đọc số thực tế. Sau timeout khi POST, tải lại danh sách trước khi gửi lại vì bàn có thể đã được tạo. [MongoDB atomicity](https://www.mongodb.com/docs/manual/core/write-operations-atomicity/)

## Request, response và lỗi

Tên phải có ký tự khác khoảng trắng. Capacity là số nguyên dương. Danh sách ID phải có ít nhất một phần tử. Boolean nhận giá trị JSON `true` hoặc `false`.

```json
{"roomId":"6748762d9758a962e4dfbd82","tableIds":["6748762d9758a962e4dfbd83"]}
```

```json
{"code":200,"success":true,"message":"Success","data":{"matchedCount":1,"modifiedCount":1}}
```

```json
{"code":404,"success":false,"message":"Resource not found in the accessible scope.","data":null,"errorCode":"TABLE_NOT_FOUND"}
```

| HTTP | Điều kiện |
| --- | --- |
| 400 | JSON, ObjectId, trường bắt buộc hoặc giá trị không hợp lệ |
| 401 | Thiếu access token hoặc token không hợp lệ |
| 403 | Role hoặc quyền gói không cho phép |
| 404 | ID không tồn tại trong phạm vi truy cập hoặc liên kết cha sai |
| 409 | Xung đột chi nhánh, trạng thái, đơn còn món, gói hoặc khóa ghi |
| 500 / 503 | Lỗi máy chủ / MongoDB không khả dụng |

Java dùng envelope `ApiResponse` cho mọi route. Client Express cần chuyển `table`, `updatedTable`, `currentSession` và `result` sang `data`. Java trả bộ đếm cho hai thao tác bulk deactivate. So với Express, danh sách bàn cấp nhà hàng chấp nhận bỏ qua `branchId` để liệt kê theo toàn bộ phạm vi được phân công. Tạo bàn yêu cầu phòng hợp lệ theo ID 7. Các bàn Express cũ thiếu phòng hoặc có liên kết sai cần được chuẩn hóa dữ liệu trước khi xuất hiện ở danh sách quản lý. Swagger Express liệt kê 14 route trong phạm vi. Hai thao tác bulk deactivate và route priority có trong router Express và được đưa vào OpenAPI Java. [Swagger Express](https://github.com/dineaura/dineaura-main-fe/blob/main/swagger-output.json) · [Router Room](https://github.com/dineaura/dineaura-be/blob/main/routers/api/room.route.js) · [Router Table](https://github.com/dineaura/dineaura-be/blob/main/routers/api/table.route.js)

## Tích hợp frontend và các việc tiếp theo

- **ID 11**. Lấy phòng bằng `GET /api/rooms/{branchId}` hoặc `GET /api/rooms/?branchId=...`. Dùng `GET /api/tables/{roomId}` cho một phòng, hoặc `GET /api/tables/?branchId=...` cho danh sách bàn đã nhóm. POST tạo từ ID phòng, tên và sức chứa. PUT đơn cập nhật chi tiết. Gửi danh sách ID tới `change-room`, rồi tải lại phòng nguồn và đích. Dùng route trạng thái phù hợp với cờ cần sửa.
- **ID 12**. Dùng ID bàn từ response. Luồng QR cần xác thực chuỗi liên kết và quyền truy cập riêng của khách.
- **ID 17**. Kết hợp API Room với danh sách bàn dạng nhóm để hiển thị cả phòng trống. Đọc hai cờ trạng thái độc lập và lấy ưu tiên phiên từ trường `priority` trên mỗi bàn trong danh sách nhóm.
- Chưa tìm thấy tài liệu RO08, BM01 hoặc BM01a–c. Cần đối chiếu các chính sách ngoài API quản lý, gồm tác động của việc tắt phòng lên các phiên đang mở và quy tắc khóa bàn đang phục vụ. Express chỉ đổi cờ ở các route bật/tắt. Java giữ hành vi đó.

## Swagger và kiểm thử

Mở Swagger UI tại `/swagger-ui/index.html`, chọn **Authorize**, nhập access token. OpenAPI JSON tại `/api-docs` mô tả 17 thao tác, kiểu dữ liệu, ví dụ và mã lỗi. OpenAPI dùng mẫu `/{id}` chung cho GET và PUT có cùng cấu trúc URL. Mô tả từng thao tác cho biết cần ID chi nhánh, phòng hay bàn. [OpenAPI Paths](https://spec.openapis.org/oas/v3.0.3#paths-object)

Bộ test tích hợp khởi động một MongoDB riêng trên cổng ngẫu nhiên với database `dineaura_room_table_test` và dùng JWT thật.

```powershell
$env:DINEAURA_TEST_MONGOD = (Resolve-Path .\target\mongodb\mongod.exe).Path
.\mvnw.cmd verify
```
