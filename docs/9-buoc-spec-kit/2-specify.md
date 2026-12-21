# Bước 2. Specify: viết yêu cầu

**Để làm gì:** Ghi hệ thống phải làm gì và thế nào là đạt, chưa nói cách code.

**Lời nói mẫu:**

> "Mỗi luật có mã riêng. Nhờ mã này nhóm em lần được từ yêu cầu tới test và code."

## Cách đọc một luật

| Ký hiệu | Nghĩa |
|---|---|
| `BR4-7` | Luật số 7 của WF4 |
| `AC4-2` | Cách nghiệm thu: cho trước, khi làm, thì kết quả |
| `WHEN` / `IF … THEN` / `SHALL` | Khi có việc / nếu sai thì / phải |
| O, M, S, K, A | Owner, Manager, Staff, bếp (KDS), Admin |

## WF1 Tài khoản

**Phụ trách:** (nhóm điền)

**Bài toán:** Chủ nhà hàng tự đăng ký, nhân viên được chủ tạo tài khoản. Hệ thống phải chặn người dò mật khẩu và chặn nhà hàng bị khoá hoặc hết gói.

| Tình huống | Hệ thống phải làm | Luật |
|---|---|---|
| Dò mật khẩu | Sai lần 1 đến 4: 401, báo còn mấy lần. Sai lần 5: 429, khoá 15 phút | BR1-8 |
| OTP | 6 chữ số, sống 10 phút, sai 5 lần thì huỷ | BR1-2, BR1-3, BR1-4 |
| Đổi mật khẩu ở máy A | Token ở máy B hết dùng được | BR1-11 |
| Gói hết hạn | Owner, Manager bị chặn; Staff, KDS vẫn phục vụ khách | BR1-20 |

**Viết trong spec như sau:**

- **BR1-8 [X]:** IF nhập sai mật khẩu **5 lần liên tiếp**, THEN THE hệ thống SHALL khoá tạm tài khoản **15 phút** và trả `ACCOUNT_TEMPORARILY_LOCKED` (429). Mỗi lần sai trước đó trả `INVALID_CREDENTIALS` kèm số lần còn lại.
- **AC1-2** (BR1-8): **Given** tài khoản đã xác thực, **When** nhập sai mật khẩu 5 lần liên tiếp, **Then** lần thứ 5 nhận 429 `ACCOUNT_TEMPORARILY_LOCKED`, và đăng nhập đúng trong 15 phút sau vẫn bị từ chối.

<details>
<summary>Toàn bộ 20 luật của WF1 Tài khoản</summary>

- **BR1-16:** Owner xem các gói đang bán. Starter Trial được hiển thị riêng. Khi đã đăng ký gói trả phí, API trả chi tiết gói hiện tại và danh sách các gói khác đang bán. Gói hiện tại vẫn hiển thị nếu đã ngừng bán hoặc hết hạn.
- **BR1-17:** Owner mua hoặc gia hạn bằng VietQR. Giá và kỳ được lưu khi tạo yêu cầu. Webhook ký hợp lệ chỉ kích hoạt khi mã yêu cầu, số tiền và tài khoản nhận khớp. Gửi lại cùng giao dịch không tạo thêm lần gia hạn. Gia hạn cùng gói còn hạn tính từ ngày hết hạn hiện tại. Super Admin quản lý danh mục gói. Chuyển khoản VietQR yêu cầu Owner xác nhận từng lần.
- **BR1-18:** Owner có hồ sơ nhà hàng được phép tra cứu bằng BIN 6 chữ số và số tài khoản 6–19 chữ số. Backend trả tên chủ tài khoản, chờ Casso tối đa 5 giây và không trả thông tin xác thực. Hai màn cấu hình tự tra cứu sau 700 ms dừng nhập và cho phép nhập tay nếu chưa có kết quả.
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
- **BR1-19 [S]:** WHILE nhà hàng bị ADMIN khoá (`inactive`), THE hệ thống SHALL chặn mọi API quản lý của OWNER, MANAGER, STAFF, KDS bằng 409 `RESTAURANT_INACTIVE` (trừ `/api/users/me`, `/api/restaurants/owned/**`), và chặn mọi API của phiên khách đang ngồi bàn bằng 400 `RESTAURANT_NOT_ACTIVE`; mở khoá thì dùng lại ngay, không cần đăng nhập lại.
- **BR1-20 [X]:** IF gói dịch vụ của nhà hàng đã hết hạn, THEN THE hệ thống SHALL từ chối API quản lý của OWNER và MANAGER bằng 409 `SUBSCRIPTION_EXPIRED` (trừ `/api/users/me`, `/api/restaurants/owned/**`); STAFF và KDS SHALL vẫn phục vụ khách bình thường.

</details>

<details>
<summary>7 tiêu chí nghiệm thu</summary>

- **AC1-1** (BR1-6): **Given** tài khoản OWNER chưa nhập OTP, **When** đăng nhập đúng mật khẩu, **Then** nhận 403 `ACCOUNT_NOT_VERIFIED`.
- **AC1-2** (BR1-8): **Given** tài khoản đã xác thực, **When** nhập sai mật khẩu 5 lần liên tiếp, **Then** lần thứ 5 nhận 429 `ACCOUNT_TEMPORARILY_LOCKED`, và đăng nhập đúng trong 15 phút sau vẫn bị từ chối.
- **AC1-3** (BR1-4): **Given** OTP vừa gửi, **When** nhập sai 5 lần rồi nhập đúng, **Then** lần sai thứ 5 nhận `OTP_TOO_MANY_ATTEMPTS` và lần nhập đúng sau đó vẫn bị từ chối (phải xin mã mới).
- **AC1-4** (BR1-11): **Given** người dùng đang đăng nhập ở hai máy, **When** đổi mật khẩu ở máy A, **Then** token cũ ở máy B nhận 401.
- **AC1-5** (BR1-13): **Given** email không có tài khoản, **When** gọi quên mật khẩu, **Then** nhận 200 và không có email nào được gửi.
- **AC1-6** (BR1-19): **Given** ADMIN khoá nhà hàng, **When** OWNER, MANAGER, STAFF, KDS gọi API quản lý hoặc khách đang ngồi bàn gọi API phiên, **Then** đều bị từ chối; **When** ADMIN mở khoá, **Then** các API đó chạy lại.
- **AC1-7** (BR1-20): **Given** gói của nhà hàng đã hết hạn, **When** OWNER hoặc MANAGER gọi API quản lý, **Then** nhận 409 `SUBSCRIPTION_EXPIRED`; STAFF và KDS vẫn gọi được; OWNER vẫn mở được hồ sơ và trang gia hạn.

</details>

<details>
<summary>Bảng API</summary>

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
| GET | `/api/admin/dashboard` | A | Số liệu tổng: nhà hàng, gói, tài khoản hoạt động / bị khoá, theo vai trò |
| GET | `/api/admin/restaurants`, `/{id}` | A | Danh sách / chi tiết nhà hàng |
| PATCH | `/api/admin/restaurants/{id}/status` | A | Khoá / mở nhà hàng |
| GET | `/api/admin/users`, `/{id}` | A | Danh sách / chi tiết tài khoản |
| PATCH | `/api/admin/users/{id}/status` | A | Khoá / mở tài khoản |
| POST | `/api/admin/users/{id}/unlock` | A | Mở khoá tạm do nhập sai mật khẩu |
| GET/POST/PUT/DELETE | `/api/admin/plans/**` | A | Quản lý gói (xoá chỉ khi chưa nhà hàng nào dùng) |
| GET | `/api/restaurants/owned/plans` | O | Đọc thông tin gói hiện tại và các gói đang bán của hệ thống |
| GET / POST | `/api/restaurants/owned/plan-payments` | O | Xem yêu cầu chờ, lịch sử thanh toán hoặc tạo yêu cầu VietQR mua/gia hạn theo gói và kỳ |
| POST | `/api/restaurants/bank-account/lookup` | O | Tra cứu tên chủ tài khoản từ BIN và số tài khoản qua Casso, không lưu kết quả |
| POST | `/api/subscriptions/casso/webhook` | Casso (HMAC) | Xác nhận chuyển khoản vào tài khoản nền tảng |

</details>

Bản gốc: [SPEC.md](../../.sdd/specs/wf1-auth/SPEC.md)

## WF2 Nhà hàng, bàn

**Phụ trách:** Đức

**Bài toán:** Một nhà hàng có nhiều chi nhánh, mỗi chi nhánh có khu vực và bàn. Mỗi bàn có QR riêng và trạng thái hiện ngay trên sơ đồ.

| Tình huống | Hệ thống phải làm | Luật |
|---|---|---|
| Gói cho 2 chi nhánh, tạo cái thứ 3 | Từ chối, kể cả khi một chi nhánh đang tắt | BR2-2 |
| 6 khách cùng quét QR bàn T01 | Một phiên duy nhất, bàn chuyển `UNAVAILABLE` | BR2-10 |
| Nhả bàn khi còn món đang nấu | Từ chối | BR2-7 |
| Nhập Excel có 1 dòng sai | Không tạo bàn nào, báo đúng dòng sai | BR2-13, BR2-14 |

**Viết trong spec như sau:**

