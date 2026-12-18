# ID 14 · API tài khoản ngân hàng riêng của chi nhánh (bàn giao cho phần thanh toán)

## 1. Tổng quan ID 14

ID 14 cung cấp API quản lý tài khoản ngân hàng riêng ở cấp `Branch` (`branches.customBankAccount`) và service giải quyết tài khoản ngân hàng hiệu lực (`BranchBankAccountService`) theo chuỗi `Restaurant → Branch → Bank Account`, tái sử dụng hoàn toàn model `BankAccount` và cơ chế mã hóa **AES-256-GCM** của **ID 13** (`CassoTokenEncryptionService`).

- **Tham chiếu yêu cầu:** `BM08` · **Sprint:** Sprint 2 · **Bàn giao cho:** WF5.
- **Trạng thái tài liệu BM08:** Không tìm thấy văn bản nghiệp vụ `BM08` trong repository `SWP_391`. Các quy tắc đã triển khai dựa trên bằng chứng kỹ thuật và mã nguồn hiện hành trong dự án (`Branch.customBankAccount`, ID 4 cách ly nhà hàng, ID 6 Branch API, ID 13 Casso Encryption và `CustomerPaymentService` trên `origin/main`).
- **Phần đã xác nhận kỹ thuật:** Lưu `customBankAccount` trên `branches`, ưu tiên tài khoản riêng và fallback về `restaurants.defaultBankAccount`, phân quyền Owner ghi / Owner & assigned Manager đọc tóm tắt che thông tin, tái sử dụng `CassoTokenEncryptionService` (AES-256-GCM).
- **Phần chờ xác nhận nếu BM08 có bổ sung sau:** Cờ bật/tắt riêng (`isEnabled`) cho tài khoản chi nhánh (trạng thái "có tài khoản riêng nhưng đang tắt"), việc cho phép Manager cấu hình ngân hàng chi nhánh, và việc đồng bộ tự động kiểm tra token với máy chủ Casso.

---

## 2. Mục đích API

- Cho phép **Owner** thiết lập, cập nhật hoặc gỡ bỏ tài khoản ngân hàng riêng của từng chi nhánh mà không ảnh hưởng `restaurants.defaultBankAccount` (ID 13) hay dữ liệu thanh toán lịch sử.
- Cho phép **Owner** và **Manager được phân công** xem cấu hình ngân hàng an toàn (đã che số tài khoản, không lộ secret) cùng nguồn tài khoản hiệu lực (`CUSTOM` / `INHERITED` / `NONE`).
- Cung cấp service nội bộ `BranchBankAccountService.resolveEffective(...)` và `decryptEffectiveCassoToken(...)` để **WF5** lấy đúng tài khoản nhận tiền và token Casso phục vụ thanh toán / đối soát webhook.

---

## 3. Mô hình dữ liệu tài khoản ngân hàng chi nhánh

Tái sử dụng trực tiếp `com.dineaura.common.BankAccount` nhúng trong `Branch.customBankAccount` (collection `branches`), dùng chung định dạng với `Restaurant.defaultBankAccount` (ID 13):

| Trường BSON (`branches.customBankAccount.*`) | Kiểu | Mô tả |
| --- | --- | --- |
| `bankName` | `String` | Tên ngân hàng (bắt buộc khi cấu hình, trim, tối đa 120 ký tự) |
| `accountName` | `String` | Tên chủ tài khoản (bắt buộc, trim, 2–120 ký tự) |
| `accountNumber` | `String` | Số tài khoản 6–20 chữ số (giữ số `0` đầu; write-only ở API, trả về dạng che `****3210`) |
| `bankPin` | `String` | Mã BIN VietQR gồm 6 chữ số (tùy chọn; bỏ qua khi cập nhật sẽ giữ giá trị cũ) |
| `cassoSecretToken` | `String` (hex) | Ciphertext AES-256-GCM của token Casso chi nhánh (`@JsonIgnore`, tùy chọn) |
| `iv` | `String` (24 hex) | Initialization Vector 12 byte ngẫu nhiên (`@JsonIgnore`) |
| `authTag` | `String` (32 hex) | Thẻ xác thực GCM 16 byte (`@JsonIgnore`) |
| `cassoEncryptionVersion` | `Integer` (`1`) | Phiên bản định dạng mã hóa (`@JsonIgnore`, tương thích dữ liệu cũ chưa có version) |

