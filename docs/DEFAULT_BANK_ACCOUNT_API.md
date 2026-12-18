# ID 13 · API tài khoản ngân hàng mặc định và mã hoá khoá Casso

## 1. Tổng quan ID 13

ID 13 cung cấp API cho phép **Owner** cấu hình và tra cứu tài khoản ngân hàng mặc định ở cấp `Restaurant` (`restaurants.defaultBankAccount`), đồng thời mã hóa **Casso Secret Token** bằng **AES-256-GCM** trước khi lưu xuống MongoDB và giải mã an toàn trong phạm vi Backend khi cần tích hợp thanh toán.

- **Tham chiếu yêu cầu:** `RO07`, `S-06`. Lưu ý: văn bản nghiệp vụ chi tiết `RO07` và `S-06` hiện chưa có trong repository, nên các quy tắc trường dữ liệu được đối chiếu trực tiếp từ schema `Restaurant` / `BankAccount` và mã nguồn DineAura hiện có (không tự mở rộng nghiệp vụ xóa/vô hiệu hóa khi chưa có yêu cầu chính thức).
- **Backend URL mặc định:** `http://localhost:3800`
- **OpenAPI / Swagger:** `http://localhost:3800/api-docs` · `http://localhost:3800/swagger-ui/index.html`

---

## 2. Mô hình tài khoản ngân hàng và cách lưu trong MongoDB

Tái sử dụng trực tiếp cấu trúc `BankAccount` (`com.dineaura.common.BankAccount`) và `DefaultBankAccount` (`com.dineaura.restaurant.DefaultBankAccount`) gắn trong `Restaurant.defaultBankAccount` (collection `restaurants`), không tạo model trùng chức năng.

| Trường nghiệp vụ | Trường Java / BSON (`restaurants.defaultBankAccount.*`) | Kiểu dữ liệu | Quy tắc lưu & hiển thị |
| --- | --- | --- | --- |
| Tên ngân hàng | `bankName` | `String` | Bắt buộc, trim, tối đa 120 ký tự. Trả trong Response. |
| Tên chủ tài khoản | `accountName` | `String` | Bắt buộc, trim, 2–120 ký tự. Trả trong Response. |
| Số tài khoản | `accountNumber` | `String` | Bắt buộc, 6–20 chữ số (giữ số `0` đầu). Ghi vào BSON; Response chỉ trả `maskedAccountNumber` (`****7890`). |
| Mã BIN ngân hàng (VietQR) | `bankPin` | `String` | Tùy chọn, đúng 6 chữ số. Bỏ qua/`null` giữ giá trị cũ. |
| Casso Token đã mã hóa | `cassoSecretToken` | `String` (hex) | Tùy chọn, write-only, tối đa 4096 ký tự, không ký tự điều khiển. Lưu dạng ciphertext hex; không bao giờ trả trong Response. |
| Initialization Vector | `iv` | `String` (24 ký tự hex = 12 byte) | Sinh ngẫu nhiên bằng `SecureRandom` cho mỗi lần mã hóa. `@JsonIgnore`. |
| Authentication Tag | `authTag` | `String` (32 ký tự hex = 16 byte) | GCM Auth Tag 128-bit xác thực tính toàn vẹn. `@JsonIgnore`. |
| Phiên bản định dạng mã hóa | `cassoEncryptionVersion` | `Integer` (`1`) | Ghi `1` khi mã hóa mới; dữ liệu Express cũ không có trường này (`null`) vẫn nhận diện được. `@JsonIgnore`. |

---

## 3. Danh sách API

Tái sử dụng `RestaurantController` (`/api/restaurants`), giữ nguyên hoàn toàn hợp đồng các API hồ sơ ID 5 (`POST /api/restaurants/`, `GET /api/restaurants/owned`, `PUT /api/restaurants/`).

| Method | Endpoint | Quyền | Kết quả |
| --- | --- | --- | --- |
| `GET` | `/api/restaurants/bank-account` | `OWNER` | `200 OK` · Trả `DefaultBankAccountResponse` đã che hoặc `null` nếu chưa cấu hình |
| `PUT` | `/api/restaurants/bank-account` | `OWNER` | `200 OK` · Tạo hoặc cập nhật tài khoản mặc định và trả `DefaultBankAccountResponse` đã che |

Mọi response từ hai endpoint trên đều gắn header `Cache-Control: no-store`.

---

## 4. Request và response

### `PUT /api/restaurants/bank-account`

Request mẫu (dữ liệu giả an toàn, không dùng secret thật):

```json
{
  "bankName": "Ngân hàng mẫu",
  "accountName": "NGUYEN VAN A",
  "accountNumber": "001234567890",
  "bankPin": "970400"
}
```