- **BR2-10 [X]:** IF hai khách quét QR cùng một bàn trống cùng lúc, THEN THE hệ thống SHALL chỉ mở **một** phiên bàn (INV-1), giữ bàn (`isAvailable = false`, trạng thái `UNAVAILABLE`) và phát **một** sự kiện `TABLE_STATUS_CHANGED`. Bàn SHALL chỉ chuyển `OCCUPIED` và phát `TABLE_OCCUPIED` khi phiên có đơn đầu tiên.
- **AC2-3** (BR2-10): **Given** bàn trống, **When** hai khách quét QR cùng lúc, **Then** chỉ có một phiên bàn, một sự kiện `TABLE_STATUS_CHANGED` và bàn ở `UNAVAILABLE`; **When** khách đặt đơn đầu tiên, **Then** bàn chuyển `OCCUPIED`.

<details>
<summary>Toàn bộ 23 luật của WF2 Nhà hàng, bàn</summary>

- **BR2-1 [U]:** THE hệ thống SHALL cho mỗi OWNER đúng **một** nhà hàng.
- **BR2-2 [X]:** IF tạo chi nhánh vượt số chi nhánh của gói, hoặc gói đã hết hạn, THEN THE hệ thống SHALL từ chối. Chi nhánh đang tắt hay đã xoá mềm **vẫn tính** vào hạn mức.
- **BR2-3 [X]:** IF tên chi nhánh trùng một chi nhánh khác của cùng nhà hàng (kể cả đã xoá mềm), THEN THE hệ thống SHALL từ chối.
- **BR2-4 [U]:** THE hệ thống SHALL cho một Manager quản lý nhiều chi nhánh; Staff và KDS gán vào chi nhánh cụ thể.
- **BR2-5 [X]:** IF Manager cố tạo Manager khác, nâng quyền một tài khoản, hoặc tự khoá chính mình, THEN THE hệ thống SHALL từ chối.
- **BR2-6 [X]:** IF chuyển bàn sang phòng khác chi nhánh hoặc phòng đang tắt, THEN THE hệ thống SHALL từ chối toàn bộ yêu cầu và không đổi bàn nào.
- **BR2-7 [X]:** IF nhả bàn khi bàn còn món chưa xong, THEN THE hệ thống SHALL từ chối.
- **BR2-8 [U]:** THE QR bàn SHALL chứa link `VITE_CUSTOMER_BASE_URL/?restaurantId=…&branchId=…&roomId=…&tableId=…`.
- **BR2-9 [E]:** WHEN trạng thái bàn đổi, THE hệ thống SHALL phát sự kiện STOMP kèm `version` ([system-arch mục 9.2](../../.sdd/global/system-arch.md)), chỉ sau khi đã ghi DB thành công.
- **BR2-10 [X]:** IF hai khách quét QR cùng một bàn trống cùng lúc, THEN THE hệ thống SHALL chỉ mở **một** phiên bàn (INV-1), giữ bàn (`isAvailable = false`, trạng thái `UNAVAILABLE`) và phát **một** sự kiện `TABLE_STATUS_CHANGED`. Bàn SHALL chỉ chuyển `OCCUPIED` và phát `TABLE_OCCUPIED` khi phiên có đơn đầu tiên.
- **BR2-11 [U]:** THE hệ thống SHALL cho OWNER và MANAGER được phân công đọc nhật ký hoạt động của chi nhánh; mọi truy vấn SHALL giới hạn theo `restaurantId` và `branchId` đã xác minh từ DB.
- **BR2-12 [U]:** THE API nhật ký hoạt động SHALL hỗ trợ tìm theo nội dung, lọc theo danh mục, vai trò, khoảng ngày, và phân trang tối đa 50 bản ghi mỗi trang; chi tiết SHALL chỉ trả bản ghi thuộc chi nhánh được yêu cầu.
- **BR2-13 [U]:** THE trang Quản lý phòng bàn SHALL cho phép OWNER/MANAGER tải mẫu, chọn file .xlsx hoặc .csv, xem trước và kiểm tra tên khu vực, tên bàn, sức chứa trước khi gửi nhập.
- **BR2-14 [X]:** IF yêu cầu nhập khu vực/bàn sai phạm vi chi nhánh, trùng tên trong file, vượt 50 khu vực hoặc 500 bàn, hoặc có sức chứa không phải số nguyên dương, THEN THE API SHALL từ chối toàn bộ payload trước khi tạo bản ghi.
- **BR2-15 [U]:** THE API POST /api/rooms/import SHALL tạo các khu vực và bàn đã xác thực trong một yêu cầu; mỗi khu vực có tối đa 100 bàn và mọi dữ liệu SHALL gắn với chi nhánh đã được xác minh từ DB.
- **BR2-16 [U]:** THE trang Quản lý phòng bàn SHALL cho phép tải danh sách bàn từ file .xlsx hoặc .csv vào khu vực đang chọn; file có cột Tên bàn và Số người, được xem trước và kiểm tra trước khi tạo, tối đa 100 bàn mỗi lần.
- **BR2-17 [U]:** THE hệ thống SHALL từ chối tạo, đổi tên hoặc chuyển bàn nếu trong cùng khu vực đã có bàn trùng tên (không phân biệt chữ hoa/thường); quy tắc áp dụng cho nhập thủ công, nhập file, chỉnh sửa và chuyển bàn.
- **BR2-18 [E]:** WHEN OWNER hoặc MANAGER cập nhật giờ phục vụ của chi nhánh thành công, THE hệ thống SHALL ghi nhật ký hoạt động thuộc chi nhánh đó, gồm người thực hiện và giờ trước/sau cho từng ngày đã thay đổi; nếu giờ không đổi thì SHALL NOT tạo nhật ký.
- **BR2-19 [U]:** THE hệ thống SHALL từ chối tạo hoặc đổi tên khu vực nếu chi nhánh đã có khu vực trùng tên, không phân biệt chữ hoa/thường; kiểm tra SHALL áp dụng cho nhập thủ công, sửa tên và nhập file.
- **BR2-21 [E]:** WHEN OWNER hoặc MANAGER thay đổi thành công thông tin chi nhánh, tài khoản ngân hàng riêng, nhân sự, phòng hoặc bàn, THE hệ thống SHALL ghi nhật ký hoạt động vào đúng chi nhánh, gồm người thực hiện và dữ liệu trước/sau đã thay đổi; thao tác không làm đổi dữ liệu SHALL NOT tạo nhật ký. Số tài khoản trong nhật ký SHALL được che, mã PIN và thông tin xác thực Casso SHALL NOT được ghi.
- **BR2-22 [S]:** WHILE phiên khách đang mở mà không còn món nào khác `cancelled` (khách chưa gọi món hoặc đã đổi chỗ), THE hệ thống SHALL cho OWNER, MANAGER và STAFF của chi nhánh giải phóng bàn từ Sơ đồ bàn: đóng phiên, đưa bàn về `AVAILABLE` và phát sự kiện trạng thái bàn, kể cả khi bàn đang hiện `AVAILABLE`. Hệ thống SHALL NOT tự đóng phiên khi khách rời màn hình. Bàn còn món thì áp dụng BR2-7.
- **BR2-23 [E]:** WHEN OWNER, MANAGER hoặc STAFF chuyển phiên khách đang mở từ bàn A sang bàn B cùng chi nhánh, THE hệ thống SHALL giữ nguyên phiên, giỏ, đơn, giá và trạng thái món; chuyển phiên và mọi đơn chưa thanh toán của phiên sang bàn B, đưa bàn A về trống, phát trạng thái hai bàn và ghi nhật ký. Bàn B có phiên mở nhưng không còn món nào khác `cancelled` thì phiên đó SHALL được đóng. IF bàn B còn món, THEN trả `TARGET_TABLE_OCCUPIED`; IF phiên không còn mở ở bàn A, THEN trả `SESSION_NOT_OPEN`; IF phiên đã thanh toán, THEN trả `SESSION_ALREADY_PAID`; IF bàn B, phòng hoặc chi nhánh đang tắt, hoặc bàn B thuộc chi nhánh khác, THEN từ chối. Không đổi dữ liệu nào khi từ chối. Hệ thống SHALL NOT gộp hay tách bàn.
- **BR2-20 [U]:** THE chi nhánh SHALL lưu cấu hình `autoAssignNewMenuItems`, mặc định `false`; OWNER hoặc MANAGER SHALL có thể bật/tắt cấu hình này trên trang thực đơn chi nhánh và trạng thái SHALL được trả về khi tải chi nhánh.

</details>

<details>
<summary>13 tiêu chí nghiệm thu</summary>

