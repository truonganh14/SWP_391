# DineAura – API Workflow 1 (tài khoản, quản trị nền tảng, gói dịch vụ)

Tài liệu cho **frontend**. Base URL mặc định: `http://localhost:3800`. Swagger UI: `/api-docs`.

## 1. Quy ước chung

**Header:** `Authorization: Bearer <accessToken>` cho mọi API (trừ nhóm `/auth/*`, `/api/plans`, `/api/customer/*`).

**Thành công**
```json
{ "code": 200, "success": true, "message": "Success", "data": { } }
```
Danh sách có thêm `pagination` và `total` (query `page`, `limit`). Mọi object trả về có cả `_id` và `id`.

**Lỗi** – luôn có `errorCode` để frontend `switch` theo, đừng so khớp `message`:
```json
{ "code": 403, "success": false, "message": "...", "errorCode": "PLAN_EXPIRED" }
```
Lỗi 429 có thêm header `Retry-After` (giây) và field `retryAfterSeconds`.

**Vai trò:** `ADMIN` (Super Admin), `OWNER`, `MANAGER`, `STAFF`, `KDS`.
Đăng ký công khai luôn tạo `OWNER`. Tài khoản `ADMIN` tạo bằng biến môi trường `ADMIN_EMAIL` / `ADMIN_PASSWORD`.

**Mật khẩu hợp lệ:** 8–72 ký tự, có ít nhất 1 chữ cái và 1 chữ số.

## 2. Đăng ký – xác thực email – đăng nhập

| Bước | API | Body | Ghi chú |
|---|---|---|---|
| 1 | `POST /auth/signup` | `{email, password, name?}` | 201. Tạo tài khoản **chưa xác thực**, gửi OTP 6 số qua email **đồng bộ**: gửi không được thì trả 502 `EMAIL_SEND_FAILED` / 503 `EMAIL_NOT_CONFIGURED` (kèm `reason`, `hint`) và **không** tạo tài khoản |
| 2 | `POST /auth/verify-email` | `{email, otp}` | 200. Sau đó mới đăng nhập được |
| | `POST /auth/resend-otp` | `{email}` | Email không tồn tại / đã xác thực: 200 như nhau. Tài khoản chưa xác thực mà gửi mail lỗi: 502 `EMAIL_SEND_FAILED` / 503 `EMAIL_NOT_CONFIGURED` (mã OTP cũ vẫn dùng được). `/auth/forgot-password` giữ nguyên 200 cho mọi email (gửi bất đồng bộ) |
| 3 | `POST /auth/login` | `{email, password, captchaId?, captchaAnswer?}` | Trả `accessToken`, `refreshToken` **ở cả cấp ngoài và trong `data`**, thêm `isFirstLogin`, `user`. `captchaId`/`captchaAnswer` chỉ cần sau khi sai mật khẩu ≥ 5 lần (xem bên dưới) |
| | `GET /auth/captcha` | – | `data = {captchaId, image, expiresInSeconds}`; `image` là data URI PNG dùng thẳng trong `<img src>`. Mỗi mã dùng **một lần**, sống 5 phút. Giới hạn 30 lần/phút/IP |
| | `POST /auth/refresh` | `{refreshToken}` (hoặc cookie `refreshToken`) | Xoay vòng: trả cặp token mới, refresh token cũ hết hiệu lực. Thiếu token → 401 `REFRESH_TOKEN_REQUIRED` |
| | `POST /auth/logout` | `{refreshToken}` (hoặc cookie `refreshToken`) | Luôn 204. Thu hồi refresh token đó; dùng lại token này ở `/auth/refresh` → 401 `INVALID_TOKEN` |

**Captcha khi sai mật khẩu nhiều lần:** mỗi tài khoản đếm số lần sai liên tiếp (đăng nhập đúng hoặc đặt lại mật khẩu thì về 0). Từ lần sai thứ **5** trở đi, `POST /auth/login` bắt buộc kèm captcha — backend kiểm tra captcha **trước** mật khẩu, nên gửi đúng mật khẩu mà thiếu captcha vẫn bị từ chối. Luồng cho frontend:

1. Phản hồi `INCORRECT_PASSWORD` có `captchaRequired: true` → hiện ô captcha, gọi `GET /auth/captcha` lấy ảnh.
2. Gửi lại `/auth/login` kèm `captchaId` + `captchaAnswer` (không phân biệt hoa/thường). Captcha bị huỷ ngay sau mỗi lần thử, dù đúng hay sai → luôn lấy mã mới sau mỗi lần thất bại.
3. Thiếu captcha → 400 `CAPTCHA_REQUIRED`; sai/hết hạn/đã dùng → 400 `CAPTCHA_INVALID` (cả hai kèm `captchaRequired: true`). Nhập sai captcha **không** tính là sai mật khẩu.
4. Nếu vẫn sai tiếp tới lần thứ 10 → khoá tạm 15 phút (`ACCOUNT_TEMPORARILY_LOCKED`). Hết khoá vẫn phải nhập captcha.

Email chưa đăng ký (`EMAIL_NOT_FOUND`) và tài khoản chưa sai lần nào không bao giờ cần captcha. Cấu hình: `APP_AUTH_CAPTCHA_ENABLED`, `APP_AUTH_CAPTCHA_AFTER_FAILED_ATTEMPTS` (mặc định 5), `APP_AUTH_LOCKOUT_MAX_FAILED_ATTEMPTS` (mặc định 10, phải lớn hơn ngưỡng captcha).

**Quên mật khẩu:** `POST /auth/forgot-password {email}` (luôn 200) → email có OTP → `POST /auth/reset-password {email, otp, newPassword}`. Sau khi đặt lại, mọi phiên đăng nhập cũ (refresh token) bị thu hồi và tài khoản được mở khoá tạm (nếu đang bị khoá do sai mật khẩu).

**Đổi mật khẩu (đã đăng nhập):** `PUT /api/users/me/password {currentPassword, newPassword}`. Đăng xuất mọi thiết bị: `DELETE /api/users/me/sessions`.

**Đăng nhập / đăng ký bằng Google** (nút "Tiếp tục với Google", OAuth2 Authorization Code; Client Secret chỉ nằm ở backend):

| API | Mô tả |
|---|---|
| `GET /auth/google/config` | `data = {enabled, clientId}`. `enabled=false` khi backend thiếu `GOOGLE_CLIENT_ID`/`GOOGLE_CLIENT_SECRET`. `clientId` là giá trị công khai, frontend dùng để dựng link sang Google |
| `POST /auth/google` | Body `{code, redirectUri}`: backend đổi `code` (một lần, gắn với `redirectUri`) lấy thông tin người dùng từ Google rồi trả **cùng định dạng với `/auth/login`** (`accessToken`, `refreshToken`, `user`, `restaurant`, `errorCode: RESTAURANT_NOT_FOUND` nếu chưa có nhà hàng). Giới hạn 10 lần/phút/IP |

Luồng của frontend Next.js: nút → `GET /api/auth/google` (route handler: lấy `clientId`, đặt cookie `state`, chuyển sang Google) → Google gọi lại `{origin}/api/auth/google/callback?code&state` (kiểm `state`, gọi `POST /auth/google`, đặt cookie đăng nhập, chuyển vào dashboard / tạo nhà hàng). Redirect URI `{origin}/api/auth/google/callback` phải được khai báo trong Google Cloud (OAuth client → Authorized redirect URIs).

Quy tắc tài khoản: chỉ nhận email Google đã xác minh và email đó là tài khoản đăng nhập (**cùng một tài khoản** với đăng ký bằng email + mật khẩu). Chưa có tài khoản → tạo `OWNER` đã xác thực (không có mật khẩu; muốn có thì dùng "Quên mật khẩu"). Tài khoản đã có nhưng **chưa xác thực email** → Google chứng minh chủ email nên được xác thực luôn và **mật khẩu cũ bị xoá** (chặn người đăng ký trước bằng email của người khác). Tài khoản bị khoá vẫn bị chặn (`ACCOUNT_BANNED`). Khoá tạm do nhập sai mật khẩu **không** chặn đăng nhập Google và đăng nhập Google không xoá bộ đếm sai mật khẩu.

**Nhân viên đăng nhập lần đầu:** `isFirstLogin = true` → frontend điều hướng sang trang đổi mật khẩu (mật khẩu tạm do hệ thống gửi qua email).