---

## 4. Danh sách API

Backend mặc định: `http://localhost:3800` · Swagger OpenAPI: `http://localhost:3800/api-docs`

| Method | Endpoint | Role | Mục đích |
| --- | --- | --- | --- |
| `GET` | `/api/branches/{branchId}/bank-account` | `OWNER`, `MANAGER` (chi nhánh được gán) | Lấy cấu hình tài khoản ngân hàng chi nhánh, tài khoản mặc định và nguồn hiệu lực |
| `PUT` | `/api/branches/{branchId}/bank-account` | `OWNER` | Tạo mới hoặc cập nhật tài khoản ngân hàng riêng cho chi nhánh |
| `DELETE` | `/api/branches/{branchId}/bank-account` | `OWNER` | Xóa cấu hình riêng (`branches.customBankAccount = null`) để chi nhánh quay về kế thừa tài khoản mặc định của nhà hàng |

Mọi phản hồi từ 3 endpoint đều đặt `Cache-Control: no-store`. Các endpoint ID 6 hiện có (`GET/POST/PUT/DELETE /api/branches/...`) giữ nguyên tương thích ngược.

---

## 5. Cấu trúc request (`BranchBankAccountRequest`)

Dùng cho `PUT /api/branches/{branchId}/bank-account`:

| Trường | Bắt buộc | Quy tắc kiểm tra |
| --- | :-: | --- |
| `bankName` | Có | Chuỗi JSON, không trắng, tự trim, tối đa 120 ký tự |
| `accountName` | Có | Chuỗi JSON, không trắng, tự trim, 2–120 ký tự |
| `accountNumber` | Có | Chuỗi JSON (write-only), tự trim, khớp `^[0-9]{6,20}$` |
| `bankPin` | Không | Chuỗi JSON, tự trim, khớp `^[0-9]{6}$`. Bỏ qua hoặc `null` giữ giá trị cũ của chi nhánh |
| `cassoSecretToken` | Không | Chuỗi JSON (write-only), tối đa 4096 ký tự, không rỗng/trắng/ký tự điều khiển. Bỏ qua hoặc `null` giữ token đã mã hóa cũ |

Mọi trường hệ thống gửi kèm (`ownerId`, `restaurantId`, `managerIds`, `isDeleted`, `isActive`, `iv`, `authTag`...) bị bỏ qua hoàn toàn.

---

## 6. Cấu trúc response (`BranchBankAccountResponse`)

Bao bọc trong chuẩn `ApiResponse` (`{ code, success, message, data }`). Trường `data` có cấu trúc:

| Trường | Kiểu | Ý nghĩa |
| --- | --- | --- |
| `branchId` | `String` | ID chi nhánh đã xác minh |
| `source` | `CUSTOM` \| `INHERITED` \| `NONE` | Nguồn tài khoản ngân hàng hiệu lực đang áp dụng cho chi nhánh |
| `hasCustomBankAccount` | `boolean` | `true` nếu chi nhánh có tài khoản riêng được cấu hình |
| `usingDefaultBankAccount` | `boolean` | `true` khi `source == INHERITED` |
| `configured` | `boolean` | `true` khi có ít nhất một tài khoản khả dụng (`source != NONE`) |
| `effectiveAccount` | `AccountSummary \| null` | Tài khoản hiệu lực đang áp dụng (đã che số tài khoản) |
| `customAccount` | `AccountSummary \| null` | Tài khoản riêng của chi nhánh (`null` nếu chưa cấu hình riêng) |
| `defaultAccount` | `AccountSummary \| null` | Tài khoản mặc định của nhà hàng (`null` nếu nhà hàng chưa cấu hình) |

Cấu trúc `AccountSummary`: `bankName`, `accountName`, `bankPin`, `maskedAccountNumber` (ví dụ `****3210`), `cassoConfigured` (`boolean`).

---

## 7. Mã trạng thái HTTP

