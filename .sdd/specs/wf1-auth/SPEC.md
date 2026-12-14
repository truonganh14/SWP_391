# SPEC WF1: Tài khoản, phân quyền, quản trị

| Mục | Nội dung |
|---|---|
| Phiên bản | **1.4.0** |
| Trạng thái | **DRAFT**: chờ người phụ trách ký mục 5. Đủ chữ ký thì đổi thành **APPROVED**, gắn tag git `spec/wf1-auth/v1.4.0` |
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
| PATCH | `/api/admin/restaurants/{id}/status` | A | Khoá / mở nhà hàng (BR1-23) |
| POST | `/api/admin/restaurants/{id}/plan` | A | Kích hoạt / gia hạn gói (thủ công); ghi một dòng lịch sử `MANUAL` |
| GET | `/api/admin/users`, `/{id}` | A | Danh sách / chi tiết tài khoản |
| PATCH | `/api/admin/users/{id}/status` | A | Khoá / mở tài khoản |
| POST | `/api/admin/users/{id}/unlock` | A | Mở khoá tạm do nhập sai mật khẩu |
| GET/POST/PUT/DELETE | `/api/admin/plans/**` | A | Quản lý gói (xoá chỉ khi chưa nhà hàng nào dùng) |
| GET | `/api/plans` | O | OWNER xem (chỉ đọc) gói đang bán và gói hiện tại của nhà hàng mình; luôn cho phép kể cả khi gói hết hạn |
| POST | `/api/owner/plan-requests` | O | Gửi yêu cầu mua / gia hạn gói cho nhà hàng của mình (body: `planId`, `numberOfMonths`, `note?`) |
| GET | `/api/owner/plan-requests` | O | Lịch sử yêu cầu và lịch sử kích hoạt gói của nhà hàng mình |
| GET | `/api/admin/plan-requests` | A | Danh sách yêu cầu, lọc `status` (`PENDING`/`APPROVED`/`REJECTED`) và `restaurantId` |
| POST | `/api/admin/plan-requests/{id}/approve` | A | Duyệt: kích hoạt / gia hạn gói và đóng yêu cầu |
| POST | `/api/admin/plan-requests/{id}/reject` | A | Từ chối, kèm `reason` bắt buộc |
| GET | `/api/admin/plan-history` | A | Lịch sử kích hoạt gói toàn hệ thống, lọc `restaurantId` |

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
- **BR1-16 [U]:** THE hệ thống SHALL cho OWNER xem danh sách gói đang bán (kèm gói hiện tại của nhà hàng dù đã ngừng bán) qua `GET /api/plans`, chỉ đọc, không lộ số nhà hàng đang dùng; việc mua/gia hạn đi qua yêu cầu và ADMIN duyệt (BR1-17 → BR1-22), không thu tiền online (system-arch mục 2.2).
- **BR1-17 [E]:** WHEN OWNER gửi yêu cầu mua/gia hạn gói, THE hệ thống SHALL lưu yêu cầu `PENDING` gắn với nhà hàng của OWNER, kèm ảnh chụp gói (tên, số chi nhánh, số tháng, giá); mỗi nhà hàng chỉ có **một** yêu cầu `PENDING` tại một thời điểm (trùng trả `PLAN_REQUEST_PENDING`, 409), kể cả khi hai yêu cầu đến cùng lúc.
- **BR1-18 [X]:** IF gói được chọn không tồn tại hoặc `isActive = false`, THEN THE hệ thống SHALL trả `PLAN_NOT_AVAILABLE` (404); IF số tháng không có trong bảng giá của gói, THEN trả `INVALID_MONTHS` (400).
- **BR1-19 [E]:** WHEN ADMIN duyệt yêu cầu, THE hệ thống SHALL kích hoạt gói bằng đúng quy tắc của `POST /api/admin/restaurants/{id}/plan` (cùng gói còn hạn thì cộng dồn thời gian, ngược lại tính từ bây giờ; vượt giới hạn chi nhánh thì từ chối) và đặt yêu cầu thành `APPROVED`; nếu kích hoạt lỗi thì yêu cầu trở lại `PENDING`. WHEN ADMIN từ chối, THE hệ thống SHALL đặt `REJECTED` và lưu `reason` (bắt buộc), không đổi hạn gói.
- **BR1-20 [X]:** IF yêu cầu không còn `PENDING`, THEN THE hệ thống SHALL từ chối duyệt/từ chối lần nữa bằng `PLAN_REQUEST_CLOSED` (409), để hai ADMIN bấm cùng lúc không cộng thời gian hai lần.
- **BR1-21 [U]:** THE hệ thống SHALL ghi mỗi lần kích hoạt gói (thủ công hoặc qua duyệt yêu cầu) một dòng lịch sử chỉ-thêm gồm: nhà hàng, ảnh chụp gói, ADMIN thực hiện, nguồn (`MANUAL`/`REQUEST`), mã yêu cầu, hạn cũ và hạn mới. Sửa hay xoá gói sau đó không làm đổi lịch sử.
- **BR1-22 [U]:** THE hệ thống SHALL chỉ trả cho OWNER dữ liệu của nhà hàng mình (nhà hàng khác không thấy yêu cầu/lịch sử của nhau), và SHALL cho OWNER gửi yêu cầu, xem lịch sử ngay cả khi gói hết hạn hoặc nhà hàng bị khoá (để còn gia hạn).
- **BR1-23 [S]:** WHILE nhà hàng bị ADMIN khoá (`inactive`), THE hệ thống SHALL chặn mọi API quản lý của OWNER, MANAGER, STAFF, KDS bằng 409 `RESTAURANT_INACTIVE` (trừ `/api/users/me`, `/api/restaurants/owned`, `/api/plans`, `/api/owner/plan-requests`), và chặn mọi API của phiên khách đang ngồi bàn bằng 400 `RESTAURANT_NOT_ACTIVE`; mở khoá thì dùng lại ngay, không cần đăng nhập lại.