### Mã lỗi nhóm auth
| errorCode | HTTP | Ý nghĩa / frontend nên làm gì |
|---|---|---|
| `VALIDATION_ERROR` | 400 | Sai định dạng (message liệt kê từng field) |
| `EMAIL_EXISTS` | 409 | Email đã đăng ký và đã xác thực |
| `EMAIL_NOT_VERIFIED` | 409 | Email đã đăng ký nhưng chưa xác thực. `/auth/signup` lúc này **gửi lại OTP** tới email đó (chống gửi dồn: nếu vừa gửi thì không gửi nữa) và trả `otpResent: true/false` → frontend chuyển sang màn "kiểm tra hộp thư" có nút gửi lại. Không bao giờ ghi đè mật khẩu |
| `EMAIL_SEND_FAILED` | 502 | Không gửi được OTP (Gmail API / SMTP từ chối, mạng lỗi). Body có thêm `reason` (lý do kỹ thuật) và `hint` (cách sửa) |
| `EMAIL_NOT_CONFIGURED` | 503 | Chưa cấu hình `GOOGLE_*` / `MAIL_*` nên không thể gửi email. Đặt `MAIL_ALLOW_LOG_ONLY=true` để dev bỏ qua (OTP chỉ in ra log) |
| `INVALID_OTP` | 400 | Sai OTP |
| `OTP_EXPIRED` | 400 | OTP hết hạn (mặc định 10 phút) → bấm gửi lại |
| `OTP_TOO_MANY_ATTEMPTS` | 400 | Nhập sai quá 5 lần, OTP bị huỷ → gửi lại mã mới |
| `OTP_RESEND_TOO_SOON` | 429 | Gửi lại quá nhanh (cách nhau 60 giây) – dùng `Retry-After` để đếm ngược nút |
| `OTP_LIMIT_REACHED` | 429 | Quá 5 lần gửi OTP / giờ |
| `EMAIL_NOT_FOUND` | 404 | Đăng nhập: email chưa đăng ký |
| `GOOGLE_NOT_CONFIGURED` | 503 | Backend chưa có `GOOGLE_CLIENT_ID`/`GOOGLE_CLIENT_SECRET` |
| `GOOGLE_CODE_INVALID` | 401 | Mã Google hết hạn / đã dùng / sai redirect URI → cho người dùng bấm nút Google lại (kèm `googleError`) |
| `GOOGLE_EMAIL_NOT_VERIFIED` | 403 | Email của tài khoản Google chưa được Google xác minh |
| `GOOGLE_ACCOUNT_MISMATCH` | 409 | Tài khoản này đã liên kết với một tài khoản Google khác |
| `GOOGLE_CONFIG_INVALID` | 502 | Google từ chối Client ID/Secret của backend (lỗi cấu hình, xem log backend) |
| `GOOGLE_UNAVAILABLE` | 502 | Không nối được tới Google |
| `INVALID_REDIRECT_URI` | 400 | `redirectUri` không phải URL http(s) |
| `INCORRECT_PASSWORD` | 401 | Sai mật khẩu; message cho biết còn mấy lần thử. `captchaRequired: true` = lần đăng nhập sau phải kèm captcha |
| `CAPTCHA_REQUIRED` | 400 | Sai mật khẩu ≥ 5 lần mà chưa gửi `captchaId`/`captchaAnswer` → hiện ô captcha (có `captchaRequired: true`) |
| `CAPTCHA_INVALID` | 400 | Captcha sai, hết hạn hoặc đã dùng → lấy mã mới (có `captchaRequired: true`) |
| `ACCOUNT_TEMPORARILY_LOCKED` | 429 | Sai mật khẩu 10 lần (5 lần đầu không captcha, 5 lần sau có captcha) → khoá tạm 15 phút; `Retry-After` và `retryAfterSeconds` = số giây còn lại |
| `ACCOUNT_NOT_VERIFIED` | 403 | Chưa xác thực email |
| `ACCOUNT_BANNED` | 403 | Tài khoản bị khoá (bởi Admin hoặc Owner) |
| `TOKEN_EXPIRED` / `INVALID_TOKEN` | 401 | Access token hết hạn/sai → gọi `/auth/refresh`, thất bại thì về trang login |
| `TOKEN_REVOKED` | 401 | Token đã bị thu hồi (đổi mật khẩu, khoá tài khoản…) → về trang login |
| `REFRESH_TOKEN_REUSED` | 401 | Refresh token cũ bị dùng lại → coi như bị lộ, về trang login |
| `TOO_MANY_REQUESTS` | 429 | Vượt giới hạn gọi theo IP, xem `Retry-After` |

**Rate limit theo IP** (mỗi cửa sổ): login 10/phút · captcha 30/phút · signup 10/10 phút · verify-email 10/10 phút · resend-otp 5/10 phút · forgot-password 5/10 phút · reset-password 10/10 phút · refresh 60/phút · đổi mật khẩu 10/10 phút · reset mật khẩu nhân viên 10/10 phút.