- **AC2-1** (BR2-2): **Given** gói cho 2 chi nhánh và đã có 2 (1 đang tắt), **When** tạo chi nhánh thứ 3, **Then** bị từ chối.
- **AC2-2** (BR2-7): **Given** bàn có món `cooking`, **When** nhân viên nhả bàn, **Then** bị từ chối và bàn vẫn `OCCUPIED`.
- **AC2-3** (BR2-10): **Given** bàn trống, **When** hai khách quét QR cùng lúc, **Then** chỉ có một phiên bàn, một sự kiện `TABLE_STATUS_CHANGED` và bàn ở `UNAVAILABLE`; **When** khách đặt đơn đầu tiên, **Then** bàn chuyển `OCCUPIED`.
- **AC2-4** (BR0-6): **Given** OWNER A và chi nhánh của OWNER B, **When** A gọi API xem chi nhánh của B, **Then** nhận 404.
- **AC2-5** (BR2-11, BR2-12): **Given** nhật ký ở nhiều chi nhánh và vai trò, **When** OWNER/MANAGER lọc, tìm kiếm hoặc chuyển trang trong một chi nhánh được phép, **Then** chỉ nhận các bản ghi phù hợp trong đúng chi nhánh đó.
- **AC2-6** (BR2-11): **Given** bản ghi audit thuộc chi nhánh khác, **When** người dùng đọc chi tiết qua branchId hiện tại, **Then** API trả 404.
- **AC2-7** (BR2-13, BR2-14, BR2-15): **Given** file Excel có các cột Tên khu vực, Tên bàn, Số người, **When** người dùng xem trước rồi xác nhận dữ liệu hợp lệ, **Then** các khu vực và bàn được tạo trong chi nhánh đang chọn; nếu file có lỗi, **Then** giao diện chỉ ra dòng lỗi và API không tạo dữ liệu.
- **AC2-8** (BR2-16): **Given** khu vực đang chọn và file Excel có tên bàn cùng số người, **When** người dùng xem trước rồi xác nhận, **Then** các bàn được thêm vào khu vực đó; file sai định dạng hoặc có dữ liệu không hợp lệ sẽ được báo lỗi trước khi gửi.
- **AC2-9** (BR2-17): **Given** một khu vực đã có bàn, **When** người dùng tạo, đổi tên hoặc chuyển bàn vào khu vực với tên trùng (không phân biệt chữ hoa/thường), **Then** hệ thống từ chối và hiển thị lỗi; tên trùng trong danh sách nhập mới cũng bị từ chối trước khi gửi.
- **AC2-10** (BR2-18): **Given** giờ phục vụ hiện tại của chi nhánh, **When** OWNER/MANAGER lưu khung giờ mới khác dữ liệu hiện tại, **Then** lịch sử hoạt động có bản ghi cấu hình với người thực hiện và giờ trước/sau của các ngày thay đổi; lưu lại cùng giờ không tạo bản ghi.
- **AC2-11** (BR2-19): **Given** chi nhánh đã có khu vực, **When** người dùng tạo, đổi tên hoặc nhập khu vực có tên trùng (không phân biệt chữ hoa/thường), **Then** hệ thống từ chối thao tác và dữ liệu hiện có không bị thay đổi.
- **AC2-13** (BR2-21): **Given** OWNER/MANAGER thay đổi thông tin nhân sự, phòng/bàn hoặc cài đặt chi nhánh, **When** thao tác lưu thành công, **Then** trang lịch sử hoạt động của chi nhánh tương ứng có mô tả và dữ liệu trước/sau; dữ liệu tài khoản ngân hàng nhạy cảm không xuất hiện đầy đủ.
- **AC2-14** (BR2-22): **Given** khách đã vào bàn 1 nhưng chưa gọi món rồi chuyển sang bàn 2, **When** Staff bấm **Giải phóng bàn** ở bàn 1 và xác nhận, **Then** phiên bàn 1 đóng, bàn 1 về `AVAILABLE`, phiên bàn 2 không đổi; **When** bàn còn món chưa huỷ, **Then** không có nút và API trả `NOT_PAYMENT_YET`.
- **AC2-15** (BR2-23): **Given** bàn 1 có đơn gồm món đang nấu, bàn 2 trống hoặc khách vừa quét QR chưa gọi món, **When** Staff bấm **Chuyển bàn**, chọn bàn 2 và xác nhận, **Then** bàn 1 trống, bàn 2 giữ đúng phiên, đơn, giá và trạng thái món; **When** hai người cùng chuyển một phiên, **Then** chỉ một người thành công; **When** bàn 2 còn món, **Then** nhận `TARGET_TABLE_OCCUPIED` và không có gì đổi.
- **AC2-12** (BR2-20): **Given** chi nhánh mới hoặc hiện có, **When** tải chi nhánh hoặc đổi công tắc tự động thêm món mới, **Then** chi nhánh mới mặc định tắt và giá trị đã chọn được giữ nguyên sau khi tải lại trang.

</details>

<details>
<summary>Bảng API</summary>

| Method | Đường dẫn | Quyền | Chức năng |
|---|---|---|---|
| POST | /api/rooms/import | O, M | Nhập hàng loạt khu vực và bàn đã được kiểm tra từ file Excel |
| POST / GET / PUT | `/api/restaurants/`, `/owned` | O | Tạo / xem / sửa nhà hàng của mình |
| GET / PUT | `/api/restaurants/bank-account` | O | Tài khoản ngân hàng mặc định (dùng cho thanh toán, WF3) |
| GET | `/api/branches/` | O, M | Danh sách chi nhánh (Manager: chi nhánh được gán) |
| POST | `/api/branches/` | O | Tạo chi nhánh (trong giới hạn gói) |
| GET / PUT | `/api/branches/{id}` | O, M | Xem / sửa chi nhánh (chỉ O sửa ngân hàng) |
| DELETE | `/api/branches/{id}` | O | Xoá mềm |
| PUT | `/api/branches/{id}/status` | O | Bật / tắt chi nhánh |
| GET / PUT / DELETE | `/api/branches/{branchId}/bank-account` | O (GET: O, M) | Ngân hàng riêng của chi nhánh |
| POST | `/api/branches/managers` | O | Thêm Manager |
| GET/POST/PUT/PATCH/DELETE | `/api/branches/{branchId}/staff/**` | O, M | Nhân sự chi nhánh (Staff, KDS), gán / gỡ, khoá |
| PUT | `/api/branches/{branchId}/manager` | O | Đổi Manager của chi nhánh |
| GET / POST / PUT | `/api/rooms/**` | O, M (GET: + S) | Phòng: tạo, đổi tên, bật/tắt |
| GET / PUT | `/api/tables/**` (xem, giữ/nhả, bật/tắt một bàn, ưu tiên) | O, M, S | Vận hành bàn |
| POST / PUT | `/api/tables/` (tạo), `/{id}` (sửa), `/change-room`, `/bulk-deactive` | O, M | Quản lý bàn |
| GET | `/api/branches/{branchId}/table-status`, `/{tableId}` | O, M, S, K | Ảnh chụp trạng thái bàn |
| GET | `/api/branches/{branchId}/audit-logs?search=&category=&role=&from=&to=&page=&limit=` | O, M | Nhật ký hoạt động theo chi nhánh, có tìm kiếm, lọc và phân trang |
| GET | `/api/branches/{branchId}/audit-logs/{logId}` | O, M | Chi tiết một nhật ký hoạt động trong chi nhánh |

</details>

Bản gốc: [SPEC.md](../../.sdd/specs/wf2-restaurant/SPEC.md)

## WF3 Thực đơn, thanh toán

**Phụ trách:** Tùng

**Bài toán:** Chủ quản lý món dùng chung cho cả chuỗi, mỗi chi nhánh đặt giá riêng. Khách ăn xong thì thu tiền mặt hoặc chuyển khoản VietQR.

| Tình huống | Hệ thống phải làm | Luật |
|---|---|---|
| Giá gốc 50.000đ, giá chi nhánh 45.000đ | Khách ở chi nhánh đó thấy 45.000đ | BR3-1 |
| Hoá đơn 185.000đ, khách đưa 200.000đ | Ghi thanh toán, thối 15.000đ | BR3-19 |
| Hoá đơn 185.000đ, khách đưa 150.000đ | `INSUFFICIENT_CASH`, không ghi gì | BR3-20 |
| Còn món đang nấu mà thu tiền | `BILL_NOT_READY` | BR3-17 |
| Bấm thu tiền hai lần | Trả lại kết quả cũ, không ghi thêm | BR3-21 |

**Viết trong spec như sau:**

- **BR3-21 [X]:** IF phiên đã có payment thành công, THEN THE hệ thống SHALL từ chối mọi yêu cầu thanh toán mới với `SESSION_ALREADY_PAID`; gửi lại cùng yêu cầu thì trả lại kết quả cũ, không tạo payment thứ hai (INV-2).
- **AC3-9** (BR3-21): **Given** phiên đã thanh toán, **When** gửi lại cùng yêu cầu thanh toán, **Then** không có payment thứ hai.

<details>
<summary>Toàn bộ 36 luật của WF3 Thực đơn, thanh toán</summary>

