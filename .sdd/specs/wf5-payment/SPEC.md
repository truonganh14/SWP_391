# SPEC WF5: Thanh toán và doanh thu

| Mục | Nội dung |
|---|---|
| Phiên bản | **1.1.0** |
| Trạng thái | **DRAFT**: chờ người phụ trách ký mục 5. Đủ chữ ký thì đổi thành **APPROVED**, gắn tag git `spec/wf5-payment/v1.1.0` |
| Phụ trách | Linh |
| Căn cứ | Code `main` commit `282d662` (sau PR #13) |
| Phần chung | [`system-arch.md`](../../global/system-arch.md): vai trò, quy ước API, phân quyền, dữ liệu, realtime, máy trạng thái, mã lỗi. [`constitution.md`](../../global/constitution.md): luật bất biến |

> Spec đã APPROVED thì **không sửa trong sprint**. Phát sinh thì ghi `SPEC_addendum.md` trong thư mục này, gộp vào bản sau. Đổi hợp đồng theo [system-arch mục 15](../../global/system-arch.md).

Ký hiệu loại yêu cầu (EARS) `[U] [E] [S] [O] [X]` và cột Quyền (O, M, S, K, A, G): xem đầu [`system-arch.md`](../../global/system-arch.md).

## 1. Yêu cầu

| Method | Đường dẫn | Quyền | Chức năng |
|---|---|---|---|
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

- **BR5-1 [X]:** IF còn món chưa huỷ chưa ở `ready` hoặc `served`, THEN THE hệ thống SHALL từ chối thanh toán với `BILL_NOT_READY`.
- **BR5-2 [X]:** IF số tiền gửi lên (`expectedTotal`) khác tổng hoá đơn hiện tại, THEN THE hệ thống SHALL trả `BILL_CHANGED` để người dùng tải lại hoá đơn.
- **BR5-3 [E]:** WHEN thu tiền mặt với `received ≥ total`, THE hệ thống SHALL ghi payment thành công với `change = received − total`.
- **BR5-4 [X]:** IF `received < total`, THEN THE hệ thống SHALL trả `INSUFFICIENT_CASH` và không ghi payment.
- **BR5-5 [X]:** IF phiên đã có payment thành công, THEN THE hệ thống SHALL từ chối mọi yêu cầu thanh toán mới với `SESSION_ALREADY_PAID`; gửi lại cùng yêu cầu thì trả lại kết quả cũ, không tạo payment thứ hai (INV-2).
- **BR5-6 [U]:** THE tài khoản nhận tiền SHALL là ngân hàng riêng của chi nhánh nếu có, ngược lại là ngân hàng mặc định của nhà hàng; mỗi yêu cầu chụp lại tài khoản nhận tại thời điểm tạo.
- **BR5-7 [X]:** IF chưa có tài khoản nhận tiền nào, THEN THE hệ thống SHALL trả `BANK_NOT_CONFIGURED` (409).
- **BR5-8 [U]:** THE nội dung chuyển khoản SHALL có dạng `DA` + 10 ký tự hex viết hoa, dùng để đối soát.
- **BR5-9 [X]:** IF nhân viên xác nhận chuyển khoản với số tiền khác hoá đơn, THEN THE hệ thống SHALL trả `AMOUNT_MISMATCH`, lưu lý do vào `lastFailure` và không đóng phiên.
- **BR5-10 [O]:** WHERE `WF5_CASSO_ENABLED=true`, THE hệ thống SHALL nhận webhook Casso và tự xác nhận giao dịch khớp số tài khoản, số tiền và nội dung.
- **BR5-11 [X]:** IF chữ ký `X-Casso-Signature` (HMAC-SHA512) sai, bị sửa, hoặc lệch quá **10 phút**, THEN THE hệ thống SHALL trả `INVALID_CASSO_SIGNATURE` và bỏ qua giao dịch.
- **BR5-12 [E]:** WHEN thanh toán thành công, THE hệ thống SHALL (1) đánh dấu các đơn đã thanh toán, (2) đóng phiên bàn và đưa bàn về `AVAILABLE`, (3) phát `order:paid`.
- **BR5-13 [X]:** IF khách đọc trạng thái payment của phiên khác, THEN THE hệ thống SHALL từ chối.
- **BR5-14 [U]:** THE báo cáo doanh thu SHALL chỉ tính payment thành công, tách tiền mặt / chuyển khoản; Manager chỉ thấy chi nhánh được gán.
- **BR5-15 [U]:** THE màn Thanh Toán SHALL in được hoá đơn khổ **80 mm**, kể cả của phiên vừa đóng.
- **BR5-16 [U]:** THE khoá Casso SHALL được lưu mã hoá AES-256 bằng `CASSO_MASTER_KEY` và không bao giờ trả về qua API.
- **BR5-17 [U]:** THE báo cáo thống kê `/api/payments/analytics` và `/api/payments/analytics/cell-payments` SHALL áp dụng múi giờ nhà hàng, tách kỳ hiện tại / kỳ trước, chỉ tính payment thành công (loại trừ thanh toán gói subscription), và lọc phạm vi chi nhánh theo `TenantService` cho Manager.

## 2. Tiêu chí nghiệm thu (Given–When–Then)

Tiêu chí có dấu ✋ kiểm bằng tay; còn lại có test tự động (mục 3).

- **AC5-1** (BR5-1): **Given** còn một món `cooking`, **When** thu tiền, **Then** nhận `BILL_NOT_READY`.
- **AC5-2** (BR5-3): **Given** hoá đơn 185.000đ, **When** thu tiền mặt 200.000đ, **Then** payment thành công, tiền thừa 15.000đ, bàn về `AVAILABLE`, mọi màn nhận `order:paid`.
- **AC5-3** (BR5-2, BR5-4): **Given** hoá đơn 185.000đ, **When** thu 150.000đ, **Then** nhận `INSUFFICIENT_CASH`; **When** gửi `expectedTotal` 180.000đ, **Then** nhận `BILL_CHANGED`.
- **AC5-4** (BR5-5): **Given** phiên đã thanh toán, **When** gửi lại cùng yêu cầu thanh toán, **Then** không có payment thứ hai.
- **AC5-5** (BR5-6, BR5-7): **Given** chi nhánh có ngân hàng riêng, **When** tạo VietQR, **Then** QR dùng tài khoản chi nhánh với đúng số tiền hoá đơn; **Given** không có ngân hàng nào, **Then** nhận `BANK_NOT_CONFIGURED`.
- **AC5-6** (BR5-9): **Given** yêu cầu chuyển khoản 185.000đ, **When** nhân viên xác nhận 180.000đ, **Then** nhận `AMOUNT_MISMATCH` và phiên vẫn mở.
- **AC5-7** (BR5-11): **Given** webhook Casso, **When** chữ ký bị sửa hoặc quá 10 phút, **Then** bị từ chối.

## 3. Truy vết (yêu cầu → test)

Đường dẫn test tính từ `src/test/java/com/dineaura/`. **CHƯA CÓ TEST** là khoảng trống: việc bổ sung nằm trong [`TASKS.md`](TASKS.md).

| Yêu cầu | Test tự động |
|---|---|
| BR5-1 | `payment/PaymentLifecycleServiceTest#rejectsCheckoutWhileFoodIsCooking` |
| BR5-2, BR5-4 | `payment/PaymentLifecycleServiceTest#rejectsInsufficientCashAndStaleTotals` |
| BR5-3, BR5-12 | `payment/PaymentLifecycleServiceTest#calculatesChangeAndPublishesThePaidOrderHandoff`, `table/TableStatusServiceTest#releasesTableAndPublishesAvailableEventOnValidPaymentSucceededContract` |
| BR5-5 | `payment/PaymentLifecycleServiceTest#keepsAnExistingSettlementOnRetry` |
| BR5-6 | `payment/PaymentBankServiceTest#usesEffectiveAccountAndBuildsVietQrWithTheInvoiceAmount`, `branch/BranchBankAccountServiceTest#resolvesCustomInheritedAndNoneWithoutDecryptingCassoToken` |
| BR5-7 | `payment/PaymentBankServiceTest#failsWhenBranchHasNoReceivingAccount`, `branch/BranchBankAccountIntegrationTest#returnsNoneWhenNeitherBranchNorRestaurantHasBankAccount` |
| BR5-8 | `payment/PaymentLifecycleServiceTest#generatesTransferCodeWithTheExpectedFormat` |
| BR5-9 | `payment/PaymentLifecycleServiceTest#rejectsDifferentTransferAmountAndStoresFailure`, `#staffConfirmsTransferWithoutCassoAndStoresTheBankReference` |
| BR5-10, BR5-11 | `payment/CassoWebhookTest` (2 test) |
| BR5-13 | `payment/GuestPaymentStatusTest#guestSeesSettledStatusAndCannotReadAnotherSessionsPayment` |
| BR5-14 | `payment/PaymentRevenueServiceTest#scopesManagerToBranchAndTotalsPaidCashOnlineAndProducts` |
| BR5-15 | ✋ in thử |
| BR5-16 | `security/CassoTokenEncryptionServiceTest` (4 test), `customer/GuestTokenServiceTest#publicBankAccountKeepsAccountNumberButNotCassoToken` |
| BR5-17 | `payment/PaymentAnalyticsServiceTest` (3 test), `payment/BranchAnalyticsServiceTest` (2 test) |

## 4. Lịch sử

Xem [`CHANGELOG.md`](CHANGELOG.md).

## 5. Xác nhận

| Vai trò | Người | Đồng ý (ký / ngày) |
|---|---|---|
| Phụ trách WF5 | Linh | |
| Trưởng nhóm | Trường Anh | |