## 3. Owner – nhà hàng, chi nhánh, gói dịch vụ

| API | Mô tả |
|---|---|
| `GET /api/plans`, `GET /api/plans/{id}` | Công khai: các gói đang mở đăng ký |
| `POST /api/owner/restaurant` · `GET` · `PUT` | Tạo / xem / sửa nhà hàng của mình (mỗi Owner 1 nhà hàng) |
| `GET/POST /api/owner/branches`, `GET/PUT /api/owner/branches/{id}` | Quản lý chi nhánh (bị giới hạn bởi `maxBranches` của gói) |
| `POST /api/owner/plan-registrations` | `{planId, note?}` – gửi yêu cầu đăng ký gói, trạng thái `pending` |
| `GET /api/owner/plan-registrations` | Lịch sử yêu cầu của mình |
| `PATCH /api/owner/plan-registrations/{id}/cancel` | Huỷ yêu cầu còn `pending` |
| `GET /api/owner/subscription` | Gói đang dùng (kèm hạn, giới hạn, permissions) |
| `GET /api/owner/subscription/history` | Lịch sử các gói đã dùng |
| `GET /api/owner/payments`, `/{id}` | **Lịch sử thanh toán gói** của chính mình |

Luồng: Owner đăng ký → Admin duyệt → subscription có hiệu lực, đồng thời ghi 1 dòng lịch sử thanh toán.
- **Gia hạn đúng gói đang dùng** (còn hạn): thời gian mới được **cộng dồn** vào ngày hết hạn hiện tại.
- **Đổi sang gói khác** (nâng/hạ cấp): gói cũ đóng lại, gói mới tính từ thời điểm duyệt.

## 4. Owner / Manager – tài khoản nhân viên (`/api/staff-accounts`)

Quyền: `OWNER`, `MANAGER`. Owner tạo được `MANAGER`/`STAFF`/`KDS` và **bắt buộc** gửi `branchId`; Manager chỉ tạo `STAFF`/`KDS` cho chi nhánh của mình và chỉ thấy nhân viên cùng chi nhánh.

| API | Body / query |
|---|---|
| `GET /api/staff-accounts` | query: `role`, `branchId`, `status`, `keyword`, `page`, `limit` |
| `GET /api/staff-accounts/{id}` | |
| `POST /api/staff-accounts` | `{email, name, phone?, role, branchId}` → mật khẩu tạm **gửi qua email**, không trả về API. Cần gói còn hạn và chưa vượt `maxStaff` |
| `PUT /api/staff-accounts/{id}` | `{name?, phone?, role?, branchId?}` (không đổi được email) |
| `PATCH /api/staff-accounts/{id}/status` | `{isActive: false}` khoá / `{isActive: true}` mở khoá |
| `POST /api/staff-accounts/{id}/reset-password` | Gửi mật khẩu tạm mới qua email, nhân viên phải đổi ở lần đăng nhập kế |

Mỗi nhân viên có `status` (`active` / `inactive` = Owner khoá / `banned` = Admin khoá), `isFirstLogin`, `temporarilyLocked`, `branchName`, `lastLoginAt`.
Lỗi thường gặp: `PLAN_LIMIT_EXCEEDED` (hết suất nhân viên theo gói), `CANNOT_MODIFY_SELF`, `INVALID_ROLE`, `BRANCH_REQUIRED`, `STAFF_NOT_FOUND`.

## 5. Super Admin (`/api/admin/**`, chỉ role `ADMIN`)

| Nhóm | API |
|---|---|
| Dashboard | `GET /api/admin/dashboard` |
| Nhà hàng | `GET /api/admin/restaurants` (`status`, `keyword`) · `GET /{id}` · `PATCH /{id}/status` body `{status: "active"\|"inactive"}` |
| Chi nhánh | `GET /api/admin/branches` (`restaurantId`, `isActive`, `keyword`) · `PATCH /{id}/status` |
| Tài khoản | `GET /api/admin/users` (`role`, `status`, `restaurantId`, `verified`, `keyword`) · `GET /{id}` · `PATCH /{id}/status` body `{isActive}` |
| Gói dịch vụ | `GET/POST /api/admin/plans` · `GET/PUT/DELETE /{id}` · `PATCH /{id}/status` body `{isActive}` |
| Duyệt đăng ký | `GET /api/admin/plan-registrations` (`status`, `restaurantId`) · `GET /{id}` · `PATCH /{id}/approve` · `PATCH /{id}/reject` |
| Subscription | `GET /api/admin/subscriptions` (`restaurantId`, `status`) |
| Thanh toán | `GET /api/admin/payments` (`restaurantId`, `method`, `from`, `to`) · `GET /{id}` |