- **BR3-1 [U]:** THE giá hiệu lực của món tại chi nhánh SHALL là giá riêng chi nhánh nếu có (> 0), ngược lại là giá gốc.
- **BR3-2 [U]:** THE menu cho khách SHALL chỉ gồm món đang bật, không bị ẩn ở chi nhánh, thuộc danh mục đang bật.
- **BR3-3 [X]:** IF giá món gốc hoặc giá riêng ≤ 0, THEN THE hệ thống SHALL từ chối.
- **BR3-4 [X]:** IF tạo món trùng tên với món khác của cùng nhà hàng, THEN THE hệ thống SHALL từ chối.
- **BR3-5 [X]:** IF xoá danh mục còn món, THEN THE hệ thống SHALL từ chối.
- **BR3-6 [E]:** WHEN Owner, Manager hoặc KDS báo hết / còn món, THE hệ thống SHALL phát `menuItem:soldOut` tới nhân viên chi nhánh, Owner và mọi phiên bàn đang mở của chi nhánh.
- **BR3-7 [S]:** WHILE món đang hết trong ngày kinh doanh, THE hệ thống SHALL vẫn hiện món cho khách nhưng không cho thêm vào giỏ hay đặt.
- **BR3-8 [X]:** IF khách thêm hoặc đặt món đang hết, THEN THE hệ thống SHALL trả `MENU_ITEM_SOLD_OUT`.
- **BR3-9 [E]:** WHEN khách đặt món, THE hệ thống SHALL chụp lại tên, giá hiệu lực và thuế suất vào món trong đơn (INV-3).
- **BR3-10 [U]:** THE báo cáo món bán chạy SHALL xếp theo số lượng giảm dần và bỏ qua món đã huỷ.
- **BR3-11 [X]:** IF khoảng ngày báo cáo sai định dạng hoặc ngày bắt đầu sau ngày kết thúc, THEN THE hệ thống SHALL trả 400.
- **BR3-12 [U]:** THE món gốc SHALL chỉ xuất hiện trong menu của chi nhánh sau khi được gán thủ công hoặc gán tự động qua cấu hình `autoAssignNewMenuItems` đang bật của chi nhánh đó; tạo món gốc SHALL NOT tự gán vào chi nhánh đang tắt cấu hình này.
- **BR3-13 [E]:** WHEN Owner hoặc Manager gán món gốc đang bán cho chi nhánh, THE hệ thống SHALL tạo cấu hình món chi nhánh với giá được xác nhận và món SHALL xuất hiện trong danh sách thực đơn chi nhánh; menu khách SHALL tuân theo BR3-2 và BR3-7.
- **BR3-14 [E]:** WHEN OWNER hoặc MANAGER thay đổi thành công cấu hình menu của chi nhánh (gán món, giá riêng, ẩn/hiện hoặc trạng thái hết món), THE hệ thống SHALL ghi nhật ký hoạt động thuộc chi nhánh đó với dữ liệu trước/sau; thao tác không đổi giá trị SHALL NOT tạo nhật ký.
- **BR3-15 [U]:** THE định mức suất bán (`dailyQuota`, `weeklyQuota`, `monthlyQuota`) nếu khai báo SHALL là số nguyên dương và thoả mãn `ngày ≤ tuần ≤ tháng`; vi phạm trả `400 INVALID_MENU_QUOTA`.
- **BR3-16 [E]:** WHEN tổng số suất đã đặt (không tính món `cancelled`) chạm định mức ngày, tuần hoặc tháng (`remainingServings == 0`), THE hệ thống SHALL tự ẩn món khỏi menu khách và phát `menuItem:soldOut` (`hidden: true`); IF khách thêm giỏ/đặt vượt số suất còn lại, THEN THE hệ thống SHALL trả `400 MENU_ITEM_INSUFFICIENT_STOCK` (đã hết sạch suất thì trả `400 MENU_ITEM_SOLD_OUT`); WHEN huỷ món làm số suất còn lại > 0, THE hệ thống SHALL tự hiện lại món (nếu không bị ẩn thủ công).
- **BR3-35 [U]:** THE trạng thái hết món trong ngày SHALL lưu nguồn `source` là `MANUAL` (người bấm) hoặc `INVENTORY` (kho tự báo, WF5); kho SHALL chỉ mở lại món do chính kho đóng.
- **BR3-34 [E]:** WHEN OWNER tạo món gốc mới đang bán, THE hệ thống SHALL tự động gán món đó với giá gốc vào từng chi nhánh đang hoạt động cùng nhà hàng có `autoAssignNewMenuItems=true`; SHALL NOT gán ngược các món đã tạo trước lúc bật, và chi nhánh đang tắt giữ nguyên.
- **BR3-17 [X]:** IF còn món chưa huỷ chưa ở `ready` hoặc `served`, THEN THE hệ thống SHALL từ chối thanh toán với `BILL_NOT_READY`.
- **BR3-18 [X]:** IF số tiền gửi lên (`expectedTotal`) khác tổng hoá đơn hiện tại, THEN THE hệ thống SHALL trả `BILL_CHANGED` để người dùng tải lại hoá đơn.
- **BR3-19 [E]:** WHEN thu tiền mặt với `received ≥ total`, THE hệ thống SHALL ghi payment thành công với `change = received − total`.
- **BR3-20 [X]:** IF `received < total`, THEN THE hệ thống SHALL trả `INSUFFICIENT_CASH` và không ghi payment.
- **BR3-21 [X]:** IF phiên đã có payment thành công, THEN THE hệ thống SHALL từ chối mọi yêu cầu thanh toán mới với `SESSION_ALREADY_PAID`; gửi lại cùng yêu cầu thì trả lại kết quả cũ, không tạo payment thứ hai (INV-2).
- **BR3-22 [U]:** THE tài khoản nhận tiền SHALL là ngân hàng riêng của chi nhánh nếu có, ngược lại là ngân hàng mặc định của nhà hàng; mỗi yêu cầu chụp lại tài khoản nhận tại thời điểm tạo.
- **BR3-23 [X]:** IF chưa có tài khoản nhận tiền nào, THEN THE hệ thống SHALL trả `BANK_NOT_CONFIGURED` (409).
- **BR3-24 [U]:** THE nội dung chuyển khoản SHALL có dạng `DA` + 10 ký tự hex viết hoa, dùng để đối soát.
- **BR3-25 [X]:** IF nhân viên xác nhận chuyển khoản với số tiền khác hoá đơn, THEN THE hệ thống SHALL trả `AMOUNT_MISMATCH`, lưu lý do vào `lastFailure` và không đóng phiên.
- **BR3-26 [O]:** WHERE `WF5_CASSO_ENABLED=true`, THE hệ thống SHALL nhận webhook Casso và tự xác nhận giao dịch khớp số tài khoản, số tiền và nội dung.
- **BR3-27 [X]:** IF chữ ký `X-Casso-Signature` (HMAC-SHA512) sai, bị sửa, hoặc lệch quá **10 phút**, THEN THE hệ thống SHALL trả `INVALID_CASSO_SIGNATURE` và bỏ qua giao dịch.
- **BR3-28 [E]:** WHEN thanh toán thành công, THE hệ thống SHALL (1) đánh dấu các đơn đã thanh toán, (2) đóng phiên bàn và đưa bàn về `AVAILABLE`, (3) phát `order:paid`.
- **BR3-29 [X]:** IF khách đọc trạng thái payment của phiên khác, THEN THE hệ thống SHALL từ chối.
- **BR3-30 [U]:** THE báo cáo doanh thu SHALL chỉ tính payment thành công, tách tiền mặt / chuyển khoản; Manager chỉ thấy chi nhánh được gán.
- **BR3-31 [U]:** THE màn Thanh Toán SHALL in được hoá đơn khổ **80 mm**, kể cả của phiên vừa đóng.
- **BR3-32 [U]:** THE khoá Casso SHALL được lưu mã hoá AES-256 bằng `CASSO_MASTER_KEY` và không bao giờ trả về qua API.
- **BR3-33 [U]:** THE báo cáo thống kê `/api/payments/analytics` và `/api/payments/analytics/cell-payments` SHALL áp dụng múi giờ nhà hàng, tách kỳ hiện tại / kỳ trước, chỉ tính payment thành công (loại trừ thanh toán gói subscription), và lọc phạm vi chi nhánh theo `TenantService` cho Manager.
- **BR3-36 [U]:** THE hoá đơn, kết quả thanh toán và việc trả bàn SHALL theo bàn **hiện tại** của phiên. Chuyển bàn (BR2-23) SHALL NOT làm yêu cầu chuyển khoản đã tạo trước đó bị `BILL_CHANGED`; chỉ món, số tiền hoặc trạng thái món thay đổi mới tính là hoá đơn thay đổi.

</details>

<details>
<summary>13 tiêu chí nghiệm thu</summary>

