# API quản lý nhà hàng

Sprint 1 · ID 5 · Backend mặc định tại `http://localhost:3800`

| Phương thức | Đường dẫn | Kết quả |
| --- | --- | --- |
| POST | `/api/restaurants/` | `201` · Tạo hồ sơ cho Owner đang đăng nhập |
| GET | `/api/restaurants/owned` | `200` · Đọc hồ sơ thuộc phạm vi Owner |
| PUT | `/api/restaurants/` | `200` · Cập nhật các trường hồ sơ được gửi |

Cả ba API yêu cầu `Authorization: Bearer <accessToken>` và vai trò `OWNER`. JWT filter đọc lại role và liên kết của User từ MongoDB mỗi request. Có thể tiếp tục dùng access token ban đầu sau POST. Các request có JSON cần `Content-Type: application/json`.

## Tạo và truy cập hồ sơ

1. Owner có thể POST ngay sau khi đăng nhập, kể cả khi `User.restaurantId` đang trống. Backend tạo `Restaurant.ownerId` từ danh tính đã xác thực và lưu Restaurant với mặc định của model.
2. Backend ghi `User.restaurantId` bằng một update có điều kiện, sau khi Restaurant đã tồn tại. Index MongoDB bảo vệ tính duy nhất của `ownerId` và `slug` khi có ghi đồng thời.
3. GET và PUT dùng phạm vi đã được kiểm tra bởi ID 4. Hồ sơ cũ chưa có liên kết ngược được truy cập nếu Owner sở hữu đúng một Restaurant. Nếu liên kết đã có nhưng trỏ đến tenant khác, API trả `403`. PUT ràng buộc cả ID nhà hàng và Owner trong chính thao tác ghi.