- Khoá tài khoản (`isActive=false`) → `status = "banned"`, người đó bị đăng xuất ngay (access token cũ bị thu hồi). Admin không tự khoá mình (400 `CANNOT_MODIFY_SELF`) và không khoá Admin khác (403 `FORBIDDEN`).
- Khoá nhà hàng (`inactive`) → Owner/nhân viên của nhà hàng bị chặn ở các route cần gói (`RESTAURANT_INACTIVE`).
- **Duyệt:** `PATCH .../approve` body tuỳ chọn `{note?, paymentMethod?, paymentReference?}`; `paymentMethod` ∈ `bank_transfer | cash | momo | vnpay | other | free` (bỏ trống: gói 0đ → `free`, còn lại → `other`).
- **Từ chối:** `PATCH .../reject` body `{reason}` (bắt buộc).
- **Gói:** body `{name, description?, price, currency?, durationDays, features?[], permissions?[], maxBranches?, maxTables?, maxStaff?, isActive?}`; giới hạn để trống = không giới hạn. `permissions` là mã tính năng IN HOA (vd `KDS`, `REPORTS`) dùng để chặn tính năng theo gói. Xoá là xoá mềm; tên gói không được trùng (`PLAN_NAME_EXISTS`).

### Dashboard – `data`
`generatedAt`, `restaurants {total, active, inactive, withoutActivePlan}`, `branches {total, active, inactive}`, `users {total, byRole{}, banned, unverified}`, `plans {total, active}`, `subscriptions {active, expiringSoon, expiringWithinDays, byPlan[{planName,count}]}`, `registrations {pending, approved, rejected, cancelled}`, `revenue {total{}, thisMonth{}, last30Days{}, monthly[{month, totals{}}]}`, `recentPayments[]`, `pendingRegistrations[]`.
Doanh thu là map theo từng loại tiền (vd `{"VND": 1200000}`), **không cộng lẫn tiền tệ**. `monthly` gồm 6 tháng gần nhất, cũ → mới.

### Lịch sử thanh toán gói – `PlanPaymentView`
`amount`, `currency`, `method`, `reference`, `status`, `paidAt`, `planId`, `planName`, `durationDays`, `periodStart`, `periodEnd`, `registrationId`, `subscriptionId`, `restaurant {…}`, `createdAt`.

## 6. Chặn theo gói (middleware)

Áp dụng cho `MANAGER` / `STAFF` / `KDS`:
- Nhà hàng **hết hạn gói** → mọi API (trừ `/api/users/me*` để còn đổi mật khẩu/đăng xuất) trả 403 `PLAN_EXPIRED`. Chưa từng có gói → `NO_ACTIVE_PLAN`. Nhà hàng bị khoá → `RESTAURANT_INACTIVE`.
- `OWNER` **không bị chặn toàn cục** để còn vào gia hạn; chỉ bị chặn ở route có gắn `@RequirePlan`.
- Route gắn `@RequirePlan(permissions = {"KDS"})` mà gói không có mã đó → 403 `PLAN_FEATURE_NOT_INCLUDED`.
- Tắt việc chặn nhân viên khi hết hạn: `APP_PLAN_GUARD_BLOCK_STAFF_WHEN_EXPIRED=false`.

Gợi ý UI: khi gặp `PLAN_EXPIRED` / `NO_ACTIVE_PLAN` với Owner → đưa sang trang chọn gói; với nhân viên → hiện thông báo "Nhà hàng đã hết hạn gói, liên hệ chủ nhà hàng".

## 7. Đường dẫn tương thích với frontend hiện tại (hợp đồng backend Express cũ)

Frontend Next.js của nhóm gọi theo `swagger-output.json` của backend Express cũ, nên backend Spring nhận **thêm** các đường dẫn sau (các đường dẫn ở trên vẫn dùng được). Mọi đường dẫn đều chấp nhận dấu `/` ở cuối (vd `/api/restaurants/`).