- **AC3-1** (BR3-1): **Given** món gốc 50.000đ và giá riêng chi nhánh 45.000đ, **When** khách xem menu chi nhánh đó, **Then** thấy 45.000đ.
- **AC3-2** (BR3-6, BR3-8): **Given** khách đang mở menu, **When** KDS báo hết món X, **Then** màn khách cập nhật không cần F5, và thêm X vào giỏ nhận `MENU_ITEM_SOLD_OUT`.
- **AC3-3** (BR3-10): **Given** món A bán 5 (huỷ 2), món B bán 4, **When** xem món bán chạy, **Then** B đứng trên A (A tính 3).
- **AC3-4** (BR3-12, BR3-13): **Given** món gốc chưa được áp dụng tại chi nhánh và danh mục đang bật, **When** Owner hoặc Manager mở “Gán món vào chi nhánh”, chọn món và xác nhận giá, **Then** món xuất hiện trong danh sách thực đơn chi nhánh và menu khách của đúng chi nhánh đó nếu món không bị ẩn.
- **AC3-5** (BR3-14): **Given** OWNER/MANAGER cập nhật cấu hình menu chi nhánh, **When** thay đổi được lưu, **Then** lịch sử hoạt động của đúng chi nhánh hiển thị hành động và giá trị trước/sau.
- **AC3-6** (BR3-17): **Given** còn một món `cooking`, **When** thu tiền, **Then** nhận `BILL_NOT_READY`.
- **AC3-7** (BR3-19): **Given** hoá đơn 185.000đ, **When** thu tiền mặt 200.000đ, **Then** payment thành công, tiền thừa 15.000đ, bàn về `AVAILABLE`, mọi màn nhận `order:paid`.
- **AC3-8** (BR3-18, BR3-20): **Given** hoá đơn 185.000đ, **When** thu 150.000đ, **Then** nhận `INSUFFICIENT_CASH`; **When** gửi `expectedTotal` 180.000đ, **Then** nhận `BILL_CHANGED`.
- **AC3-9** (BR3-21): **Given** phiên đã thanh toán, **When** gửi lại cùng yêu cầu thanh toán, **Then** không có payment thứ hai.
- **AC3-10** (BR3-22, BR3-23): **Given** chi nhánh có ngân hàng riêng, **When** tạo VietQR, **Then** QR dùng tài khoản chi nhánh với đúng số tiền hoá đơn; **Given** không có ngân hàng nào, **Then** nhận `BANK_NOT_CONFIGURED`.
- **AC3-11** (BR3-25): **Given** yêu cầu chuyển khoản 185.000đ, **When** nhân viên xác nhận 180.000đ, **Then** nhận `AMOUNT_MISMATCH` và phiên vẫn mở.
- **AC3-12** (BR3-27): **Given** webhook Casso, **When** chữ ký bị sửa hoặc quá 10 phút, **Then** bị từ chối.
- **AC3-13** (BR3-34): **Given** có chi nhánh đang bật và chi nhánh đang tắt cấu hình, **When** tạo mới một món gốc đang bán, **Then** món chỉ được tự gán theo giá gốc cho chi nhánh đang bật; bật cấu hình không tự thêm lại các món đã tạo trước đó.
- **AC3-14** (BR3-36): **Given** khách đã tạo QR chuyển khoản ở bàn 1 rồi được chuyển sang bàn 2, **When** nhân viên xác nhận đúng số tiền, **Then** thanh toán thành công, hoá đơn ghi bàn 2 và bàn 2 được trả về trống.

</details>

<details>
<summary>Bảng API</summary>

| Method | Đường dẫn | Quyền | Chức năng |
|---|---|---|---|
| GET | `/api/categories` | O, M, S, K | Danh mục |
| POST / PUT / DELETE | `/api/categories/**` (+ `/activate`, `/deactivate`) | O | Quản lý danh mục |
| GET | `/api/default-menu-items`, `/{id}` | O, M, K | Món gốc |
| POST / PUT / DELETE | `/api/default-menu-items/**` (+ `/activate`, `/deactivate`) | O | Quản lý món gốc (xoá mềm) |
| GET | `/api/branches/{branchId}/menu` | O, M, S, K | Menu chi nhánh: giá hiệu lực, trạng thái hết món |
| GET | `/api/branches/{branchId}/menu/unassigned` | O, M | Liệt kê món gốc đang bán chưa được gán vào chi nhánh |
| POST | `/api/branches/{branchId}/menu/{defaultMenuItemId}` | O, M | Gán món gốc đang bán vào chi nhánh với giá bán ban đầu |
| PUT / DELETE | `/api/branches/{branchId}/menu/{id}/price` | O, M | Đặt / bỏ giá riêng chi nhánh |
| PUT | `/api/branches/{branchId}/menu/{id}/hidden` | O, M, K | Ẩn / hiện món tại chi nhánh |
| PUT | `/api/branches/{branchId}/menu/{id}/sold-out` | O, M, K | Báo hết món trong ngày (phát `menuItem:soldOut`) |
| PUT | `/api/branches/{branchId}/menu/{id}/quota` | O, M | Đặt / xóa định mức suất bán theo ngày, tuần, tháng cho món tại chi nhánh |
| GET | `/api/branches/{branchId}/menu/top-items`, `/api/menu/top-items` | O, M | Món bán chạy |
| GET | `/api/customer/bill` | G | Hoá đơn tạm tính của phiên |
| POST | `/api/customer/payment/pay-online` | G | Tạo yêu cầu chuyển khoản, trả `payment`, `bankAccount`, `qrUrl` (VietQR) |
| GET | `/api/customer/checkout/{paymentId}` | G | Trạng thái thanh toán: `{ paymentSuccess, amount, lastFailure }` |
| GET | `/api/payments/context` | O, M, S | Chi nhánh người dùng được thao tác |
| GET | `/api/payments/branches/{branchId}/tables`, `/tables/{tableId}/sessions` | O, M, S | Chọn bàn, phiên (gồm phiên vừa đóng để in lại) |
| GET | `/api/payments/sessions/{sessionId}/invoice` | O, M, S | Hoá đơn của phiên |
| POST | `/api/payments/sessions/{sessionId}/cash` | O, M, S | Thu tiền mặt: `{ received, expectedTotal }` |
| POST | `/api/payments/sessions/{sessionId}/qr` | O, M, S | Tạo VietQR cho bàn |
| GET | `/api/payments/sessions/{sessionId}/transfers` | O, M, S | Các yêu cầu chuyển khoản của phiên |
| POST | `/api/payments/{paymentId}/confirm` | O, M, S | Xác nhận chuyển khoản thủ công: `{ amount, bankReference }` |
| GET | `/api/payments/reports?from=yyyy-MM-dd&to=yyyy-MM-dd&branchId=` | O, M | Báo cáo doanh thu (Manager: chỉ chi nhánh được gán) |
| GET | `/api/payments/analytics?from=yyyy-MM-dd&to=yyyy-MM-dd&branchId=` | O, M | Thống kê toàn chuỗi / chi nhánh: KPI hôm nay & hôm qua, xu hướng kỳ hiện tại & kỳ trước, cơ cấu thanh toán, heatmap theo thứ/giờ, so sánh chi nhánh, vận hành bàn theo kỳ |
| GET | `/api/payments/analytics/cell-payments?from=&to=&dayIndex=&hour=&branchId=` | O, M | Chi tiết hóa đơn đã thanh toán theo ô khung giờ trên heatmap (không lộ khoá Casso/STK) |
| GET | `/api/payments/branches/{branchId}/analytics?period=7d\|30d\|this_month` | O, M | Thống kê nhanh theo chi nhánh (preset) |
| GET | `/api/payments/branches/{branchId}/analytics/cell-payments?from=&to=&dayIndex=&hour=` | O, M | Chi tiết hóa đơn theo ô khung giờ của chi nhánh |
| POST | `/api/payments/casso/webhook` | — (ký HMAC) | Casso báo giao dịch (chỉ khi `WF5_CASSO_ENABLED=true`) |

</details>

Bản gốc: [SPEC.md](../../.sdd/specs/wf3-menu-payment/SPEC.md)

## WF4 Gọi món, bếp

**Phụ trách:** Trường Anh

**Bài toán:** Khách cùng bàn dùng chung giỏ hàng trên điện thoại của mình. Đơn phải qua nhân viên duyệt rồi mới tới bếp.

| Tình huống | Hệ thống phải làm | Luật |
|---|---|---|
| Hai khách cùng bàn thêm món | Giỏ hai máy giống nhau | BR4-3, BR4-4 |
| Món `confirmed`, bếp bấm thẳng `ready` | Từ chối, phải qua `cooking` | BR4-7 |
| Sửa món đang nấu | `NOT_ALLOW_UPDATE` | BR4-9 |
| Đơn 100.000đ và 50.000đ, thuế 10%, huỷ món 50.000đ | Tổng còn 110.000đ | BR4-10 |
| Gọi nhân viên hai lần trong 60 giây | Lần hai bị từ chối, 429 | BR4-15 |

**Viết trong spec như sau:**

- **BR4-7 [X]:** IF yêu cầu đổi trạng thái món nhảy cóc hoặc lùi bước, THEN THE hệ thống SHALL từ chối.
- **AC4-2** (BR4-6, BR4-7): **Given** món `confirmed`, **When** bếp đặt thẳng `ready`, **Then** bị từ chối; đặt `cooking` thì được.

<details>
<summary>Toàn bộ 30 luật của WF4 Gọi món, bếp</summary>

