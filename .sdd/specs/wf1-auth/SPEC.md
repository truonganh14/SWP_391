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
| POST | `/auth/verify-email` | — | Xác thực email bằng OTP (body thêm `captchaId`, `captchaAnswer` khi bị yêu cầu captcha) |
| GET | `/auth/captcha` | — | Lấy captcha mới: `{captchaId, image (data URL PNG), expiresInSeconds}` |
| POST | `/auth/resend-verify-email` | — | Gửi lại OTP |
| POST | `/auth/login` | — | Đăng nhập, trả `accessToken`, `refreshToken`, `user`, `isFirstLogin` |
| POST | `/auth/refresh` | — | Cấp access token mới |
| POST | `/auth/logout` | Đã đăng nhập | Thu hồi mọi token |
| POST | `/auth/forgot-password` | — | Gửi OTP đặt lại mật khẩu |
| POST | `/auth/reset-password` | — | Đặt lại mật khẩu bằng OTP (body thêm `captchaId`, `captchaAnswer` khi bị yêu cầu captcha) |
| PUT | `/api/users/me/password` | Đã đăng nhập | Đổi mật khẩu (trả token mới) |
| GET / PUT | `/api/users/me` | Đã đăng nhập | Xem / sửa hồ sơ |
| GET | `/api/admin/dashboard` | A | Số liệu tổng: nhà hàng, gói (số nhà hàng đang dùng / đã hết hạn theo từng gói), tài khoản hoạt động / bị khoá, theo vai trò, `revenue` (doanh thu bán gói hôm nay / 7 ngày / 30 ngày: `amount`, `payments`; tính từ `restaurants.subscriptionPayments`, ngày theo giờ Việt Nam) |
| GET | `/api/admin/restaurants`, `/{id}` | A | Danh sách / chi tiết nhà hàng |
| PATCH | `/api/admin/restaurants/{id}/status` | A | Khoá / mở nhà hàng |
| GET | `/api/admin/users`, `/{id}` | A | Danh sách / chi tiết tài khoản |
| PATCH | `/api/admin/users/{id}/status` | A | Khoá / mở tài khoản |
| POST | `/api/admin/users/{id}/unlock` | A | Mở khoá tạm do nhập sai mật khẩu |
| GET | `/api/admin/transactions`, `/transactions/summary`, `/transactions/export` | A | Lịch sử thanh toán gói toàn hệ thống (chỉ đọc): lọc `q`, `plan`, `from`, `to` (yyyy-MM-dd, giờ VN), phân trang, tổng hợp, xuất CSV |
| GET/POST/PUT/DELETE | `/api/admin/plans/**` | A | Quản lý gói (xoá chỉ khi chưa nhà hàng nào dùng) |
| GET | `/api/restaurants/owned/plans` | O | Đọc thông tin gói hiện tại và các gói đang bán của hệ thống |
| GET / POST | `/api/restaurants/owned/plan-payments` | O | Xem yêu cầu chờ, lịch sử thanh toán hoặc tạo yêu cầu VietQR mua/gia hạn theo gói và kỳ |
| POST | `/api/restaurants/bank-account/lookup` | O | Tra cứu tên chủ tài khoản từ BIN và số tài khoản qua Casso, không lưu kết quả |
| POST | `/api/subscriptions/casso/webhook` | Casso (HMAC) | Xác nhận chuyển khoản vào tài khoản nền tảng |

Owner gọi `POST /api/restaurants/owned/trial` để kích hoạt Starter Trial cho nhà hàng đủ điều kiện. API trả hồ sơ nhà hàng và mã `TRIAL_NOT_AVAILABLE` (409) nếu nhà hàng không đủ điều kiện. Nhà hàng mới bắt đầu chưa có gói. Trial kéo dài 10 ngày từ thời điểm Owner kích hoạt, chỉ cấp một lần và gửi lại yêu cầu không gia hạn trial. Các gói đã cấp giữ mốc hết hạn đã lưu.

**BR1-16:** Owner xem các gói đang bán. Starter Trial được hiển thị riêng. Khi đã đăng ký gói trả phí, API trả chi tiết gói hiện tại và danh sách các gói khác đang bán. Gói hiện tại vẫn hiển thị nếu đã ngừng bán hoặc hết hạn.

**BR1-17:** Owner mua hoặc gia hạn bằng VietQR. Giá và kỳ được lưu khi tạo yêu cầu. Webhook ký hợp lệ chỉ kích hoạt khi mã yêu cầu, số tiền và tài khoản nhận khớp. Gửi lại cùng giao dịch không tạo thêm lần gia hạn. Gia hạn cùng gói còn hạn tính từ ngày hết hạn hiện tại. Super Admin quản lý danh mục gói. Chuyển khoản VietQR yêu cầu Owner xác nhận từng lần.

**BR1-18:** Owner có hồ sơ nhà hàng được phép tra cứu bằng BIN 6 chữ số và số tài khoản 6–19 chữ số. Backend trả tên chủ tài khoản, chờ Casso tối đa 5 giây và không trả thông tin xác thực. Hai màn cấu hình tự tra cứu sau 700 ms dừng nhập và cho phép nhập tay nếu chưa có kết quả.