| Frontend gọi | Tương đương | Ghi chú |
|---|---|---|
| `POST /api/restaurants/` | `POST /api/owner/restaurant` | body `{name}`; trả 201 với `data.slug`, `data.id`; đã có nhà hàng → 409 `RESTAURANT_EXISTS` |
| `GET /api/restaurants/owned` | `GET /api/owner/restaurant` | kèm `numberOfBranches`, `subscriptionId` (id của **gói**), `subscriptionPurchasedDate`, `subscriptionExpireTime`, `subscription{numberOfBranch, numberOfStaff, numberOfKDS, allowedRightKeys…}` và `paymentHistory[]` (lịch sử thanh toán gói); `defaultBankAccount.cassoSecretToken` chỉ là `"********"` |
| `PUT /api/restaurants/` | `PUT /api/owner/restaurant` | sửa **từng phần**, mọi trường tuỳ chọn: `{name, logoLink, settings:{taxRate, currency, timezone}, defaultBankAccount:{bankName, bankPin, accountName, accountNumber, cassoSecretToken}}` (cũng nhận `taxRate/currency/timezone` ở cấp ngoài). Đổi tên trùng nhà hàng khác (không phân biệt hoa thường) → 409 `NAME_EXISTED`, đổi tên thì `slug` đổi theo; `taxRate` ngoài 0–100 → 400 `INVALID_FIELDS` |
| `GET /api/subscriptions/`, `GET /api/subscriptions/{id}` | `GET /api/plans` | gói đang mở bán theo dạng Express: `price:[{numberOfMonths, price}]` cho 1 / 3 / 6 / 12 tháng (giá tháng = giá gói × 30 ÷ số ngày của gói, không giảm theo kỳ hạn), `numberOfBranch / numberOfStaff / numberOfKDS` (999 = không giới hạn), `allowedRightKeys` |
| `POST /api/subscriptions/buy` | `POST /api/owner/plan-registrations` | Owner, body `{id \| planId, numberOfMonths}` (1–36). Tạo yêu cầu đăng ký chờ Super Admin duyệt với giá `giá tháng × numberOfMonths` và thời hạn `numberOfMonths × 30` ngày; trả `{registrationId, status, numberOfMonths, amount, currency, bankingDescription ("DINEAURA"+8 ký tự cuối id), paymentInfo}`. `paymentInfo` lấy từ `PLATFORM_BANK_*` (null nếu chưa cấu hình). Khi Admin duyệt, server phát socket `subscription:purchased` `{subscriptionId, subscriptionPurchasedDate, subscriptionExpireTime}` tới phòng Owner của nhà hàng |
| `GET/POST/PUT/DELETE /api/branches/...` | `/api/owner/branches` (chỉ tạo/sửa cơ bản) | xem mục `/api/branches` bên dưới |
| `GET/POST/PUT /api/users/...` | `/api/staff-accounts` | `GET /api/users/` lọc `role, branchId, status (ACTIVE/INACTIVE), name/email/phone` (một từ khoá được tìm trong cả tên / email / số điện thoại) + `page, limit`; `POST /api/users/` body `{name, email, phone, role, branchId}` (201, gửi mật khẩu tạm qua email); `PUT /api/users/{id}` body `{status: "ACTIVE" \| "INACTIVE"}` (mở / khoá; `INACTIVE` cũng nhận `DEACTIVE`, `LOCKED`) và tuỳ chọn `name, phone, role, branchId`; `GET /api/users/{id}` (chính mình hoặc nhân viên thuộc quyền) |
| `POST /api/customer/ai/suggest/` | — | khách (không cần token) body `{restaurantId, branchId, prompt}`; trả `data` = danh sách món gợi ý và `message` (VI/EN theo `prompt`). Không dùng dịch vụ AI ngoài: xếp hạng món đang bán hôm nay theo từ khoá khách viết (ghi chú / câu hỏi tiếp theo, không phân biệt dấu), tôn trọng lựa chọn ăn chay / không hải sản / không cồn và số món ("Suggest N dishes"); không khớp thì trả các món đầu thực đơn |
| `PUT /api/customer/orders/{orderId}` | (đã có) | số lượng gửi lên **bằng** số hiện tại là hợp lệ (giữ nguyên, chỉ đổi ghi chú); chỉ từ chối khi muốn **tăng** (phải đặt đơn mới) |
| `POST /auth/verify?token=...` | `POST /auth/verify-email` | token nằm trong link email `{FRONTEND_URL}/verify?token=...`; bấm lại link trong 2 phút sau khi vừa xác thực vẫn báo thành công |
| `POST /auth/resend-verify-email` | `POST /auth/resend-otp` | body `{email}`; email xác thực gồm cả mã OTP và link |
| `POST /auth/change-password` | `PUT /api/users/me/password` | body `{oldPassword, newPassword}` (hoặc `currentPassword`); **giữ nguyên access token hiện tại** vì frontend không đổi token sau khi đổi mật khẩu |

