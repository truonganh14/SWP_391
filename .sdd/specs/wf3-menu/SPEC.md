# SPEC WF3: Thực đơn và báo cáo món

| Mục | Nội dung |
|---|---|
| Phiên bản | **1.2.0** |
| Trạng thái | **DRAFT**: chờ người phụ trách ký mục 5. Đủ chữ ký thì đổi thành **APPROVED**, gắn tag git `spec/wf3-menu/v1.2.0` |
| Phụ trách | Tùng |
| Căn cứ | Code `main` commit `282d662` (sau PR #13) |
| Phần chung | [`system-arch.md`](../../global/system-arch.md): vai trò, quy ước API, phân quyền, dữ liệu, realtime, máy trạng thái, mã lỗi. [`constitution.md`](../../global/constitution.md): luật bất biến |

> Spec đã APPROVED thì **không sửa trong sprint**. Phát sinh thì ghi `SPEC_addendum.md` trong thư mục này, gộp vào bản sau. Đổi hợp đồng theo [system-arch mục 15](../../global/system-arch.md).

Ký hiệu loại yêu cầu (EARS) `[U] [E] [S] [O] [X]` và cột Quyền (O, M, S, K, A, G): xem đầu [`system-arch.md`](../../global/system-arch.md).

## 1. Yêu cầu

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
- **BR3-12 [U]:** THE món gốc SHALL chỉ xuất hiện trong menu của khách tại một chi nhánh khi món đã được gán cho chi nhánh đó; tạo món gốc không tự động áp dụng món cho các chi nhánh.
- **BR3-13 [E]:** WHEN Owner hoặc Manager gán món gốc đang bán cho chi nhánh, THE hệ thống SHALL tạo cấu hình món chi nhánh với giá được xác nhận và món SHALL xuất hiện trong danh sách thực đơn chi nhánh; menu khách SHALL tuân theo BR3-2 và BR3-7.
- **BR3-14 [E]:** WHEN OWNER hoặc MANAGER thay đổi thành công cấu hình menu của chi nhánh (gán món, giá riêng, ẩn/hiện hoặc trạng thái hết món), THE hệ thống SHALL ghi nhật ký hoạt động thuộc chi nhánh đó với dữ liệu trước/sau; thao tác không đổi giá trị SHALL NOT tạo nhật ký.
- **BR3-15 [U]:** THE định mức suất bán (`dailyQuota`, `weeklyQuota`, `monthlyQuota`) nếu khai báo SHALL là số nguyên dương và thoả mãn `ngày ≤ tuần ≤ tháng`; vi phạm trả `400 INVALID_MENU_QUOTA`.
- **BR3-16 [E]:** WHEN tổng số suất đã đặt (không tính món `cancelled`) chạm định mức ngày, tuần hoặc tháng (`remainingServings == 0`), THE hệ thống SHALL tự ẩn món khỏi menu khách và phát `menuItem:soldOut` (`hidden: true`); IF khách thêm giỏ/đặt vượt số suất còn lại, THEN THE hệ thống SHALL trả `400 MENU_ITEM_INSUFFICIENT_STOCK`; WHEN huỷ món làm số suất còn lại > 0, THE hệ thống SHALL tự hiện lại món (nếu không bị ẩn thủ công).

## 2. Tiêu chí nghiệm thu (Given–When–Then)

Tiêu chí có dấu ✋ kiểm bằng tay; còn lại có test tự động (mục 3).

- **AC3-1** (BR3-1): **Given** món gốc 50.000đ và giá riêng chi nhánh 45.000đ, **When** khách xem menu chi nhánh đó, **Then** thấy 45.000đ.
- **AC3-2** (BR3-6, BR3-8): **Given** khách đang mở menu, **When** KDS báo hết món X, **Then** màn khách cập nhật không cần F5, và thêm X vào giỏ nhận `MENU_ITEM_SOLD_OUT`.
- **AC3-3** (BR3-10): **Given** món A bán 5 (huỷ 2), món B bán 4, **When** xem món bán chạy, **Then** B đứng trên A (A tính 3).
- **AC3-4** (BR3-12, BR3-13): **Given** món gốc chưa được áp dụng tại chi nhánh và danh mục đang bật, **When** Owner hoặc Manager mở “Gán món vào chi nhánh”, chọn món và xác nhận giá, **Then** món xuất hiện trong danh sách thực đơn chi nhánh và menu khách của đúng chi nhánh đó nếu món không bị ẩn.
- **AC3-5** (BR3-14): **Given** OWNER/MANAGER cập nhật cấu hình menu chi nhánh, **When** thay đổi được lưu, **Then** lịch sử hoạt động của đúng chi nhánh hiển thị hành động và giá trị trước/sau.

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
| BR3-14 | CHƯA CÓ TEST |
| BR3-15, BR3-16 | `menu/MenuQuotaServiceTest` (4 test) |

## 4. Lịch sử

Xem [`CHANGELOG.md`](CHANGELOG.md).

## 5. Xác nhận

| Vai trò | Người | Đồng ý (ký / ngày) |
|---|---|---|
| Phụ trách WF3 | Tùng | |
| Trưởng nhóm | Trường Anh | |