| Status | Ý nghĩa |
| --- | --- |
| `200 OK` | Đọc / tạo / cập nhật / gỡ cấu hình riêng thành công |
| `400 Bad Request` | `branchId` không phải ObjectId hợp lệ, JSON sai kiểu, thiếu trường bắt buộc hoặc giá trị không hợp lệ |
| `401 Unauthorized` | Thiếu JWT, token sai chữ ký hoặc token hết hạn |
| `403 Forbidden` | Role không được phép (`MANAGER` gọi `PUT`/`DELETE`; `STAFF`/`KDS`/`ADMIN` gọi mọi thao tác) |
| `404 Not Found` | Chi nhánh không tồn tại, đã xóa mềm, nằm ngoài phạm vi tenant/phân công hoặc nhà hàng không tồn tại |
| `500 Internal Server Error` | Lỗi mật mã khi giải mã nội bộ hoặc lỗi hệ thống không mong đợi |
| `503 Service Unavailable` | Thiếu `CASSO_MASTER_KEY` khi mã hóa token hoặc mất kết nối MongoDB |

---

## 8. Mã lỗi

| HTTP | `errorCode` | Tình huống |
| --- | --- | --- |
| `400` | `INVALID_ID` | `branchId` không đúng định dạng ObjectId 24 ký tự hex |
| `400` | `VALIDATION_ERROR` | Thiếu trường bắt buộc, `accountNumber` không phải 6–20 chữ số, `bankPin` không phải 6 chữ số |
| `400` | `BAD_REQUEST` | JSON lỗi cú pháp hoặc sai kiểu (ví dụ gửi số thay vì chuỗi) |
| `400` | `INVALID_CASSO_TOKEN` | `cassoSecretToken` rỗng, chỉ có khoảng trắng hoặc chứa ký tự điều khiển |
| `401` | `NOT_LOGGED_IN`, `INVALID_TOKEN`, `TOKEN_EXPIRED` | Lỗi xác thực JWT |
| `403` | `FORBIDDEN` | Không đủ vai trò thực hiện thao tác |
| `404` | `BRANCH_NOT_FOUND`, `RESTAURANT_NOT_FOUND` | Chi nhánh/nhà hàng không tồn tại trong phạm vi được phép |
| `500` | `CASSO_TOKEN_CRYPTO_ERROR`, `INTERNAL_SERVER_ERROR` | Sai khóa, Auth Tag không hợp lệ hoặc dữ liệu mã hóa bị hỏng |
| `503` | `CASSO_KEY_UNAVAILABLE`, `DATABASE_UNAVAILABLE` | Thiếu `CASSO_MASTER_KEY` hoặc MongoDB không khả dụng |

---

## 9. Phân quyền

Kiểm tra hai lớp: `@PreAuthorize` tại `BranchController` và kiểm tra role + `TenantService` trong `BranchBankAccountService`.

| Role | `GET` | `PUT` | `DELETE` |
| --- | :-: | :-: | :-: |
| `OWNER` (chi nhánh thuộc nhà hàng sở hữu) | `200` | `200` | `200` |
| `OWNER` (chi nhánh thuộc tenant khác) | `404` | `404` | `404` |
| `MANAGER` (chi nhánh trong `Branch.managerIds`) | `200` (chỉ đọc tóm tắt đã che) | `403` | `403` |
| `MANAGER` (chi nhánh chưa được phân công / tenant khác) | `404` | `403` | `403` |
| `STAFF` / `KDS` / `ADMIN` | `403` | `403` | `403` |

---

## 10. Cách ly dữ liệu nhà hàng (tenant isolation)

- Danh tính người dùng, role và `restaurantId` luôn lấy từ JWT đã xác thực + kiểm tra lại từ MongoDB qua `TenantService` (ID 4).
- Xác minh chuỗi `Restaurant → Branch → Bank Account` trước mọi thao tác đọc/ghi (`tenants.requireBranch(branchId)`).
- Mọi lệnh ghi MongoDB ràng buộc đồng thời `_id == branchId`, `restaurantId == tenant.restaurantId()` và `isDeleted != true`.
- Branch thuộc nhà hàng khác hoặc đã xóa mềm trả `404 BRANCH_NOT_FOUND` để tránh lộ sự tồn tại ID giữa các tenant.
- Không tin `ownerId` hay `restaurantId` từ request body/query.

---

## 11. Cách xác định tài khoản ngân hàng hiệu lực

Logic tập trung tại `BranchBankAccountService.resolveEffective(String restaurantId, String branchId)` (tách biệt khỏi Controller):