Response của `POST /auth/login` có thêm ở cấp ngoài cùng: `errorCode` (`"RESTAURANT_NOT_FOUND"` nếu tài khoản chưa có nhà hàng, ngược lại `null`), `restaurant` (`{id, name, slug, logoLink, status}` hoặc `null`) và `branch`. Frontend dựa vào đó để đi thẳng vào `/{slug}/dashboard` hoặc sang trang tạo nhà hàng.

> Tài khoản Super Admin không có nhà hàng và không tạo được nhà hàng (403). Muốn thử luồng tạo nhà hàng phải đăng ký tài khoản Owner mới.

### `/api/branches` (quản lý chi nhánh)

Owner thấy mọi chi nhánh của nhà hàng; Manager chỉ thấy chi nhánh mình quản lý. Body đọc "lỏng" (trường vắng mặt = giữ nguyên, trường lạ bị bỏ qua); giờ mở cửa ở `openningHours` (viết sai chính tả như backend cũ) hoặc `openingHours`, mỗi phần tử `{dayOfWeek, openTime "HH:mm", closeTime "HH:mm"}` với giờ mở < giờ đóng. Response luôn có cả `openningHours` lẫn `openingHours`, `_id`/`id`, `isActive` + `status` (`ACTIVE`/`INACTIVE`), `managerIds[{_id, name, phone, email, role}]`, `managerName`, `staffCount`, `kdsCount`, `totalTables`, `activeTables`, `customBankAccount`.

| Route | Quyền | Ghi chú |
|---|---|---|
| `GET /api/branches/`, `GET /api/branches/{id}` | Owner, Manager | chi nhánh của nhà hàng khác / không tồn tại → 404 `BRANCH_NOT_FOUND` |
| `POST /api/branches/` | Owner | bắt buộc `name`, `address`; tên trùng (không phân biệt hoa thường) → 409 `DUPLICATE_BRANCH`; vượt giới hạn chi nhánh của gói → 409 `PLAN_LIMIT_EXCEEDED` |
| `PUT /api/branches/` (id trong body: `id` / `branchId` / `_id`) và `PUT /api/branches/{id}` | Owner, Manager | sửa từng phần; chỉ Owner đổi được `customBankAccount` |
| `PUT /api/branches/{id}/status {isActive}`, `POST /api/branches/{id}/active`, `POST /api/branches/{id}/deactive` | Owner | bật lại chi nhánh cũng bị kiểm tra giới hạn của gói |
| `POST /api/branches/managers {branchId, managerId}` | Owner | gán Manager cho chi nhánh (idempotent; tự chuyển khỏi chi nhánh cũ). Người không phải Manager của nhà hàng → 404 `USER_NOT_FOUND` |
| `DELETE /api/branches/{id}` | Owner | xoá mềm |
| `DELETE /api/branches/{id}/bank-account` | Owner | bỏ tài khoản riêng, biên nhận dùng tài khoản mặc định của nhà hàng |

**Tài khoản ngân hàng** (chi nhánh `customBankAccount`, nhà hàng `defaultBankAccount`): `{bankName, bankPin, accountName, accountNumber, cassoSecretToken}`. `cassoSecretToken` được mã hoá AES-256-GCM (cùng định dạng `CASSO_MASTER_KEY` của backend Express cũ) trước khi lưu và **không bao giờ trả lại**: response chỉ có `cassoConfigured: true/false` và `cassoSecretToken: "********"`. Form gửi lại đúng `"********"` thì giữ nguyên token đang lưu.

**Chưa tương thích (frontend gọi, backend Spring chưa có đúng đường dẫn/dạng dữ liệu đó):**

| Frontend gọi | Tình trạng |
|---|---|
| `/api/tables/`, `/api/rooms/`, `/api/categories/`, menu, đơn hàng / KDS / thanh toán / báo cáo, nhật ký hoạt động (`/api/logs/`, `/api/admin/logs/`) của frontend chính | Thuộc workflow bàn / menu / đơn hàng / báo cáo của người khác, chưa có trên nhánh này |
| `/api/admin/restaurants`, `/api/admin/users`, `/api/admin/subscriptions` | Frontend hiện **không** gọi các đường dẫn này (chỉ có trong `swagger-output.json` cũ, dùng `POST/PUT /{id}` để đổi trạng thái); bản Spring dùng `PATCH /{id}/status` |

