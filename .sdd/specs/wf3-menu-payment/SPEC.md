# SPEC WF3: Thực đơn, thanh toán và doanh thu

| Mục | Nội dung |
|---|---|
| Phiên bản | **2.4.0** |
| Trạng thái | **DRAFT**: chờ người phụ trách ký mục 6. Đủ chữ ký thì đổi thành **APPROVED**, gắn tag git `spec/wf3-menu-payment/v2.3.0` |
| Phụ trách | Tùng |
| Căn cứ | Đối chiếu API, mã yêu cầu và test với code `main` `8ecd22e` (2026-12-18), cộng các thay đổi ghi ở CHANGELOG cùng ngày |
| Phần chung | [`system-arch.md`](../../global/system-arch.md): vai trò, quy ước API, phân quyền, dữ liệu, realtime, máy trạng thái, mã lỗi. [`constitution.md`](../../global/constitution.md): luật bất biến |

> Spec đã APPROVED thì **không sửa trong sprint**. Phát sinh thì ghi `SPEC_addendum.md` trong thư mục này, gộp vào bản sau. Đổi hợp đồng theo [system-arch mục 15](../../global/system-arch.md).

> **Bản 2.0.0 gộp hai spec cũ:** WF3 thực đơn (`wf3-menu`) và WF5 thanh toán (`wf5-payment`). Từ bản này, **WF5 là Quản lý kho** ([`wf5-inventory`](../wf5-inventory/SPEC.md)). Luật thanh toán đổi số theo bảng ở mục 5. Code cũ ghi chữ "WF5" trong comment, tên class CSS (`wf5-…`) và biến môi trường `WF5_CASSO_ENABLED` vẫn là phần **thanh toán**; các tên đó giữ nguyên, không đổi.

Ký hiệu loại yêu cầu (EARS) `[U] [E] [S] [O] [X]` và cột Quyền (O, M, S, K, A, G): xem đầu [`system-arch.md`](../../global/system-arch.md).

## Clarifications

Ghi theo bước `/speckit-clarify`. Câu đã trả lời lấy từ spec và code hiện có, người phụ trách WF xác nhận lại khi ký. Câu còn mở chưa được tự quyết.

### Session 2026-12-18

- Q: Món hết và món hết suất khác nhau thế nào với khách? → A: Món báo hết vẫn hiện nhưng không đặt được (BR3-7). Món hết suất theo định mức thì ẩn khỏi menu (BR3-16).
- Q: Kho tự báo hết món có ghi nhật ký không? → A: Có, dùng chung hành động `MENU_ITEM_SOLD_OUT_UPDATED`. Người thực hiện là người bấm thao tác làm tồn kho đổi.

**Còn mở, chờ người quyết:**

- Đổi định mức suất bán có cần ghi nhật ký không? BR3-14 không liệt kê, code không ghi. (Người quyết: Tùng)
- Giá món có bắt buộc là số nguyên VND không? (Người quyết: Tùng)

## 1. Yêu cầu

### 1.1 Thực đơn và báo cáo món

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

### 1.2 Thanh toán và doanh thu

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

## 2. Tiêu chí nghiệm thu (Given–When–Then)

Tiêu chí có dấu ✋ kiểm bằng tay; còn lại có test tự động (mục 3).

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

## 3. Truy vết (yêu cầu → test)

Đường dẫn test tính từ `src/test/java/com/dineaura/`. **CHƯA CÓ TEST** là khoảng trống: việc bổ sung nằm trong [`TASKS.md`](TASKS.md).