- **BR4-1 [E]:** WHEN khách nhập tên ở bàn chưa có phiên mở, THE hệ thống SHALL mở phiên bàn mới và cấp `guestToken` hạn **12 giờ**; nếu bàn đã có phiên mở thì cho khách vào phiên đó. Lúc này bàn mới được giữ (`UNAVAILABLE`), chưa phải `OCCUPIED` (BR2-10).
- **BR4-24 [E]:** WHEN khách đặt đơn đầu tiên của phiên, THE hệ thống SHALL đánh dấu phiên `hasOrder = true` và chuyển bàn sang `OCCUPIED`.
- **BR4-25 [E]:** WHEN món chuyển sang `cooking`, THE hệ thống SHALL gọi WF5 trừ kho theo định lượng (BR5-9). IF trừ kho lỗi, THEN trạng thái món SHALL vẫn được giữ và hệ thống SHALL thử lại mỗi 30 giây.
- **BR4-2 [X]:** IF bàn, chi nhánh hoặc nhà hàng đang tắt, hoặc bàn không thuộc chi nhánh trong link, THEN THE hệ thống SHALL từ chối khách vào bàn.
- **BR4-3 [U]:** THE giỏ hàng SHALL dùng chung cho mọi khách cùng phiên bàn.
- **BR4-4 [E]:** WHEN giỏ chung thay đổi, THE hệ thống SHALL phát `cart:updated` tới mọi khách cùng phiên.
- **BR4-5 [X]:** IF hai khách sửa giỏ cùng lúc và bản giỏ đã cũ, THEN THE hệ thống SHALL trả `CART_CONFLICT` (409) thay vì ghi đè.
- **BR4-6 [U]:** THE trạng thái món SHALL đi đúng thứ tự `pending → confirmed → cooking → ready → served`, mỗi lần **một bước** ([system-arch mục 10.1](../../.sdd/global/system-arch.md)).
- **BR4-7 [X]:** IF yêu cầu đổi trạng thái món nhảy cóc hoặc lùi bước, THEN THE hệ thống SHALL từ chối.
- **BR4-8 [S]:** WHILE món ở `pending` hoặc `confirmed`, THE hệ thống SHALL cho khách và nhân viên sửa số lượng, ghi chú, hoặc huỷ món (luật chung `OrderItem.requireEditable()`).
- **BR4-9 [X]:** IF sửa hoặc huỷ món đã `cooking`, `ready` hoặc `served`, THEN THE hệ thống SHALL trả `NOT_ALLOW_UPDATE`.
- **BR4-10 [U]:** THE món `cancelled` SHALL vẫn nằm trong đơn để tra cứu nhưng không tính tiền (INV-4).
- **BR4-11 [X]:** IF phiên bàn đã thanh toán, THEN THE hệ thống SHALL từ chối mọi thao tác thêm, sửa, xoá món với `NOT_ALLOW_UPDATE` hoặc `ORDER_PAID`.
- **BR4-18 [E]:** WHEN khách đặt số lượng một món chưa nấu về 0, THE hệ thống SHALL chuyển món sang `cancelled` (xoá mềm, giữ số lượng gốc), tính lại tổng đơn và phát `order:update`; không xoá món hay đơn khỏi cơ sở dữ liệu.
- **BR4-19 [U]:** THE API cho khách SHALL chỉ trả bàn của chính khách (qua `?tableId=`), không trả danh sách mọi bàn của chi nhánh.
- **BR4-20 [O]:** WHERE nhân viên xem lịch sử đơn có truyền `tableId`, `paid` hoặc `guest`, THE hệ thống SHALL chỉ trả đơn trong ngày đã chọn khớp **mọi** điều kiện; `guest` khớp khi tên người đặt một món chứa chuỗi đó (không phân biệt hoa thường). Đơn ngoài chi nhánh trả `ORDER_NOT_FOUND` (404).
- **BR4-21 [E]:** WHEN khách bấm "Đã nhận" ở món `served` của phiên mình, THE hệ thống SHALL ghi `receivedAt` cho món (bấm lại không đổi giờ đã ghi), **không** đổi trạng thái món, và phát `order:update`. IF món chưa `served`, THEN trả `ITEM_NOT_SERVED` (400).
- **BR4-22 [U]:** THE nút "Báo món sai" của khách SHALL dùng lại API gọi nhân viên (`GENERAL_ASSISTANCE`, ghi chú kèm tên món), chịu cùng giới hạn 60 giây ở BR4-15.
- **BR4-23 [U]:** THE màn "Đơn theo bàn" SHALL cho lọc theo bàn và chỉ đơn còn món chờ duyệt; màn bếp SHALL cho gom món cùng tên và ghi chú trong mỗi cột (lọc, gom ở giao diện, không thêm API).
- **BR4-12 [E]:** WHEN nhân viên duyệt đơn, THE hệ thống SHALL chuyển mọi món `pending` của đơn sang `confirmed` và phát `order:confirm`.
- **BR4-13 [U]:** THE hàng đợi bếp SHALL gồm món `confirmed`, `cooking`, `ready` của chi nhánh, món đặt trước đứng trước.
- **BR4-14 [U]:** THE hệ thống SHALL phát mọi sự kiện đơn hàng qua **một chỗ duy nhất** là `OrderEvents.send`, trừ `order:paid` do `PaymentLifecycleService` (WF3) phát sau khi thanh toán ([system-arch mục 9.1](../../.sdd/global/system-arch.md)).
- **BR4-15 [X]:** IF một phiên gọi nhân viên lần nữa trong vòng **60 giây**, THEN THE hệ thống SHALL từ chối (429). Loại yêu cầu hợp lệ: `WET_TISSUES`, `REFILL_WATER`, `GENERAL_ASSISTANCE`, `CASH_PAYMENT`.
- **BR4-16 [E]:** WHEN khách gọi nhân viên, THE hệ thống SHALL tạo thông báo và phát `staff:call` tới Staff của chi nhánh và Owner.
- **BR4-26 [E]:** WHEN có khách gọi, THE màn admin-fe của Staff SHALL rung chuông và hiện thông báo gồm tên bàn, loại yêu cầu, ghi chú và giờ gọi ở **mọi trang**, giữ tới khi có người nhận hoặc quá 60 phút. Yêu cầu `CASH_PAYMENT` có thêm nút mở trang Thanh Toán. Cùng bàn gọi lại cùng yêu cầu thì gộp thành một dòng.
- **BR4-27 [U]:** THE nút chuông của Owner, Manager, Staff SHALL hiện thông báo thật lấy từ API: khách gọi, đơn mới, món nấu xong, tồn kho thấp; chỉ của chi nhánh mình được phép, và Staff SHALL không thấy tồn kho thấp. Số trên chuông là số thông báo chưa ai nhận.
- **BR4-28 [E]:** WHEN một người nhận thông báo, THE hệ thống SHALL ghi người nhận và phát `task-notif:taken` để các máy khác cập nhật. IF người khác đã nhận trước, THEN trả `TASK_ALREADY_TAKEN` (409); cùng người bấm lại thì trả kết quả cũ. IF thông báo ngoài phạm vi, THEN trả 404.
- **BR4-29 [E]:** WHEN đơn được duyệt hoặc món được mang ra, THE hệ thống SHALL tự đánh dấu đã nhận cho thông báo "Đơn mới" hoặc "Món đã xong" tương ứng.
- **BR4-30 [E]:** WHEN phiên được chuyển bàn (BR2-23), THE hệ thống SHALL phát `session:moved` tới khách; máy đang mở SHALL tự sang bàn mới, giữ tên, giỏ và đơn, không phải quét lại QR. Máy lỡ sự kiện SHALL tự sang bàn mới khi kết nối lại, dựa vào `tableId` trong `GET /api/customer/cart`. Khách của phiên trống bị đóng ở bàn đích SHALL được mời nhập lại tên để vào phiên vừa chuyển tới. Màn nhân viên và bếp SHALL hiện tên bàn mới không cần F5.
- **BR4-17 [X]:** IF khách dùng `guestToken` của phiên khác hoặc đã hết hạn, THEN THE hệ thống SHALL trả 401 và không trả dữ liệu đơn.

</details>

<details>
<summary>12 tiêu chí nghiệm thu</summary>

- **AC4-1** (BR4-4) ✋: **Given** hai điện thoại cùng bàn, **When** máy 1 thêm món, **Then** giỏ máy 2 cập nhật trong 2 giây.
- **AC4-2** (BR4-6, BR4-7): **Given** món `confirmed`, **When** bếp đặt thẳng `ready`, **Then** bị từ chối; đặt `cooking` thì được.
- **AC4-3** (BR4-9): **Given** món `cooking`, **When** khách sửa số lượng, **Then** nhận `NOT_ALLOW_UPDATE`.
- **AC4-4** (BR4-10, INV-4): **Given** đơn 2 món 100.000đ và 50.000đ, thuế 10%, **When** huỷ món 50.000đ, **Then** tổng đơn là 110.000đ.
- **AC4-5** (BR4-11): **Given** phiên đã thanh toán, **When** khách đặt thêm món, **Then** bị từ chối.
- **AC4-7** (BR4-20): **Given** hôm nay bàn A có 1 đơn chưa trả, bàn B có 1 đơn đã trả, **When** lọc `paid=false`, **Then** chỉ thấy đơn bàn A.
- **AC4-8** (BR4-21): **Given** món đang `ready`, **When** khách bấm "Đã nhận", **Then** nhận `ITEM_NOT_SERVED`; khi món `served` thì được và trạng thái vẫn là `served`.
- **AC4-6** (BR4-15): **Given** khách vừa gọi nhân viên, **When** gọi lần nữa sau 30 giây, **Then** nhận 429.
- **AC4-9** (BR4-1, BR4-24): **Given** bàn trống, **When** nhiều khách cùng quét QR và nhập tên, **Then** mọi khách vào cùng một phiên, bàn ở `UNAVAILABLE`; **When** có đơn đầu tiên, **Then** bàn chuyển `OCCUPIED`.
- **AC4-10** (BR4-16, BR4-26): **Given** Staff đang mở admin-fe ở trang bất kỳ, **When** khách chọn trả tiền mặt và bấm "Gọi nhân viên", **Then** màn Staff hiện tên bàn, yêu cầu tiền mặt và nút mở trang Thanh Toán; tải lại trang vẫn còn; bấm "Đã xử lý" thì thông báo mất.
- **AC4-11** (BR4-27, BR4-28): **Given** hai Staff cùng chi nhánh thấy một thông báo, **When** người thứ nhất nhận, **Then** người thứ hai bấm nhận thì có 409 `TASK_ALREADY_TAKEN`; Staff chi nhánh khác không thấy thông báo và nhận 404.
- **AC4-12** (BR4-29): **Given** có thông báo "Đơn mới", **When** Staff duyệt đơn đó, **Then** thông báo thành đã nhận.
- **AC4-13** (BR4-30) ✋: **Given** điện thoại đang mở ở bàn 1 có đơn, **When** Staff chuyển sang bàn 2, **Then** điện thoại tự hiện bàn 2 với đúng đơn và giỏ; màn nhân viên và bếp hiện bàn 2; **When** máy khác quét QR bàn 2 và nhập tên, **Then** vào cùng phiên đó.