## 8. Cấu hình liên quan

Xem `.env.example`: `JWT_SECRET`, `ADMIN_EMAIL`/`ADMIN_PASSWORD`, `GOOGLE_CLIENT_ID` / `GOOGLE_CLIENT_SECRET` / `GOOGLE_REFRESH_TOKEN` (gửi mail qua **Gmail API** bằng OAuth2 refresh token, điền đủ cả 3 thì được ưu tiên hơn SMTP; lúc khởi động log `Email: Gmail API san sang` hoặc lý do thất bại, vd refresh token hết hạn nếu app Google còn ở chế độ Testing) hoặc `MAIL_*` (SMTP). Nếu thiếu cả hai cách, tức để trống `GOOGLE_*` và `MAIL_HOST`, thì **không gửi email thật**: đăng ký / gửi lại mã xác thực báo lỗi `EMAIL_NOT_CONFIGURED`, trừ khi đặt `MAIL_ALLOW_LOG_ONLY=true` (dev) – khi đó OTP / link xác thực / mật khẩu tạm chỉ in ra log của server; lúc khởi động backend in cảnh báo rõ ràng, còn khi đã đặt `MAIL_HOST` thì tự thử kết nối SMTP và báo `Email: ket noi SMTP ... thanh cong` hoặc lý do thất bại; mỗi email gửi đi có dòng log `Da gui email toi ...`), `FRONTEND_URL` (hoặc `MAIN_FRONTEND_URL`, tên cũ của backend Express — dùng làm gốc của link xác thực trong email), `APP_AUTH_*`, `SERVER_FORWARD_HEADERS_STRATEGY` (bắt buộc khi chạy sau reverse proxy để rate limit đúng IP).

**CORS** (`CORS_ORIGINS`): danh sách origin được gọi API + Socket.IO, cách nhau bằng dấu phẩy. Mặc định dev là mọi cổng của `http://localhost` và `http://127.0.0.1`; khi deploy phải đặt địa chỉ thật. Cho phép gửi cookie/`Authorization`, method `GET/HEAD/POST/PUT/PATCH/DELETE/OPTIONS`, mọi header request; JavaScript đọc được header `Retry-After` của lỗi 429; trình duyệt nhớ kết quả preflight 1 giờ. Lỗi 401/403/404/429 cũng kèm header CORS để frontend đọc được nội dung lỗi.

**Thanh toán gói & Casso:** `PLATFORM_BANK_NAME`, `PLATFORM_BANK_PIN`, `PLATFORM_BANK_ACCOUNT_NUMBER`, `PLATFORM_BANK_ACCOUNT_NAME` là tài khoản ngân hàng của **nền tảng** mà Owner chuyển khoản khi mua gói (trả trong `paymentInfo` của `POST /api/subscriptions/buy`; để trống số tài khoản thì `paymentInfo = null`). `CASSO_MASTER_KEY` (64 ký tự hex) là khoá mã hoá token webhook Casso của nhà hàng / chi nhánh; để trống (dev) thì dùng SHA-256 của `JWT_SECRET`. Khi deploy hãy đặt khoá riêng và **không đổi về sau** (đổi khoá thì token đã lưu không giải mã được).

> Backend tự nạp file `.env` (dạng `KEY=value`, có thể đặt dấu nháy quanh giá trị) mà **không phụ thuộc thư mục chạy**: tìm ở thư mục hiện tại rồi lên tối đa 4 cấp cha, hoặc ở project con có `pom.xml` nếu chạy từ thư mục cha (VS Code mở cả `SWP_BLOCK5_BE`). Biến môi trường của hệ điều hành / IDE luôn được ưu tiên hơn file; test tự động không nạp `.env`. Khi khởi động, log in dòng `Da nap N bien tu <đường dẫn>` và `MongoDB se ket noi toi: <host>` (không in mật khẩu) để biết backend đang dùng cấu hình nào. Chuỗi kết nối MongoDB lấy từ `MONGODB_URI`, hoặc `CONNECTION_STRING` (tên biến của backend Express cũ), không có thì dùng `mongodb://localhost:27017/dineaura`. Xem `.env.example` để biết tên biến.
