# SPEC WF1: Tài khoản, phân quyền, quản trị

| Mục | Nội dung |
|---|---|
| Phiên bản | **1.2.0** |
| Trạng thái | **DRAFT**: chờ người phụ trách ký mục 5. Đủ chữ ký thì đổi thành **APPROVED**, gắn tag git `spec/wf1-auth/v1.2.0` |
| Phụ trách | (chưa ghi) |
| Căn cứ | Code `main` commit `282d662` (sau PR #13) |
| Phần chung | [`system-arch.md`](../../global/system-arch.md): vai trò, quy ước API, phân quyền, dữ liệu, realtime, máy trạng thái, mã lỗi. [`constitution.md`](../../global/constitution.md): luật bất biến |

> Spec đã APPROVED thì **không sửa trong sprint**. Phát sinh thì ghi `SPEC_addendum.md` trong thư mục này, gộp vào bản sau. Đổi hợp đồng theo [system-arch mục 15](../../global/system-arch.md).

Ký hiệu loại yêu cầu (EARS) `[U] [E] [S] [O] [X]` và cột Quyền (O, M, S, K, A, G): xem đầu [`system-arch.md`](../../global/system-arch.md).

## 1. Yêu cầu

| Method | Đường dẫn | Quyền | Chức năng |
|---|---|---|---|
| POST | `/auth/signup` | — | Đăng ký chủ nhà hàng, gửi OTP |
| POST | `/auth/verify-email` | — | Xác thực email bằng OTP |
| POST | `/auth/resend-verify-email` | — | Gửi lại OTP |
| POST | `/auth/login` | — | Đăng nhập, trả `accessToken`, `refreshToken`, `user`, `isFirstLogin` |
| POST | `/auth/refresh` | — | Cấp access token mới |
| POST | `/auth/logout` | Đã đăng nhập | Thu hồi mọi token |
| POST | `/auth/forgot-password` | — | Gửi OTP đặt lại mật khẩu |
| POST | `/auth/reset-password` | — | Đặt lại mật khẩu bằng OTP |
| PUT | `/api/users/me/password` | Đã đăng nhập | Đổi mật khẩu (trả token mới) |
| GET / PUT | `/api/users/me` | Đã đăng nhập | Xem / sửa hồ sơ |
| GET | `/api/admin/dashboard` | A | Số liệu tổng |
| GET | `/api/admin/restaurants`, `/{id}` | A | Danh sách / chi tiết nhà hàng |
| PATCH | `/api/admin/restaurants/{id}/status` | A | Khoá / mở nhà hàng |
| POST | `/api/admin/restaurants/{id}/plan` | A | Kích hoạt / gia hạn gói (thủ công) |
| GET | `/api/admin/users`, `/{id}` | A | Danh sách / chi tiết tài khoản |
| PATCH | `/api/admin/users/{id}/status` | A | Khoá / mở tài khoản |
| POST | `/api/admin/users/{id}/unlock` | A | Mở khoá tạm do nhập sai mật khẩu |
| GET/POST/PUT/DELETE | `/api/admin/plans/**` | A | Quản lý gói (xoá chỉ khi chưa nhà hàng nào dùng) |
| GET | `/api/plans` | O | OWNER xem (chỉ đọc) gói đang bán và gói hiện tại của nhà hàng mình; luôn cho phép kể cả khi gói hết hạn |

- **BR1-1 [U]:** THE hệ thống SHALL lưu mật khẩu bằng bcrypt và yêu cầu mật khẩu dài **8–72 ký tự**, có cả chữ và số.
- **BR1-2 [E]:** WHEN chủ nhà hàng đăng ký, THE hệ thống SHALL tạo tài khoản OWNER chưa xác thực và gửi OTP **6 chữ số** tới email.
- **BR1-3 [U]:** THE OTP SHALL hết hạn sau **10 phút**.
- **BR1-4 [X]:** IF OTP bị nhập sai **5 lần**, THEN THE hệ thống SHALL huỷ OTP đó và trả `OTP_TOO_MANY_ATTEMPTS`; OTP hết hạn trả `OTP_EXPIRED`; OTP sai trả `INVALID_OTP`.
- **BR1-5 [X]:** IF người dùng xin gửi lại OTP trong vòng **60 giây** kể từ lần gửi trước, hoặc quá **5 lần trong 1 giờ** cho cùng email, THEN THE hệ thống SHALL từ chối với mã 429.
- **BR1-6 [X]:** IF email chưa xác thực, THEN THE hệ thống SHALL từ chối đăng nhập với `ACCOUNT_NOT_VERIFIED`.
- **BR1-7 [X]:** IF tài khoản bị khoá bởi ADMIN, THEN THE hệ thống SHALL từ chối đăng nhập với `ACCOUNT_BANNED`.
- **BR1-8 [X]:** IF nhập sai mật khẩu **5 lần liên tiếp**, THEN THE hệ thống SHALL khoá tạm tài khoản **15 phút** và trả `ACCOUNT_TEMPORARILY_LOCKED` (429). Mỗi lần sai trước đó trả `INVALID_CREDENTIALS` kèm số lần còn lại.
- **BR1-9 [E]:** WHEN ADMIN bấm mở khoá, THE hệ thống SHALL xoá khoá tạm ngay.
- **BR1-10 [S]:** WHILE `isFirstLogin = true` (tài khoản do chủ tạo cho nhân viên), THE admin-fe SHALL bắt đổi mật khẩu trước khi dùng các trang khác.
- **BR1-11 [E]:** WHEN người dùng đổi mật khẩu, đặt lại mật khẩu, đăng xuất, hoặc bị ADMIN khoá, THE hệ thống SHALL thu hồi mọi token đã cấp trước đó (`tokensValidAfter`).
- **BR1-12 [X]:** IF đăng ký bằng email đã có tài khoản đã xác thực, THEN THE hệ thống SHALL trả `EMAIL_EXISTS` (409).
- **BR1-13 [X]:** IF yêu cầu quên mật khẩu cho email không tồn tại hoặc bị khoá, THEN THE hệ thống SHALL vẫn trả thành công và không gửi OTP (không lộ email nào có tài khoản).
- **BR1-14 [X]:** IF gửi email qua SMTP lỗi, THEN THE hệ thống SHALL trả `EMAIL_SEND_FAILED` (503).
- **BR1-15 [O]:** WHERE không cấu hình `MAIL_HOST`, THE hệ thống SHALL ghi OTP ra log thay vì gửi email (chỉ dùng khi dev).
- **BR1-16 [U]:** THE hệ thống SHALL cho OWNER xem danh sách gói đang bán (kèm gói hiện tại của nhà hàng dù đã ngừng bán) qua `GET /api/plans`, chỉ đọc, không lộ số nhà hàng đang dùng; việc mua/gia hạn vẫn do ADMIN kích hoạt (system-arch mục 2.2).

## 2. Tiêu chí nghiệm thu (Given–When–Then)

Tiêu chí có dấu ✋ kiểm bằng tay; còn lại có test tự động (mục 3).

- **AC1-1** (BR1-6): **Given** tài khoản OWNER chưa nhập OTP, **When** đăng nhập đúng mật khẩu, **Then** nhận 403 `ACCOUNT_NOT_VERIFIED`.
- **AC1-2** (BR1-8): **Given** tài khoản đã xác thực, **When** nhập sai mật khẩu 5 lần liên tiếp, **Then** lần thứ 5 nhận 429 `ACCOUNT_TEMPORARILY_LOCKED`, và đăng nhập đúng trong 15 phút sau vẫn bị từ chối.
- **AC1-3** (BR1-4): **Given** OTP vừa gửi, **When** nhập sai 5 lần rồi nhập đúng, **Then** lần sai thứ 5 nhận `OTP_TOO_MANY_ATTEMPTS` và lần nhập đúng sau đó vẫn bị từ chối (phải xin mã mới).
- **AC1-4** (BR1-11): **Given** người dùng đang đăng nhập ở hai máy, **When** đổi mật khẩu ở máy A, **Then** token cũ ở máy B nhận 401.
- **AC1-5** (BR1-13): **Given** email không có tài khoản, **When** gọi quên mật khẩu, **Then** nhận 200 và không có email nào được gửi.
- **AC1-6** (BR1-16): **Given** ADMIN đã tạo gói đang bán, **When** OWNER mở Gói Dịch Vụ, **Then** thấy gói đó cùng giá, số chi nhánh, tính năng; gói ngừng bán của owner khác không hiện.

## 3. Truy vết (yêu cầu → test)

Đường dẫn test tính từ `src/test/java/com/dineaura/`. **CHƯA CÓ TEST** là khoảng trống: việc bổ sung nằm trong [`TASKS.md`](TASKS.md).

| Yêu cầu | Test tự động |
|---|---|
| BR1-1 | `user/UserServiceTest#createOperationalAccountRequiresValidPasswordAndHashesWithBcrypt` |
| BR1-2, BR1-6 | `restaurant/RestaurantIntegrationTest#signupLoginAndCreateWithDefaultsAndTrustedOwner` (luồng thành công) |
| BR1-3 | `auth/otp/OtpServiceTest#issueSendsSixDigitCodeStoresOnlyItsHashAndExpiresAfterTenMinutes`, `#expiredCodeIsRejectedWithOtpExpiredAndDeleted` |
| BR1-4 | `auth/otp/OtpServiceTest#fifthWrongAttemptCancelsTheCodeAndTheCorrectCodeAfterwardsIsStillRejected` (AC1-3), `#correctCodeOnTheFifthAttemptIsStillAccepted`, `#correctCodeBeyondTheAttemptLimitIsRejected`, `#wrongCodeBelowTheLimitIsInvalidOtpAndKeepsTheCode` |
| BR1-5 | `auth/otp/OtpServiceTest#throttleAllowsOneSendPerSixtySecondsAndFivePerHour`, `#secondRequestWithinSixtySecondsGets429` |
| BR1-7 | `auth/AuthServiceTest#accountBannedByAdminCannotLogIn`, `#bannedAccountCannotRefreshItsToken`; `security/JwtAuthFilterTest#accountBannedAfterTheTokenWasIssuedIsRejectedWith403`; `admin/AdminUserServiceTest#banningAnAccountStoresStatusBannedAndRevokesItsTokens` |
| BR1-8 | `auth/AuthServiceTest#fifthWrongPasswordLocksTheAccountForFifteenMinutes` (AC1-2), `#loginAfterTheLockExpiresSucceedsAndClearsTheCounter`, `#lockedAccountDoesNotCountFurtherFailures` |
| BR1-9 | `admin/AdminUserServiceTest#unlockClearsTheTemporaryLockImmediately`, `#unlockOfAnAdminAccountOrAnUnknownIdIsRefused` |
| BR1-11 | `auth/AuthServiceTest#changingThePasswordRevokesOldTokensAndReturnsNewOnes`, `#resetPasswordConsumesTheOtpRevokesTokensAndUnlocksTheAccount`, `#tokensIssuedBeforeAPasswordChangeCanNoLongerBeRefreshed`, `#logoutStyleRevocationStampsTokensValidAfter`; `security/JwtAuthFilterTest#tokenIssuedBeforeTokensValidAfterGets401TokenRevoked` (AC1-4) |
| BR1-12 | `auth/AuthServiceTest#signupWithAnEmailAlreadyVerifiedIsRejectedWithEmailExists`, `#signupLosingTheRaceOnTheUniqueIndexAlsoReportsEmailExists`, `#signupOnAnUnverifiedEmailResendsTheCodeAndNeverOverwritesThePassword` |
| BR1-13 | `auth/AuthServiceTest#forgotPasswordForAnUnknownEmailSucceedsSilentlyWithoutSendingAnything` (AC1-5), `#forgotPasswordForABannedAccountAlsoSendsNothing`, `#resendVerificationNeverRevealsWhetherTheEmailExists` |
| BR1-14 | `mail/EmailServiceTest#smtpFailureIsReportedAs503EmailSendFailed`, `auth/AuthServiceTest#whenTheEmailCannotBeSentTheNewAccountIsRemoved`, `auth/otp/OtpServiceTest#emailFailureKeepsThePreviousCodeUntouched` |
| BR1-15 | `mail/EmailServiceTest#withoutMailHostOnlyLogsAndNeverTouchesSmtp` |
| BR1-16 | `plan/PlanCatalogTest` (AC1-6) |
| AC1-1 | `auth/AuthServiceTest#unverifiedAccountCannotLogInEvenWithTheRightPassword` |
| BR1-10 | `branch/BranchStaffIntegrationTest#createManagerStaffKdsValidationsAndWf1Login` |

## 4. Lịch sử

Xem [`CHANGELOG.md`](CHANGELOG.md).

## 5. Xác nhận

| Vai trò | Người | Đồng ý (ký / ngày) |
|---|---|---|
| Phụ trách WF1 | (chưa ghi) | |
| Trưởng nhóm | Trường Anh | |