</details>

<details>
<summary>Bảng API</summary>

| Method | Đường dẫn | Chức năng |
|---|---|---|
| POST | `/api/customer/auth/{restaurantId}/{branchId}/{tableId}` | Khách nhập tên (`{ "name" }`, tối đa 50 ký tự), nhận `guestToken`; mở phiên nếu bàn chưa có |
| GET | `/api/customer/restaurants/{restaurantId}/{branchId}?tableId=` | Thông tin nhà hàng, chi nhánh; có `tableId` thì kèm `table` (tên bàn, tên phòng của khách) |
| GET | `/api/customer/menu/{restaurantId}/{branchId}` | Menu cho khách (BR3-1, BR3-2) |
| GET / DELETE | `/api/customer/cart` | Xem / xoá giỏ chung |
| POST | `/api/customer/cart/items` | Thêm món vào giỏ chung |
| PUT | `/api/customer/cart/items/{menuItemId}` | Đặt số lượng (0 = bỏ) |
| POST | `/api/customer/orders/{restaurantId}/{branchId}` | Đặt đơn: `{ tableId, note, orderItems: [{ menuItemId, quantity≥1, note, createdBy }] }` |
| GET | `/api/customer/orders/{tableId}` | Các đơn của phiên hiện tại |
| PUT | `/api/customer/orders/items/{orderItemId}/received` | Khách xác nhận đã nhận món `served` (BR4-21) |
| PUT | `/api/customer/orders/{orderId}` | Sửa món chưa nấu: `{ orderItems: [{ orderItemId, quantity≥0, note, updatedBy }] }`; `quantity = 0` là huỷ món (BR4-18) |
| POST | `/api/customer/call-staff` | Gọi nhân viên: `{ requestType, note }` |

| Method | Đường dẫn | Quyền | Chức năng |
|---|---|---|---|
| GET | `/orders/active` | O, M, S | Đơn chưa thanh toán của chi nhánh |
| PUT | `/orders/{orderId}/confirm` | O, M, S | Duyệt: mọi món `pending` → `confirmed` |
| PUT | `/orders/items/{itemId}` | O, M, S | Sửa số lượng / ghi chú món chưa nấu |
| PUT | `/orders/items/{itemId}/cancel` | O, M, S | Huỷ món chưa nấu |
| GET | `/orders?date=yyyy-MM-dd&tableId=&paid=&guest=` | O, M, S | Lịch sử đơn theo ngày (mặc định hôm nay); lọc thêm theo bàn, đã/chưa thanh toán, tên khách (BR4-20) |
| GET | `/orders/{orderId}` | O, M, S | Chi tiết một đơn: món, người đặt, người sửa, giờ, tiền trước thuế, thuế, tổng (BR4-20) |
| GET | `/kitchen/items` | O, M, S, K | Hàng đợi bếp: món `confirmed`/`cooking`/`ready`, đặt trước lên trước |
| PUT | `/kitchen/items/{itemId}/status` | O, M, S, K | `{ "status": "cooking" \| "ready" \| "served" }` |
| GET | `/api/task-notifs` | O, M, S | Thông báo 24 giờ gần nhất của các chi nhánh được phép xem, mới nhất trước, tối đa 100 (BR4-27) |
| PUT | `/api/task-notifs/{id}/take` | O, M, S | Nhận một thông báo (BR4-28) |

</details>

Bản gốc: [SPEC.md](../../.sdd/specs/wf4-ordering/SPEC.md)

## WF5 Kho

**Phụ trách:** Linh

**Bài toán:** Kho theo dõi nguyên liệu từng chi nhánh, tự trừ khi bếp nấu và tự báo hết món khi thiếu nguyên liệu.

| Tình huống | Hệ thống phải làm | Luật |
|---|---|---|
| Đang có 1 kg bò giá 200.000đ, nhập 1 kg giá 260.000đ | Tồn 2 kg, giá vốn 230.000đ/kg | BR5-6 |
| Nấu 2 phần phở, mỗi phần 80 g | Trừ đúng 160 g, bấm hai lần vẫn 160 g | BR5-9, BR5-10 |
| Bò còn 100 g, nấu 1 phần | Còn 20 g, không đủ một phần, món tự báo hết | BR5-13 |
| Kiểm kê lệch 800.000đ trên 10.000.000đ | Lệch 8%, quá 5%, chờ Owner duyệt | BR5-20 |
| Còn 9 kg, lập phiếu chuyển 10 kg sang chi nhánh khác | Từ chối cả phiếu, tồn vẫn 9 kg; chuyển đúng 9 kg thì được | BR5-21 |

**Viết trong spec như sau:**

- **BR5-10 [U]:** THE hệ thống SHALL trừ kho tối đa một lần cho mỗi món trong đơn (INV5-2), kể cả khi yêu cầu bị gửi lại hoặc bếp gom nhiều món một lần bấm.
- **AC5-2** (BR5-9, BR5-10): **Given** Phở bò định lượng 80 g thịt bò, bàn gọi 2 phần, **When** bếp bấm "Bắt đầu nấu" hai lần liên tiếp, **Then** tồn thịt bò giảm đúng 160 g.

<details>
<summary>Toàn bộ 26 luật của WF5 Kho</summary>