1. Xác minh `restaurantId` và `branchId` là ObjectId hợp lệ và chi nhánh tồn tại, chưa xóa mềm, thuộc đúng `restaurantId`.
2. Tải `restaurants.defaultBankAccount` của nhà hàng đó.
3. Kiểm tra theo thứ tự ưu tiên:
   - Nếu `branch.customBankAccount` đã cấu hình (có ít nhất một trường `bankName` / `accountName` / `accountNumber` / `bankPin` khác trắng) → trả `BankAccountSource.CUSTOM` cùng `branch.customBankAccount`.
   - Ngược lại, nếu `restaurant.defaultBankAccount` đã cấu hình → trả `BankAccountSource.INHERITED` cùng `restaurant.defaultBankAccount`.
   - Ngược lại → trả `BankAccountSource.NONE` và `account = null`.
4. Quá trình xác định tài khoản hiệu lực **không** giải mã `cassoSecretToken`.

---

## 12. Quy tắc tài khoản riêng và tài khoản kế thừa

- **Ưu tiên tài khoản riêng (`CUSTOM`):** Khi chi nhánh đã cấu hình `customBankAccount`, tài khoản riêng luôn được ưu tiên thay vì tài khoản mặc định của nhà hàng.
- **Kế thừa tự động (`INHERITED`):** Khi chi nhánh chưa có `customBankAccount` (hoặc đã gọi `DELETE /api/branches/{branchId}/bank-account`), chi nhánh tự động dùng `restaurants.defaultBankAccount`. Khi nhà hàng cập nhật tài khoản mặc định qua ID 13, mọi chi nhánh đang ở trạng thái `INHERITED` tự động nhận thông tin mới.
- **Cô lập ghi dữ liệu:** Cập nhật hoặc xóa `branches.customBankAccount` tuyệt đối không sửa hay xóa `restaurants.defaultBankAccount`, và ngược lại.

---

## 13. Cách xử lý khi không có tài khoản

- Khi cả chi nhánh và nhà hàng đều chưa cấu hình tài khoản ngân hàng:
  - API trả `200 OK` với `source: "NONE"`, `configured: false`, `hasCustomBankAccount: false`, `usingDefaultBankAccount: false`, `effectiveAccount: null`, `customAccount: null`, `defaultAccount: null`.
  - Service nội bộ trả `EffectiveBankAccount(..., BankAccountSource.NONE, null)`. WF5 cần kiểm tra `effective.source() == BankAccountSource.NONE` để chặn tạo mã QR chuyển khoản / thanh toán online và thông báo chưa cấu hình tài khoản ngân hàng.

---

## 14. Mã hoá khoá Casso

- Tái sử dụng duy nhất `com.dineaura.security.CassoTokenEncryptionService` và biến môi trường `CASSO_MASTER_KEY` (64 ký tự hex) từ **ID 13**. Không tạo service hay master key thứ hai.
- Thuật toán: JCA `AES/GCM/NoPadding` (khóa 256-bit, IV 12 byte sinh ngẫu nhiên bằng `SecureRandom` cho mỗi lần mã hóa, Authentication Tag 16 byte).
- Lưu dạng hex vào `branches.customBankAccount.{cassoSecretToken, iv, authTag}` cùng `cassoEncryptionVersion: 1`.
- Khi giải mã nội bộ cho WF5, mọi sai lệch về Master Key, IV, Auth Tag hoặc ciphertext đều bị từ chối với `500 CASSO_TOKEN_CRYPTO_ERROR` và không ghi secret vào log.

---

## 15. Thông tin Frontend được phép hiển thị

- **Được phép hiển thị:** `branchId`, `source`, `hasCustomBankAccount`, `usingDefaultBankAccount`, `configured`, `bankName`, `accountName`, `bankPin`, `maskedAccountNumber` (`****3210`), `cassoConfigured`.
- **Tuyệt đối không trả cho Frontend / Swagger / Log:** `accountNumber` đầy đủ (trên các API quản trị này), `cassoSecretToken` (plaintext lẫn ciphertext), `iv`, `authTag`, `cassoEncryptionVersion`, `CASSO_MASTER_KEY`.

---

## 16. Ví dụ request và response