- **BR1-1 [U]:** THE hệ thống SHALL lưu mật khẩu bằng bcrypt và yêu cầu mật khẩu dài **8–72 ký tự**, có cả chữ và số.
- **BR1-2 [E]:** WHEN chủ nhà hàng đăng ký, THE hệ thống SHALL tạo tài khoản OWNER chưa xác thực và gửi OTP **6 chữ số** tới email.
- **BR1-3 [U]:** THE OTP SHALL hết hạn sau **10 phút**.
- **BR1-4 [X]:** IF OTP bị nhập sai **6 lần**, THEN THE hệ thống SHALL trả `CAPTCHA_REQUIRED` và từ lần thử thứ 7 chỉ nhận OTP kèm `captchaId` + `captchaAnswer` hợp lệ (lấy ở `GET /auth/captcha`; captcha dùng một lần, hết hạn sau 2 phút, không phân biệt hoa thường; thiếu trả `CAPTCHA_REQUIRED`, sai / hết hạn trả `CAPTCHA_INVALID` và không tính vào số lần thử OTP). IF tổng số lần thử đạt **10**, THEN THE hệ thống SHALL huỷ OTP và trả `OTP_TOO_MANY_ATTEMPTS`; OTP hết hạn trả `OTP_EXPIRED`; OTP sai trả `INVALID_OTP`. Áp dụng cho xác thực email và đặt lại mật khẩu.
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
- **BR1-19 [S]:** WHILE nhà hàng bị ADMIN khoá (`inactive`), THE hệ thống SHALL chặn mọi API quản lý của OWNER, MANAGER, STAFF, KDS bằng 409 `RESTAURANT_INACTIVE` (trừ `/api/users/me`, `/api/restaurants/owned/**`), và chặn mọi API của phiên khách đang ngồi bàn bằng 400 `RESTAURANT_NOT_ACTIVE`; mở khoá thì dùng lại ngay, không cần đăng nhập lại.
- **BR1-20 [S]:** WHEN ADMIN xem lịch sử thanh toán gói, THE hệ thống SHALL chỉ đọc `restaurants.subscriptionPayments` (không ghi), sắp mới nhất trước, lọc theo từ khoá / gói / khoảng ngày (bao gồm cả ngày kết thúc, giờ Việt Nam), trả 400 `INVALID_DATE` / `INVALID_DATE_RANGE` khi ngày sai, và chống CSV injection khi xuất (ô bắt đầu bằng `= + - @` được thêm dấu `'`).

## 2. Tiêu chí nghiệm thu (Given–When–Then)

Tiêu chí có dấu ✋ kiểm bằng tay; còn lại có test tự động (mục 3).

- **AC1-1** (BR1-6): **Given** tài khoản OWNER chưa nhập OTP, **When** đăng nhập đúng mật khẩu, **Then** nhận 403 `ACCOUNT_NOT_VERIFIED`.
- **AC1-2** (BR1-8): **Given** tài khoản đã xác thực, **When** nhập sai mật khẩu 5 lần liên tiếp, **Then** lần thứ 5 nhận 429 `ACCOUNT_TEMPORARILY_LOCKED`, và đăng nhập đúng trong 15 phút sau vẫn bị từ chối.
- **AC1-3** (BR1-4): **Given** OTP vừa gửi, **When** nhập sai 6 lần, **Then** lần sai thứ 6 nhận `CAPTCHA_REQUIRED` (OTP chưa bị huỷ); **And** lần nhập thứ 7 không kèm captcha vẫn nhận `CAPTCHA_REQUIRED`, kèm captcha đúng và OTP đúng thì được chấp nhận; **And** tổng 10 lần sai thì OTP bị huỷ (phải xin mã mới).
- **AC1-4** (BR1-11): **Given** người dùng đang đăng nhập ở hai máy, **When** đổi mật khẩu ở máy A, **Then** token cũ ở máy B nhận 401.
- **AC1-5** (BR1-13): **Given** email không có tài khoản, **When** gọi quên mật khẩu, **Then** nhận 200 và không có email nào được gửi.
- **AC1-6** (BR1-19): **Given** ADMIN khoá nhà hàng, **When** OWNER, MANAGER, STAFF, KDS gọi API quản lý hoặc khách đang ngồi bàn gọi API phiên, **Then** đều bị từ chối; **When** ADMIN mở khoá, **Then** các API đó chạy lại.

## 3. Truy vết (yêu cầu → test)

Đường dẫn test tính từ `src/test/java/com/dineaura/`. **CHƯA CÓ TEST** là khoảng trống: việc bổ sung nằm trong [`TASKS.md`](TASKS.md).