| Yêu cầu | Test tự động |
|---|---|
| BR3-1, BR3-2 | `menu/MenuAvailabilityServiceTest#customerViewHidesHiddenItemsAndInactiveCategoriesAndAppliesCustomPrice_BR15_BR16`, `menu/BranchMenuItemServiceTest#updateCustomPriceAndResetToDefaultPrice_BM02` |
| BR3-3 | `menu/DefaultMenuItemServiceTest#createRejectsZeroOrNegativePrice_BR17`, `menu/Wf3MenuApiIntegrationTest#branchMenuRejectsInvalidPriceAndSoldOutReturns200` |
| BR3-4 | `menu/DefaultMenuItemServiceTest#createRejectsDuplicateDishName_R002a` |
| BR3-5 | `menu/CategoryServiceTest#deleteBlockedWhenCategoryHasItems` |
| BR3-6 | `menu/BranchMenuItemServiceTest#soldOutAllowsKdsUserAndEmitsRealtimeToKdsStaffManagerOwnerAndOpenSessions_KDS03` |
| BR3-7, BR3-8 | `menu/SoldOutOrderBlockingTest` (5 test: giữ món hết trên menu khách, chặn thêm giỏ hàng, chặn đặt đơn và kiểm `checkOrderableItem` trả `MENU_ITEM_SOLD_OUT`) |
| BR3-9 | `order/OrderRulesTest#orderTotalSkipsCancelledItemsAndAddsTax` (tính từ ảnh chụp giá) |
| BR3-10, BR3-11 | `menu/MenuAnalyticsServiceTest` (3 test) |
| BR3-12, BR3-13 | `menu/Wf3MenuApiIntegrationTest#branchMenuListsUnassignedItemsAndAssignsWithAValidPrice`, kiểm tra tay AC3-4 trên admin-fe và customer-fe |
| BR3-36 | `payment/PaymentLifecycleServiceTest#transferRequestedBeforeMovingTableIsStillAccepted`, `customer/GuestFlowIntegrationTest#paymentAfterATransferFreesTheNewTable` (AC3-14) |
| BR3-14 | `menu/BranchMenuAuditLogTest` (4 test) |
| BR3-15, BR3-16 | `menu/MenuQuotaServiceTest` (4 test) |
| BR3-17 | `payment/PaymentLifecycleServiceTest#rejectsCheckoutWhileFoodIsCooking` |
| BR3-18, BR3-20 | `payment/PaymentLifecycleServiceTest#rejectsInsufficientCashAndStaleTotals` |
| BR3-19, BR3-28 | `payment/PaymentLifecycleServiceTest#calculatesChangeAndPublishesThePaidOrderHandoff`, `table/TableStatusServiceTest#releasesTableAndPublishesAvailableEventOnValidPaymentSucceededContract` |
| BR3-21 | `payment/PaymentLifecycleServiceTest#keepsAnExistingSettlementOnRetry` |
| BR3-22 | `payment/PaymentBankServiceTest#usesEffectiveAccountAndBuildsVietQrWithTheInvoiceAmount`, `branch/BranchBankAccountServiceTest#resolvesCustomInheritedAndNoneWithoutDecryptingCassoToken` |
| BR3-23 | `payment/PaymentBankServiceTest#failsWhenBranchHasNoReceivingAccount`, `branch/BranchBankAccountIntegrationTest#returnsNoneWhenNeitherBranchNorRestaurantHasBankAccount` |
| BR3-24 | `payment/PaymentLifecycleServiceTest#generatesTransferCodeWithTheExpectedFormat` |
| BR3-25 | `payment/PaymentLifecycleServiceTest#rejectsDifferentTransferAmountAndStoresFailure`, `#staffConfirmsTransferWithoutCassoAndStoresTheBankReference` |
| BR3-26, BR3-27 | `payment/CassoWebhookTest` (2 test) |
| BR3-29 | `payment/GuestPaymentStatusTest#guestSeesSettledStatusAndCannotReadAnotherSessionsPayment` |
| BR3-30 | `payment/PaymentRevenueServiceTest#scopesManagerToBranchAndTotalsPaidCashOnlineAndProducts` |
| BR3-31 | ✋ in thử |
| BR3-32 | `security/CassoTokenEncryptionServiceTest` (4 test), `customer/GuestTokenServiceTest#publicBankAccountKeepsAccountNumberButNotCassoToken` |
| BR3-33 | `payment/PaymentAnalyticsServiceTest` (3 test), `payment/BranchAnalyticsServiceTest` (2 test) |
| BR3-35 | `inventory/InventoryIntegrationTest#openingImportAndCookingReconcile`, `#ownerCanRecordOpeningAndReadStockThroughHttp` (qua WF5; chưa có test riêng ở WF3) |
| BR3-34 | `menu/DefaultMenuItemServiceTest#createAutoAssignsToEnabledBranchesAtBasePrice_BR3_15` |

## 4. Lịch sử

Xem [`CHANGELOG.md`](CHANGELOG.md).

## 5. Bảng đổi số (spec WF5 thanh toán cũ → WF3)

Dùng khi gặp mã cũ trong PR, review hoặc báo cáo trước ngày 2026-12-16.

| Mã cũ | Mã mới |
|---|---|
| BR5-1 | BR3-17 |
| BR5-2 | BR3-18 |
| BR5-3 | BR3-19 |
| BR5-4 | BR3-20 |
| BR5-5 | BR3-21 |
| BR5-6 | BR3-22 |
| BR5-7 | BR3-23 |
| BR5-8 | BR3-24 |
| BR5-9 | BR3-25 |
| BR5-10 | BR3-26 |
| BR5-11 | BR3-27 |
| BR5-12 | BR3-28 |
| BR5-13 | BR3-29 |
| BR5-14 | BR3-30 |
| BR5-15 | BR3-31 |
| BR5-16 | BR3-32 |
| BR5-17 | BR3-33 |
| AC5-1 | AC3-6 |
| AC5-2 | AC3-7 |
| AC5-3 | AC3-8 |
| AC5-4 | AC3-9 |
| AC5-5 | AC3-10 |
| AC5-6 | AC3-11 |
| AC5-7 | AC3-12 |
| T501 | T302 |

## 6. Xác nhận

| Vai trò | Người | Đồng ý (ký / ngày) |
|---|---|---|
| Phụ trách WF3 | Tùng | |
| Người làm phần thanh toán trước đây | Linh | |
| Trưởng nhóm | Trường Anh | |