## 2. Tiêu chí nghiệm thu (Given–When–Then)

Tiêu chí có dấu ✋ kiểm bằng tay; còn lại có test tự động (mục 3).

- **AC1-1** (BR1-6): **Given** tài khoản OWNER chưa nhập OTP, **When** đăng nhập đúng mật khẩu, **Then** nhận 403 `ACCOUNT_NOT_VERIFIED`.
- **AC1-2** (BR1-8): **Given** tài khoản đã xác thực, **When** nhập sai mật khẩu 5 lần liên tiếp, **Then** lần thứ 5 nhận 429 `ACCOUNT_TEMPORARILY_LOCKED`, và đăng nhập đúng trong 15 phút sau vẫn bị từ chối.
- **AC1-3** (BR1-4): **Given** OTP vừa gửi, **When** nhập sai 5 lần rồi nhập đúng, **Then** lần sai thứ 5 nhận `OTP_TOO_MANY_ATTEMPTS` và lần nhập đúng sau đó vẫn bị từ chối (phải xin mã mới).
- **AC1-4** (BR1-11): **Given** người dùng đang đăng nhập ở hai máy, **When** đổi mật khẩu ở máy A, **Then** token cũ ở máy B nhận 401.
- **AC1-5** (BR1-13): **Given** email không có tài khoản, **When** gọi quên mật khẩu, **Then** nhận 200 và không có email nào được gửi.
- **AC1-6** (BR1-16): **Given** ADMIN đã tạo gói đang bán, **When** OWNER mở Gói Dịch Vụ, **Then** thấy gói đó cùng giá, số chi nhánh, tính năng; gói ngừng bán của owner khác không hiện.
- **AC1-7** (BR1-17, BR1-19, BR1-21): **Given** OWNER chưa có yêu cầu nào, **When** gửi yêu cầu gói Pro 3 tháng rồi ADMIN duyệt, **Then** nhà hàng có gói Pro với hạn đúng và lịch sử có 1 dòng `REQUEST`.
- **AC1-8** (BR1-20): **Given** yêu cầu đã `APPROVED`, **When** ADMIN bấm duyệt lần nữa, **Then** nhận 409 `PLAN_REQUEST_CLOSED` và hạn gói không đổi.
- **AC1-9** (BR1-22): **Given** hai OWNER của hai nhà hàng, **When** OWNER A gọi lịch sử, **Then** không thấy dòng nào của B.
- **AC1-10** (BR1-23): **Given** ADMIN khoá nhà hàng, **When** OWNER, MANAGER, STAFF, KDS gọi API quản lý hoặc khách đang ngồi bàn gọi API phiên, **Then** đều bị từ chối; **When** ADMIN mở khoá, **Then** các API đó chạy lại.

**Ngoài phạm vi (không làm):** thanh toán gói online, tự động gia hạn, landing page (system-arch mục 2.2, RFC-004 phương án A).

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
| BR1-17 | `plan/PlanRequestServiceTest#ownerGuiYeuCauLuuPendingKemAnhChupGoi` (AC1-7), `#daCoYeuCauPendingThiTraPlanRequestPending`, `#haiYeuCauCungLucBiChanBoiChiMucDuyNhat`; `plan/PlanIndexesTest#taoChiMucDuyNhatChiApDungChoYeuCauPending` |
| BR1-18 | `plan/PlanRequestServiceTest#goiNgungBanHoacKhongCoThiTraPlanNotAvailable`, `#soThangNgoaiBangGiaBiTuChoi`, `#ownerChuaCoNhaHangThiKhongGuiDuoc` |
| BR1-19 | `plan/PlanRequestServiceTest#duyetKichHoatDungQuyTacRoiGhiNguonRequest`, `#kichHoatLoiThiYeuCauTroVePending`, `#tuChoiGhiLyDoVaYeuCauDaDongThiBaoClosed`; `plan/PlanActivationServiceTest#giaHanCungGoiConHanThiCongDonVaGhiHanCu`, `#vuotGioiHanChiNhanhThiKhongKichHoatVaKhongGhiLichSu` |
| BR1-20 | `plan/PlanRequestServiceTest#duyetLanHaiBiChanVaKhongCongThoiGianLanNua` (AC1-8) |
| BR1-21 | `plan/PlanActivationServiceTest#kichHoatThuCongGhiMotDongLichSuMANUAL`, `#duyetYeuCauGhiNguonREQUESTKemMaYeuCau` |
| BR1-23 | `plan/PlanGuardInterceptorTest` (AC1-10), `customer/GuestAuthInterceptorTest` (AC1-10) |
| BR1-22 | `plan/PlanRequestServiceTest#lichSuChiTruyVanTheoNhaHangCuaOwner` (AC1-9), `#ownerChuaCoNhaHangThiLichSuRong`; `plan/PlanCatalogTest#duongDanDanhMucLuonDuocPhepKhiGoiHetHan` |
| AC1-1 | `auth/AuthServiceTest#unverifiedAccountCannotLogInEvenWithTheRightPassword` |
| BR1-10 | `branch/BranchStaffIntegrationTest#createManagerStaffKdsValidationsAndWf1Login` |

## 4. Lịch sử

Xem [`CHANGELOG.md`](CHANGELOG.md).

## 5. Xác nhận

| Vai trò | Người | Đồng ý (ký / ngày) |
|---|---|---|
| Phụ trách WF1 | (chưa ghi) | |
| Trưởng nhóm | Trường Anh | |