| Yêu cầu | Test tự động |
|---|---|
| BR1-1 | `user/UserServiceTest#createOperationalAccountRequiresValidPasswordAndHashesWithBcrypt` |
| BR1-2, BR1-6 | `restaurant/RestaurantIntegrationTest#signupLoginAndCreateWithDefaultsAndTrustedOwner` (luồng thành công) |
| BR1-3 | `auth/otp/OtpServiceTest#issueSendsSixDigitCodeStoresOnlyItsHashAndExpiresAfterTenMinutes`, `#expiredCodeIsRejectedWithOtpExpiredAndDeleted` |
| BR1-4 | `auth/otp/OtpServiceTest#sixthWrongAttemptAsksForCaptchaAndKeepsTheCode` (AC1-3), `#afterSixWrongAttemptsCorrectCodeWithValidCaptchaIsAccepted`, `#afterSixWrongAttemptsMissingCaptchaIsRejectedWithoutBurningAnAttempt`, `#afterSixWrongAttemptsWrongCaptchaIsRejectedWithoutCheckingTheOtp`, `#tenthWrongAttemptCancelsTheCodeEvenWithCaptcha`, `#correctCodeOnTheSixthAttemptNeedsNoCaptcha`, `#correctCodeBeyondTheTotalAttemptLimitIsRejected`; `auth/captcha/CaptchaServiceTest` |
| BR1-5 | `auth/otp/OtpServiceTest#throttleAllowsOneSendPerSixtySecondsAndFivePerHour`, `#secondRequestWithinSixtySecondsGets429` |
| BR1-7 | `auth/AuthServiceTest#accountBannedByAdminCannotLogIn`, `#bannedAccountCannotRefreshItsToken`; `security/JwtAuthFilterTest#accountBannedAfterTheTokenWasIssuedIsRejectedWith403`; `admin/AdminUserServiceTest#banningAnAccountStoresStatusBannedAndRevokesItsTokens` |
| BR1-8 | `auth/AuthServiceTest#fifthWrongPasswordLocksTheAccountForFifteenMinutes` (AC1-2), `#loginAfterTheLockExpiresSucceedsAndClearsTheCounter`, `#lockedAccountDoesNotCountFurtherFailures` |
| BR1-9 | `admin/AdminUserServiceTest#unlockClearsTheTemporaryLockImmediately`, `#unlockOfAnAdminAccountOrAnUnknownIdIsRefused` |
| BR1-11 | `auth/AuthServiceTest#changingThePasswordRevokesOldTokensAndReturnsNewOnes`, `#resetPasswordConsumesTheOtpRevokesTokensAndUnlocksTheAccount`, `#tokensIssuedBeforeAPasswordChangeCanNoLongerBeRefreshed`, `#logoutStyleRevocationStampsTokensValidAfter`; `security/JwtAuthFilterTest#tokenIssuedBeforeTokensValidAfterGets401TokenRevoked` (AC1-4) |
| BR1-12 | `auth/AuthServiceTest#signupWithAnEmailAlreadyVerifiedIsRejectedWithEmailExists`, `#signupLosingTheRaceOnTheUniqueIndexAlsoReportsEmailExists`, `#signupOnAnUnverifiedEmailResendsTheCodeAndNeverOverwritesThePassword` |
| BR1-13 | `auth/AuthServiceTest#forgotPasswordForAnUnknownEmailSucceedsSilentlyWithoutSendingAnything` (AC1-5), `#forgotPasswordForABannedAccountAlsoSendsNothing`, `#resendVerificationNeverRevealsWhetherTheEmailExists` |
| BR1-14 | `mail/EmailServiceTest#smtpFailureIsReportedAs503EmailSendFailed`, `auth/AuthServiceTest#whenTheEmailCannotBeSentTheNewAccountIsRemoved`, `auth/otp/OtpServiceTest#emailFailureKeepsThePreviousCodeUntouched` |
| BR1-15 | `mail/EmailServiceTest#withoutMailHostOnlyLogsAndNeverTouchesSmtp` |
| BR1-16 | `restaurant/RestaurantIntegrationTest#ownerSeesSalePlansAndSeparatesTheirCurrentPlan` |
| BR1-17 | `restaurant/RestaurantIntegrationTest#ownerBuysAndRenewsAfterSignedCassoWebhookWithoutDoubleCredit` |
| BR1-18 | `restaurant/BankAccountLookupTest`, `restaurant/RestaurantIntegrationTest#bankLookupRequiresOwnerAndValidInputs` |
| BR1-19 | `plan/PlanGuardInterceptorTest` (AC1-6), `customer/GuestAuthInterceptorTest` (AC1-6) |
| BR1-20 | `admin/AdminTransactionServiceTest` |
| AC1-1 | `auth/AuthServiceTest#unverifiedAccountCannotLogInEvenWithTheRightPassword` |
| BR1-10 | `branch/BranchStaffIntegrationTest#createManagerStaffKdsValidationsAndWf1Login` |

## 4. Lịch sử

Xem [`CHANGELOG.md`](CHANGELOG.md).

## 5. Xác nhận

| Vai trò | Người | Đồng ý (ký / ngày) |
|---|---|---|
| Phụ trách WF1 | (chưa ghi) | |
| Trưởng nhóm | Trường Anh | |