- Có thể gửi kèm `"cassoSecretToken": "<token>"` khi muốn thiết lập hoặc thay thế token Casso.
- Bỏ qua hoặc gửi `null` cho `bankPin` / `cassoSecretToken` sẽ **giữ nguyên** dữ liệu đã lưu trước đó.
- Gửi `cassoSecretToken` rỗng, chỉ chứa khoảng trắng hoặc chứa ký tự điều khiển bị từ chối với `400 INVALID_CASSO_TOKEN`.
- Các trường hệ thống gửi kèm ngoài DTO (`ownerId`, `restaurantId`, `subscriptionId`, `status`, `iv`, `authTag`, `cassoEncryptionVersion`...) đều bị bỏ qua.

### Phản hồi `200 OK` (cho cả `GET` và `PUT`)

```json
{
  "code": 200,
  "success": true,
  "message": "Success",
  "data": {
    "bankName": "Ngân hàng mẫu",
    "accountName": "NGUYEN VAN A",
    "bankPin": "970400",
    "maskedAccountNumber": "****7890",
    "cassoConfigured": true
  }
}
```

- Khi chưa cấu hình, `GET /api/restaurants/bank-account` trả `"data": null`.
- `cassoConfigured` chỉ phản ánh sự hiện diện của bộ trường mã hóa hợp lệ (`ciphertext`, `iv`, `authTag`, version hỗ trợ), **không** gọi xác thực tới máy chủ Casso.
- Số tài khoản đầy đủ, Casso token (plaintext hoặc ciphertext), `iv`, `authTag`, `cassoEncryptionVersion` và `CASSO_MASTER_KEY` **không bao giờ** xuất hiện trong Response, Swagger response schema hay log.

---

## 5. Phân quyền

Kiểm tra phân quyền hai lớp: `SecurityConfig` (`hasRole("OWNER")`) và `RestaurantService.ownerId()` thông qua `TenantService`.

| Role | `GET /api/restaurants/bank-account` | `PUT /api/restaurants/bank-account` |
| --- | --- | --- |
| `OWNER` | `200` (nhà hàng của mình) / `404` (chưa có nhà hàng) | `200` (nhà hàng của mình) / `404` (chưa có nhà hàng) |
| `MANAGER` | `403 FORBIDDEN` | `403 FORBIDDEN` |
| `STAFF` | `403 FORBIDDEN` | `403 FORBIDDEN` |
| `KDS` | `403 FORBIDDEN` | `403 FORBIDDEN` |
| `ADMIN` | `403 FORBIDDEN` | `403 FORBIDDEN` |
| Chưa đăng nhập / Token không hợp lệ | `401 NOT_LOGGED_IN` / `INVALID_TOKEN` | `401 NOT_LOGGED_IN` / `INVALID_TOKEN` |

---

## 6. Cách ly dữ liệu nhà hàng (tenant isolation)

- Danh tính Owner và `restaurantId` luôn được giải từ JWT đã xác thực + kiểm tra trực tiếp trong MongoDB qua `TenantService` (ID 4).
- Không nhận `ownerId` hay `restaurantId` từ query string, path hoặc JSON body để xác định quyền hoặc đối tượng ghi.
- Thao tác cập nhật MongoDB ràng buộc đồng thời `_id == currentRestaurant.id` và `ownerId == authenticatedOwnerId`.
- Nếu `User.restaurantId` của Owner bị trỏ lệch sang nhà hàng khác, `TenantService` chặn ngay bằng `403 FORBIDDEN`.
- Cập nhật `restaurants.defaultBankAccount` hoàn toàn độc lập, không tác động tới `branches.customBankAccount` (ID 14).

---

## 7. Mã hoá khoá Casso (`CassoTokenEncryptionService`)

Class: `com.dineaura.security.CassoTokenEncryptionService`.

- `encrypt(String token)` → trả về `EncryptedToken(ciphertext, iv, authTag)` (các chuỗi hex; `toString()` được redact thành `"EncryptedToken[redacted]"`).
- `decrypt(DefaultBankAccount account)` → xác thực toàn bộ metadata + GCM tag trước khi trả plaintext token. **Chỉ dùng nội bộ trong Backend** sau khi caller đã xác minh cách ly nhà hàng; không trả qua Controller/DTO/Log.
- `hasEncryptedToken(DefaultBankAccount account)` → kiểm tra định dạng hex và độ dài hợp lệ của `iv`, `authTag`, `cassoSecretToken`, `cassoEncryptionVersion`.

---

## 8. AES-256-GCM