- **BR5-1 [U]:** THE mọi dữ liệu kho SHALL thuộc đúng nhà hàng và chi nhánh của người dùng; truy cập sai tenant trả 404 như các WF khác.
- **BR5-2 [X]:** IF tên nguyên liệu trùng trong cùng nhà hàng, hoặc `purchaseFactor` ≤ 0, hoặc `minStock` < 0, THEN THE hệ thống SHALL từ chối với `400`.
- **BR5-3 [X]:** IF định lượng có nguyên liệu không thuộc nhà hàng, trùng nguyên liệu, hoặc `quantity` ≤ 0, THEN THE hệ thống SHALL trả `RECIPE_INVALID`.
- **BR5-4 [X]:** IF xoá nguyên liệu còn tồn khác 0 ở bất kỳ chi nhánh nào hoặc đang nằm trong định lượng của món **chưa xoá** (kể cả món đang ẩn), THEN THE hệ thống SHALL trả `INGREDIENT_IN_USE`. Định lượng của món đã xoá không chặn; khi xoá nguyên liệu, hệ thống gỡ nó khỏi các định lượng đó để món đã xoá còn chờ bếp vẫn trừ được các nguyên liệu khác.
- **BR5-5 [X]:** IF nhập tồn đầu kỳ cho nguyên liệu đã có dòng sổ kho ở chi nhánh, THEN THE hệ thống SHALL trả `OPENING_ALREADY_SET`.
- **BR5-6 [E]:** WHEN phiếu nhập được xác nhận, THE hệ thống SHALL ghi một dòng `IMPORT` cho mỗi dòng phiếu, cộng tồn và cập nhật `avgCost` theo bình quân gia quyền, trong cùng một giao dịch.
- **BR5-7 [X]:** IF sửa, xác nhận lại hoặc huỷ phiếu đã `CONFIRMED`, THEN THE hệ thống SHALL trả `RECEIPT_ALREADY_CONFIRMED`.
- **BR5-8 [X]:** IF dòng phiếu có `quantity` ≤ 0 hoặc `unitPrice` < 0, THEN THE hệ thống SHALL từ chối với `400`.
- **BR5-9 [E]:** WHEN món chuyển từ `confirmed` sang `cooking`, THE hệ thống SHALL ghi `CONSUME` = định lượng × số lượng món cho từng nguyên liệu và trừ tồn.
- **BR5-10 [U]:** THE hệ thống SHALL trừ kho tối đa một lần cho mỗi món trong đơn (INV5-2), kể cả khi yêu cầu bị gửi lại hoặc bếp gom nhiều món một lần bấm.
- **BR5-11 [O]:** WHERE món chưa có định lượng, THE hệ thống SHALL không trừ kho và đánh dấu món "chưa định lượng" trong báo cáo.
- **BR5-12 [S]:** WHILE tồn âm, THE hệ thống SHALL vẫn cho bán và hiện cảnh báo; không chặn bếp.
- **BR5-13 [E]:** WHEN số phần còn nấu được của món tại chi nhánh (min của tồn ÷ định lượng) về 0, THE hệ thống SHALL báo hết món qua cơ chế WF3 với nguồn `INVENTORY`.
- **BR5-14 [E]:** WHEN tồn tăng làm số phần còn nấu được > 0, THE hệ thống SHALL tự mở lại món chỉ khi món đang hết do nguồn `INVENTORY`; món hết do người bấm tay giữ nguyên.
- **BR5-15 [U]:** THE thay đổi định lượng SHALL chỉ áp dụng cho các lần trừ kho sau thời điểm lưu.
- **BR5-16 [E]:** WHEN tồn xuống dưới `minStock`, THE hệ thống SHALL gửi một thông báo cho Manager của chi nhánh và Owner; không gửi lại cho tới khi tồn lên lại trên ngưỡng.
- **BR5-17 [X]:** IF ghi hủy hàng không có lý do hoặc `quantity` ≤ 0, THEN THE hệ thống SHALL từ chối với `400`; hợp lệ thì ghi `WASTE`.
- **BR5-18 [U]:** THE báo cáo hao hụt SHALL tính cả món bị huỷ sau khi đã `cooking` (nguyên liệu đã trừ ở BR5-9, tồn không đổi thêm).
- **BR5-19 [E]:** WHEN gửi kiểm kê, THE hệ thống SHALL cộng `ADJUST` = số đếm − tồn sổ tại `startedAt` vào tồn hiện tại để giữ các phát sinh sau thời điểm mở phiếu. Trên giao diện và Excel, ô trống dùng số sổ lúc mở phiếu, còn 0 là số đếm thực tế. Nếu sổ âm, người dùng phải nhập số đếm không âm.
- **BR5-20 [X]:** IF tổng giá trị chênh lệch kiểm kê vượt 5% giá trị tồn sổ, THEN THE hệ thống SHALL chuyển phiếu sang `PENDING_APPROVAL`, trả `STOCK_COUNT_NEEDS_APPROVAL`, và chỉ ghi `ADJUST` khi OWNER duyệt.
- **BR5-21 [E]:** WHEN chọn nguyên liệu chuyển, THE hệ thống SHALL hiển thị số dư chi nhánh gửi theo đơn vị gốc. Khi gửi, kiểm tra lại từng dòng, từ chối toàn bộ phiếu với `INVALID_FIELDS` nếu lượng gửi không dương hoặc vượt tồn hiện tại. Phiếu hợp lệ ghi `TRANSFER_OUT` ở chi nhánh gửi. Khi nhận, ghi `TRANSFER_IN` theo số thực nhận và ghi phần thiếu là `WASTE` ở chi nhánh gửi.
- **BR5-22 [X]:** IF nhận hoặc huỷ phiếu chuyển không ở `IN_TRANSIT`, hoặc hai chi nhánh khác nhà hàng, THEN THE hệ thống SHALL trả `TRANSFER_NOT_IN_TRANSIT` / 404.
- **BR5-23 [E]:** WHEN có thao tác ghi kho thành công, THE hệ thống SHALL ghi `audit_logs` của chi nhánh với người làm và giá trị trước/sau.
- **BR5-24 [U]:** THE báo cáo kho SHALL cho tồn đầu kỳ, nhập, xuất (`CONSUME`), hao hụt (`WASTE`), điều chỉnh và tồn cuối kỳ theo khoảng ngày và múi giờ nhà hàng.
- **BR5-25 [U]:** THE giá vốn món SHALL bằng Σ (định lượng × `avgCost`) làm tròn VND; lãi gộp = giá hiệu lực của món (BR3-1) − giá vốn.
- **BR5-26 [X]:** IF khoảng ngày sai định dạng hoặc ngày bắt đầu sau ngày kết thúc, THEN THE hệ thống SHALL trả 400.

</details>

<details>
<summary>8 tiêu chí nghiệm thu</summary>

- **AC5-1** (BR5-6): **Given** thịt bò tồn 1 kg giá vốn 200.000đ/kg, **When** xác nhận phiếu nhập 1 kg giá 260.000đ/kg, **Then** tồn 2 kg, giá vốn 230.000đ/kg.
- **AC5-2** (BR5-9, BR5-10): **Given** Phở bò định lượng 80 g thịt bò, bàn gọi 2 phần, **When** bếp bấm "Bắt đầu nấu" hai lần liên tiếp, **Then** tồn thịt bò giảm đúng 160 g.
- **AC5-3** (BR5-13, BR5-14): **Given** thịt bò còn 100 g, **When** bếp nấu 1 phần Phở bò (80 g), **Then** Phở bò hiện "Hết món" trên màn khách không cần F5; **When** nhập thêm 1 kg, **Then** món tự mở lại.
- **AC5-4** (BR5-14): **Given** Manager tự bấm hết món Phở bò, **When** nhập thêm thịt bò, **Then** món vẫn hết.
- **AC5-5** (BR5-16): **Given** `minStock` 500 g, **When** tồn rơi từ 600 g xuống 400 g rồi 300 g, **Then** Manager nhận đúng 1 thông báo.
- **AC5-6** (BR5-20): **Given** tồn sổ trị giá 10.000.000đ, **When** gửi kiểm kê lệch 800.000đ, **Then** nhận `STOCK_COUNT_NEEDS_APPROVAL`, tồn chưa đổi cho tới khi OWNER duyệt.
- **AC5-7** (BR5-25): **Given** món giá 65.000đ, giá vốn nguyên liệu 24.000đ, **When** xem báo cáo giá vốn, **Then** lãi gộp 41.000đ.
- **AC5-8** (BR5-1): **Given** hai OWNER của hai nhà hàng, **When** OWNER A đọc tồn chi nhánh của B, **Then** nhận 404.
- **AC5-20** (BR5-4): **Given** hành lá tồn 0, chỉ còn trong định lượng của món đã xoá, **When** OWNER xoá hành lá, **Then** xoá được; **Given** món đó chỉ bị ẩn, **Then** nhận `INGREDIENT_IN_USE`.

</details>

<details>
<summary>Bảng API</summary>

| Method | Đường dẫn | Quyền | Chức năng |
|---|---|---|---|
| GET | `/api/ingredients` | O, M, S, K | Danh sách nguyên liệu |
| POST / PUT / DELETE | `/api/ingredients/**` | O | Quản lý nguyên liệu (xoá mềm) |
| GET / POST / PUT / DELETE | `/api/suppliers/**` | O (GET: O, M) | Nhà cung cấp |
| GET / PUT | `/api/default-menu-items/{id}/recipe` | GET: O, M, K · PUT: O | Định lượng món |
| GET | `/api/branches/{branchId}/stocks?lowOnly=` | O, M, S, K | Tồn chi nhánh, số phần còn nấu được |
| POST | `/api/branches/{branchId}/stocks/opening` | O, M | Tồn đầu kỳ (một lần cho mỗi nguyên liệu) |
| GET | `/api/branches/{branchId}/stocks/{ingredientId}/movements?from=&to=` | O, M | Thẻ kho |
| GET / POST | `/api/branches/{branchId}/stock-receipts` | O, M | Danh sách / tạo phiếu nhập nháp |
| PUT | `/api/branches/{branchId}/stock-receipts/{id}` | O, M | Sửa phiếu nháp |
| POST | `/api/branches/{branchId}/stock-receipts/{id}/confirm`, `/cancel` | O, M | Xác nhận / huỷ phiếu nhập |
| POST | `/api/branches/{branchId}/stock-wastes` | O, M, K | Ghi hủy hàng |
| POST | `/api/branches/{branchId}/stock-counts` | O, M | Bắt đầu kiểm kê |
| PUT | `/api/branches/{branchId}/stock-counts/{id}` | O, M | Nhập số đếm |
| POST | `/api/branches/{branchId}/stock-counts/{id}/submit` | O, M | Gửi kiểm kê |
| POST | `/api/branches/{branchId}/stock-counts/{id}/approve` | O | Duyệt kiểm kê lệch lớn |
| POST | `/api/branches/{branchId}/stock-transfers` | O, M | Tạo phiếu chuyển kho |
| POST | `/api/stock-transfers/{id}/receive`, `/cancel` | O, M | Nhận / huỷ phiếu chuyển |
| GET | `/api/branches/{branchId}/inventory/report?from=&to=`, `/api/inventory/report?from=&to=` | O, M (chuỗi: O) | Nhập, xuất, tồn, hao hụt |
| GET | `/api/inventory/menu-costs?branchId=` | O, M | Giá vốn và lãi gộp từng món |
| GET | `/api/inventory/locations` | O, M | Mã và tên điểm nhận cùng nhà hàng, cờ accessible xác định nơi được thao tác |
| GET | `/api/branches/{branchId}/stock-counts`, `/api/branches/{branchId}/stock-transfers` | O, M | Phiếu kiểm kê, chuyển đi và đến |

</details>

Bản gốc: [SPEC.md](../../.sdd/specs/wf5-inventory/SPEC.md)

---

[← Bước 1](1-constitution.md) | [Mục lục](README.md) | [Bước 3 →](3-clarify.md)