MongoDB standalone không hỗ trợ transaction nhiều document. Khi bước ghi `User.restaurantId` lỗi sau khi đã tạo Restaurant, liên kết `Restaurant.ownerId` vẫn cho phép Owner đọc hồ sơ theo cơ chế ID 4. Một POST hợp lệ tiếp theo có thể hoàn tất liên kết còn thiếu rồi trả `409 ALREADY_OWNED_RESTAURANT`. Client dùng GET để tải hồ sơ đã tạo. Việc cập nhật liên kết không ghi đè một liên kết sang tenant khác. [MongoDB Transactions](https://www.mongodb.com/docs/manual/core/transactions/)

Các index được tạo khi ghi lần đầu để backend vẫn khởi động được trong lúc MongoDB ngừng hoạt động. Với database cũ đã có slug kiểu chuỗi hoặc ownerId kiểu ObjectId bị trùng, cần xử lý các bản ghi trùng trước khi MongoDB có thể tạo index. PUT dùng update pipeline, yêu cầu MongoDB 4.2 trở lên.

## BR-01 và đối chiếu API cũ

Chưa tìm thấy văn bản BR-01 hoặc tài liệu Workflow 1 trong các nguồn kiểm tra. Ba API Express cũ xác nhận mỗi Owner tạo một hồ sơ, slug duy nhất và GET trả một đối tượng. POST cũ nhận `name` và sinh slug, nên Java cũng hỗ trợ payload chỉ có tên. POST Java trả hồ sơ trực tiếp trong `data`. [Controller Express](https://github.com/dineaura/dineaura-be/blob/main/controllers/restaurant.controller.js), [OpenAPI cũ](https://github.com/dineaura/dineaura-main-fe/blob/main/swagger-output.json)

## Request và kiểm tra dữ liệu

| Trường | Quy tắc |
| --- | --- |
| `name` | Bắt buộc khi POST. Chuỗi không trắng, tối đa 120 ký tự theo giới hạn kỹ thuật của API. |
| `slug` | Tùy chọn. Chữ thường ASCII, số và dấu gạch nối giữa các nhóm, ví dụ `bep-nha`. Duy nhất trong database. Nếu đổi tên mà bỏ slug, backend sinh lại từ tên. Với tên không sinh được slug hợp lệ, client cần gửi slug. |
| `logoLink` | URL HTTP hoặc HTTPS tuyệt đối, có hostname và không chứa thông tin xác thực. |
| `settings.currency` | Mã ISO 4217 được thư viện Java 17 hỗ trợ, ví dụ `VND` hoặc `USD`. Chưa tìm thấy danh sách riêng của sản phẩm. |
| `settings.timezone` | ID múi giờ IANA được Java hỗ trợ, ví dụ `Asia/Ho_Chi_Minh`. |
| `settings.taxRate` | Số JSON trong khoảng 0 đến 100, bao gồm hai đầu mút, theo API cũ. |
| `defaultBankAccount` | Chuỗi `bankName`, `accountName`, `accountNumber`. Response chỉ trả hai trường tên. |

PUT hỗ trợ cập nhật từng trường, kể cả trong `settings` và `defaultBankAccount`. Trường bỏ qua hoặc gửi `null` giữ giá trị hiện có. Backend bỏ qua các khóa ngoài DTO, gồm ID, Owner, trạng thái, timestamp, subscription, số chi nhánh, trạng thái trial và thông tin Casso/PIN. Response không chứa số tài khoản, PIN, Casso token, IV, auth tag hoặc thông tin xác thực.

POST mặc định dùng ảnh của model Java, trạng thái `active`, `VND`, `Asia/Ho_Chi_Minh`, thuế `10` và `numberOfBranches=0`. Nhà hàng mới chưa có gói; Owner bấm kích hoạt (`POST /api/restaurants/owned/trial`) thì backend cấp gói dùng thử miễn phí 10 ngày, một lần duy nhất, với tối đa 5 chi nhánh và ba quyền `manage_branch`, `manage_room`, `manage_table`. Response trả `usedTrial=true`, ID gói, thời điểm bắt đầu trong `subscriptionPurchasedDate` và thời điểm hết hạn trong `subscriptionExpireTime`. Tài khoản ngân hàng mặc định là `null`. Backend tạo timestamp và trả cả `id` lẫn `_id`.

## Ví dụ tích hợp frontend

POST `/api/restaurants/`

```json
{
  "name": "Bếp Nhà",
  "slug": "bep-nha",
  "logoLink": "https://example.com/logo.png",
  "settings": {"currency": "VND", "timezone": "Asia/Ho_Chi_Minh", "taxRate": 10}
}
```

Response `201`

```json
{
  "code": 201,
  "success": true,
  "message": "Restaurant created successfully",
  "data": {
    "id": "6748762d9758a962e4dfbd81",
    "_id": "6748762d9758a962e4dfbd81",
    "name": "Bếp Nhà",
    "slug": "bep-nha",
    "logoLink": "https://example.com/logo.png",
    "ownerId": "6748762d9758a962e4dfbd80",
    "status": "active",
    "settings": {"currency": "VND", "timezone": "Asia/Ho_Chi_Minh", "taxRate": 10},
    "defaultBankAccount": null,
    "numberOfBranches": 0,
    "visibleBranchCount": 0,
    "usedTrial": true,
    "subscriptionId": "67486cb965a7200c63f47ac8",
    "subscriptionExpireTime": "2027-01-05T10:00:00Z",
    "subscriptionPurchasedDate": "2026-12-05T10:00:00Z",
    "createdAt": "2026-12-05T10:00:00Z",
    "updatedAt": "2026-12-05T10:00:00Z"
  }
}
```

Khi mở trang hồ sơ, GET `/api/restaurants/owned` và dùng `data` để điền form. Nếu nhận `404 RESTAURANT_NOT_FOUND`, hiển thị form tạo. Để đổi thuế, gửi PUT `/api/restaurants/` với `{"settings":{"taxRate":8}}`, rồi thay dữ liệu form bằng `data` trả về. GET và PUT trả cùng cấu trúc hồ sơ với `code=200`.

`visibleBranchCount` là số chi nhánh trong tenant có `isDeleted` khác `true`. Trường chỉ đọc này dùng được ngay cả khi nhà hàng chưa có gói dịch vụ. `numberOfBranches` tiếp tục là bộ đếm theo quy tắc quota hiện hành.

## Lỗi

| HTTP | `errorCode` |
| --- | --- |
| 400 | `BAD_REQUEST`, `VALIDATION_ERROR`, `INVALID_SLUG`, `INVALID_LOGO_LINK`, `INVALID_CURRENCY`, `INVALID_TIMEZONE` |
| 401 | `NOT_LOGGED_IN`, `INVALID_TOKEN`, `TOKEN_EXPIRED`, `USER_NOT_FOUND` |
| 403 | `FORBIDDEN`, `ACCOUNT_BANNED` |
| 404 | `RESTAURANT_NOT_FOUND` |
| 409 | `ALREADY_OWNED_RESTAURANT`, `SLUG_ALREADY_EXISTS`, `OWNER_ASSOCIATION_CHANGED` |
| 500 | `INTERNAL_SERVER_ERROR` |
| 503 | `DATABASE_UNAVAILABLE` |

```json
{"code":409,"success":false,"message":"This restaurant slug is already in use.","errorCode":"SLUG_ALREADY_EXISTS"}
```

## Swagger và kiểm thử

Mở Swagger UI tại `/swagger-ui/index.html`, chọn **Authorize**, nhập access token, rồi thử ba thao tác trong nhóm **Restaurant**. OpenAPI JSON tại `/api-docs` có schema, mã lỗi và ví dụ để dùng với Swagger hoặc sinh client.

```powershell
$env:DINEAURA_TEST_MONGOD = 'C:\path\to\mongod.exe'
.\mvnw.cmd clean verify
```

kiểm thử tích hợp tạo tiến trình MongoDB riêng, dùng cổng ngẫu nhiên và database `dineaura_restaurant_test`. Chạy Maven từ bản sao mã nguồn nếu `target/` ở workspace đang chứa dữ liệu hoặc binary MongoDB cần giữ.