### `PUT /api/branches/6748762d9758a962e4dfbd81/bank-account`

```json
{
  "bankName": "Ngân hàng chi nhánh mẫu",
  "accountName": "NGUYEN VAN B",
  "accountNumber": "009876543210",
  "bankPin": "970415"
}
```

Response `200 OK` (`Cache-Control: no-store`):

```json
{
  "code": 200,
  "success": true,
  "message": "Success",
  "data": {
    "branchId": "6748762d9758a962e4dfbd81",
    "source": "CUSTOM",
    "hasCustomBankAccount": true,
    "usingDefaultBankAccount": false,
    "configured": true,
    "effectiveAccount": {
      "bankName": "Ngân hàng chi nhánh mẫu",
      "accountName": "NGUYEN VAN B",
      "bankPin": "970415",
      "maskedAccountNumber": "****3210",
      "cassoConfigured": false
    },
    "customAccount": {
      "bankName": "Ngân hàng chi nhánh mẫu",
      "accountName": "NGUYEN VAN B",
      "bankPin": "970415",
      "maskedAccountNumber": "****3210",
      "cassoConfigured": false
    },
    "defaultAccount": {
      "bankName": "Ngân hàng mẫu",
      "accountName": "NGUYEN VAN A",
      "bankPin": "970400",
      "maskedAccountNumber": "****7890",
      "cassoConfigured": true
    }
  }
}
```

### `DELETE /api/branches/6748762d9758a962e4dfbd81/bank-account`

Response `200 OK` khi nhà hàng có tài khoản mặc định:

```json
{
  "code": 200,
  "success": true,
  "message": "Success",
  "data": {
    "branchId": "6748762d9758a962e4dfbd81",
    "source": "INHERITED",
    "hasCustomBankAccount": false,
    "usingDefaultBankAccount": true,
    "configured": true,
    "effectiveAccount": {
      "bankName": "Ngân hàng mẫu",
      "accountName": "NGUYEN VAN A",
      "bankPin": "970400",
      "maskedAccountNumber": "****7890",
      "cassoConfigured": true
    },
    "customAccount": null,
    "defaultAccount": {
      "bankName": "Ngân hàng mẫu",
      "accountName": "NGUYEN VAN A",
      "bankPin": "970400",
      "maskedAccountNumber": "****7890",
      "cassoConfigured": true
    }
  }
}
```

---

## 17. Hướng dẫn tích hợp cho WF5

1. **Inject `BranchBankAccountService` trong Backend WF5** (không tự truy vấn lại logic ưu tiên tài khoản ở Controller hay Payment Service):
   ```java
   var effective = branchBankAccountService.resolveEffective(restaurantId, branchId);
   if (effective.source() == BankAccountSource.NONE) {
       // Chưa có tài khoản nhận tiền khả dụng -> chặn thanh toán online / báo lỗi nghiệp vụ WF5
   }
   BankAccount recipient = effective.account(); // dùng bankPin, bankName, accountName, accountNumber tạo VietQR nội bộ
   ```
2. **Chỉ giải mã Casso Token khi WF5 cần đối soát/gọi Casso hoặc xác thực cấu hình phía Backend:**
   ```java
   Optional<String> cassoToken = branchBankAccountService.decryptEffectiveCassoToken(effective);
   ```
   - Không lưu lại plaintext token sau khi dùng, không trả trong response API, không in vào log.
   - Đảm bảo `CASSO_MASTER_KEY` trong môi trường chạy WF5 trùng với khóa đã cấu hình cho ID 13.
3. **Tương thích WF4 (`CustomerPaymentService`):** Khi tạo QR VietQR, WF5 nên đảm bảo `bankPin` (6 chữ số) được cấu hình ở tài khoản hiệu lực. Nếu chi nhánh chuyển về tài khoản mặc định qua `DELETE /api/branches/{branchId}/bank-account`, `branches.customBankAccount` sẽ là `null` nên `CustomerPaymentService` cũng tự động fallback về `restaurants.defaultBankAccount`.
4. **Kiểm thử độc lập:**
   ```powershell
   $env:DINEAURA_TEST_MONGOD = 'C:\path\to\mongod.exe'
   .\mvnw.cmd '-Dtest=BranchBankAccountServiceTest,BranchBankAccountIntegrationTest' test
   ```