- Sử dụng chuẩn Java Cryptography Architecture (JCA Java 17): `Cipher.getInstance("AES/GCM/NoPadding")` với khóa AES 256-bit (32 byte).
- Không dùng AES-ECB, không dùng IV cố định, không mã hóa bằng Base64, không fallback về plaintext, không hardcode khóa.
- Tài liệu tham chiếu: [JCA Java 17 Reference Guide](https://docs.oracle.com/en/java/javase/17/security/java-cryptography-architecture-jca-reference-guide.html).

---

## 9. IV và thẻ xác thực (authentication tag)

- **IV:** 12 byte (96 bit) sinh ngẫu nhiên từ `java.security.SecureRandom` cho mỗi lần gọi `encrypt(...)`, lưu dạng 24 ký tự hex. Hai lần mã hóa cùng một token luôn cho ra IV và ciphertext khác nhau.
- **Authentication Tag:** 16 byte (128 bit, `GCMParameterSpec(128, iv)`), lưu dạng 32 ký tự hex.
- Khi giải mã, JCA xác minh GCM tag trước khi trả dữ liệu. Mọi sai lệch về master key, IV, authTag, ciphertext hoặc version không hỗ trợ đều bị từ chối bằng `500 CASSO_TOKEN_CRYPTO_ERROR` và chỉ ghi log sự kiện chung (không chứa token hay khóa).

---

## 10. Cấu hình khoá chủ (master key)

- Đọc từ biến môi trường `CASSO_MASTER_KEY` ánh xạ vào `app.casso.master-key` trong `src/main/resources/application.yml`.
- Yêu cầu chính xác **64 ký tự hex** (tương đương 32 byte = 256 bit).
- **Khi `CASSO_MASTER_KEY` sai định dạng** (sai độ dài hoặc chứa ký tự không phải hex): ứng dụng từ chối khởi động với `IllegalStateException` (fail-fast).
- **Khi `CASSO_MASTER_KEY` bỏ trống:** ứng dụng ghi cảnh báo cấu hình thiếu lúc khởi động và từ chối mọi thao tác mã hóa/giải mã Casso bằng `503 CASSO_KEY_UNAVAILABLE` (fail-closed, không tự sinh khóa tạm, không fallback plaintext). Các luồng ID 1–12 và cập nhật tài khoản ngân hàng không gửi token vẫn hoạt động bình thường.

---

## 11. Xử lý lỗi

| HTTP | `errorCode` | Nguyên nhân |
| --- | --- | --- |
| `400` | `VALIDATION_ERROR` | Thiếu trường bắt buộc (`bankName`, `accountName`, `accountNumber`), độ dài sai, số tài khoản không nằm trong 6–20 chữ số, `bankPin` không đúng 6 chữ số |
| `400` | `BAD_REQUEST` | JSON lỗi hoặc sai kiểu dữ liệu (ví dụ gửi số thay vì chuỗi cho `accountNumber`) |
| `400` | `INVALID_CASSO_TOKEN` | `cassoSecretToken` rỗng, chỉ chứa khoảng trắng hoặc có ký tự điều khiển |
| `401` | `NOT_LOGGED_IN` / `INVALID_TOKEN` | Thiếu JWT hoặc token không hợp lệ/hết hạn |
| `403` | `FORBIDDEN` | Không phải vai trò `OWNER` hoặc sai phạm vi tenant |
| `404` | `RESTAURANT_NOT_FOUND` | Owner chưa tạo nhà hàng |
| `500` | `CASSO_TOKEN_CRYPTO_ERROR` | Giải mã thất bại do sai khóa, dữ liệu bị sửa đổi, thiếu IV/tag hoặc version không hỗ trợ |
| `503` | `CASSO_KEY_UNAVAILABLE` | Thiếu `CASSO_MASTER_KEY` khi thực hiện mã hóa/giải mã Casso token |
| `503` | `DATABASE_UNAVAILABLE` | Mất kết nối MongoDB |

---

## 12. Dữ liệu cũ

- Dữ liệu cũ do backend Express mã hóa bằng Node.js `crypto.createCipheriv('aes-256-gcm', key, iv)` với định dạng hex (`cassoSecretToken`, `iv`, `authTag`) và chưa có `cassoEncryptionVersion` (`null`) vẫn giải mã tương thích khi cấp đúng `CASSO_MASTER_KEY`.
- Dữ liệu thiếu `iv`/`authTag` hoặc bị lưu dạng plaintext cũ được giữ nguyên khi cập nhật các trường khác (không tự ghi đè), **không** được `decrypt(...)` chấp nhận như plaintext và trả `cassoConfigured: false`.
- Nếu cần migrate dữ liệu plaintext cũ (nếu phát sinh trên môi trường thật), cần sao lưu database trước, chạy job riêng có kiểm thử rollback và chỉ thực hiện khi có yêu cầu chính thức.

---

## 13. Đổi khoá định kỳ (key rotation)

ID 13 không tự thay đổi master key hoặc tự động re-encrypt dữ liệu hiện có. Quy trình xoay khóa đề xuất khi cần:

1. Kiểm kê bản ghi `restaurants.defaultBankAccount` theo `cassoEncryptionVersion` và sao lưu MongoDB (kèm kiểm thử khôi phục trên bản sao).
2. Triển khai công cụ/cơ chế đọc song song theo `keyId`/`version` (giữ khóa cũ cho dữ liệu cũ, dùng khóa mới cho dữ liệu ghi mới) và đồng bộ với backend Express nếu còn chạy song song.
3. Giải mã xác thực từng bản ghi bằng khóa cũ, mã hóa lại với khóa mới và IV ngẫu nhiên mới, ghi nguyên tử theo từng document.
4. Giữ khóa cũ trong secret manager theo chính sách lưu trữ cho tới khi xác minh xong và có phương án rollback trước khi thu hồi khóa cũ.

---

## 14. Cách lưu trong MongoDB

Thao tác ghi dùng MongoDB `findAndModify` với Aggregation Update Pipeline (`$set` + `$mergeObjects` + `$literal`) trên collection `restaurants`:

- Bảo đảm tính nguyên tử ở cấp document và ngăn injection toán tử `$` trong giá trị chuỗi người dùng.
- Giữ nguyên các trường tùy chọn (`bankPin`, `cassoSecretToken`, `iv`, `authTag`, `cassoEncryptionVersion`) khi client không gửi lại trong `PUT`.
- Cập nhật `updatedAt` bằng `$$NOW`. Không chạm vào `ownerId`, `subscriptionId`, `status`, `usedTrial` hay collection `branches`.

---

## 15. Kiểm thử

- **Kiểm thử đơn vị (`CassoTokenEncryptionServiceTest`):** kiểm tra mã hóa/giải mã round-trip, sinh IV ngẫu nhiên khác nhau, tương thích vector Express cũ chưa có version, từ chối sai Master Key / sai IV / sai Auth Tag / sửa ciphertext / sai version / thiếu metadata, xử lý token `null`/rỗng/trắng/control char, thiếu Master Key (`CASSO_KEY_UNAVAILABLE`), sai định dạng Master Key (fail-fast lúc startup), và xác minh không rò rỉ secret/key trong log (`CapturedOutput`).
- **Kiểm thử tích hợp (`RestaurantIntegrationTest`):** chạy trên tiến trình `mongod` cục bộ riêng (`dineaura_restaurant_test`), kiểm tra đầy đủ GET/PUT ngân hàng mặc định, trim chuỗi, che số tài khoản, `Cache-Control: no-store`, lưu ciphertext không lưu plaintext trong BSON, giải mã nội bộ, giữ token cũ khi bỏ qua và thay IV mới khi cập nhật token, bảo vệ `Branch.customBankAccount`, kiểm tra role (401/403), tenant isolation (query/body giả mạo và lệch liên kết tenant), 404 khi chưa có nhà hàng, 400 validation và Swagger `/api-docs`.

Chạy kiểm thử với MongoDB test cục bộ riêng (không dùng `clean` nếu `target/` đang chứa dữ liệu cần giữ):

```powershell
$env:DINEAURA_TEST_MONGOD = 'C:\path\to\mongod.exe'
.\mvnw.cmd '-Dtest=CassoTokenEncryptionServiceTest,RestaurantIntegrationTest' test
```

Chạy toàn bộ backend regression:

```powershell
$env:DINEAURA_TEST_MONGOD = 'C:\path\to\mongod.exe'
.\mvnw.cmd verify
```

---

## 16. Cài đặt môi trường

Đặt biến môi trường từ terminal hoặc secret manager (không ghi giá trị thật vào source code, README hay Git):

```powershell
$env:MONGODB_URI = 'mongodb://localhost:27017/dineaura'
$env:JWT_SECRET = '<random-secret-at-least-32-bytes>'
$env:CASSO_MASTER_KEY = '<64-hex-characters-256-bit-key>'
$env:SPRING_PROFILES_ACTIVE = 'dev'
.\mvnw.cmd spring-boot:run
```

Xem danh sách biến mẫu tại `.env.example`.

---

## 17. Giới hạn và các phần chưa triển khai

- **Không thuộc ID 13:** kiểm tra token trực tiếp với API Casso, nhận webhook Casso, đối soát giao dịch tự động, API ngân hàng riêng theo chi nhánh (**ID 14**), giao diện cấu hình ngân hàng (**ID 15**), trạng thái bàn real-time (**ID 16–17**).
- Chức năng xóa/vô hiệu hóa tài khoản ngân hàng mặc định chưa được triển khai vì chưa có quy định trong tài liệu nghiệp vụ `RO07`.
- Không thực hiện tự động key rotation hoặc migration dữ liệu cũ trong phạm vi ID 13.
