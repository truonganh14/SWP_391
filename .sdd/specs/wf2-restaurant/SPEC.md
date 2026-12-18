# SPEC WF2: Nhà hàng, chi nhánh, nhân sự, bàn

| Mục | Nội dung |
|---|---|
| Phiên bản | **1.12.0** |
| Trạng thái | **DRAFT**: chờ người phụ trách ký mục 5. Đủ chữ ký thì đổi thành **APPROVED**, gắn tag git `spec/wf2-restaurant/v1.11.0` |
| Phụ trách | Đức |
| Căn cứ | Đối chiếu API, mã yêu cầu và test với code `main` `8ecd22e` (2026-12-18), cộng các thay đổi ghi ở CHANGELOG cùng ngày |
| Phần chung | [`system-arch.md`](../../global/system-arch.md): vai trò, quy ước API, phân quyền, dữ liệu, realtime, máy trạng thái, mã lỗi. [`constitution.md`](../../global/constitution.md): luật bất biến |

> Spec đã APPROVED thì **không sửa trong sprint**. Phát sinh thì ghi `SPEC_addendum.md` trong thư mục này, gộp vào bản sau. Đổi hợp đồng theo [system-arch mục 15](../../global/system-arch.md).

Ký hiệu loại yêu cầu (EARS) `[U] [E] [S] [O] [X]` và cột Quyền (O, M, S, K, A, G): xem đầu [`system-arch.md`](../../global/system-arch.md).

## Clarifications

Ghi theo bước `/speckit-clarify`. Câu đã trả lời lấy từ spec và code hiện có, người phụ trách WF xác nhận lại khi ký. Câu còn mở chưa được tự quyết.

### Session 2026-12-18

- Q: "Trùng tên" có bỏ dấu tiếng Việt không? → A: Không. Chỉ bỏ qua hoa/thường và khoảng trắng hai đầu: "Sân" và "Sàn" là hai tên (BR2-17, BR2-19). Bộ nhập file từng bỏ dấu, đã sửa theo spec.
- Q: Khách quét QR rồi bỏ đi thì bàn thế nào? → A: Bàn ở `UNAVAILABLE` tới khi nhân viên nhả bàn (BR2-7). Spec không yêu cầu tự nhả.
- Q: File nhập lớn nhất bao nhiêu? → A: Spec chưa ghi. Code đang chặn ở 5 MB.

**Còn mở, chờ người quyết:**

- Đồng ý quét QR chỉ giữ bàn và phát `TABLE_STATUS_CHANGED` (BR2-10 bản 1.9.0)? Bản 1.8.0 ghi `TABLE_OCCUPIED`. (Người quyết: Đức)
- Có tự nhả bàn khi khách không gọi món sau một thời gian không? (Người quyết: Đức, Trường Anh)
- Chốt giới hạn file 5 MB vào BR2-13? (Người quyết: Đức)

## 1. Yêu cầu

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
| PUT | `/api/tables/transfer-session` | O, M, S | Chuyển khách sang bàn khác: `{ tableId, guestSessionId, targetTableId }` (BR2-23) |
| POST / PUT | `/api/tables/` (tạo), `/{id}` (sửa), `/change-room`, `/bulk-deactive` | O, M | Quản lý bàn |
| GET | `/api/branches/{branchId}/table-status`, `/{tableId}` | O, M, S, K | Ảnh chụp trạng thái bàn |
| GET | `/api/branches/{branchId}/audit-logs?search=&category=&role=&from=&to=&page=&limit=` | O, M | Nhật ký hoạt động theo chi nhánh, có tìm kiếm, lọc và phân trang |
| GET | `/api/branches/{branchId}/audit-logs/{logId}` | O, M | Chi tiết một nhật ký hoạt động trong chi nhánh |

- **BR2-1 [U]:** THE hệ thống SHALL cho mỗi OWNER đúng **một** nhà hàng.
- **BR2-2 [X]:** IF tạo chi nhánh vượt số chi nhánh của gói, hoặc gói đã hết hạn, THEN THE hệ thống SHALL từ chối. Chi nhánh đang tắt hay đã xoá mềm **vẫn tính** vào hạn mức.
- **BR2-3 [X]:** IF tên chi nhánh trùng một chi nhánh khác của cùng nhà hàng (kể cả đã xoá mềm), THEN THE hệ thống SHALL từ chối.
- **BR2-4 [U]:** THE hệ thống SHALL cho một Manager quản lý nhiều chi nhánh; Staff và KDS gán vào chi nhánh cụ thể.
- **BR2-5 [X]:** IF Manager cố tạo Manager khác, nâng quyền một tài khoản, hoặc tự khoá chính mình, THEN THE hệ thống SHALL từ chối.
- **BR2-6 [X]:** IF chuyển bàn sang phòng khác chi nhánh hoặc phòng đang tắt, THEN THE hệ thống SHALL từ chối toàn bộ yêu cầu và không đổi bàn nào.
- **BR2-7 [X]:** IF nhả bàn khi bàn còn món chưa xong, THEN THE hệ thống SHALL từ chối.
- **BR2-8 [U]:** THE QR bàn SHALL chứa link `VITE_CUSTOMER_BASE_URL/?restaurantId=…&branchId=…&roomId=…&tableId=…`.
- **BR2-9 [E]:** WHEN trạng thái bàn đổi, THE hệ thống SHALL phát sự kiện STOMP kèm `version` ([system-arch mục 9.2](../../global/system-arch.md)), chỉ sau khi đã ghi DB thành công.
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

## 2. Tiêu chí nghiệm thu (Given–When–Then)


Tiêu chí có dấu ✋ kiểm bằng tay; còn lại có test tự động (mục 3).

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

## 3. Truy vết (yêu cầu → test)

Đường dẫn test tính từ `src/test/java/com/dineaura/`. **CHƯA CÓ TEST** là khoảng trống: việc bổ sung nằm trong [`TASKS.md`](TASKS.md).

| Yêu cầu | Test tự động |
|---|---|
| BR2-1 | `restaurant/RestaurantIntegrationTest#duplicateSlugAndConcurrentOnboardingKeepOneRestaurantPerOwner` |
| BR2-2 | `branch/BranchIntegrationTest#ownerCreatesInVerifiedTenantAndQuotaUsesRealCount`, `#rejectsMissingExpiredAndUnentitledSubscriptionsAndLockedRestaurants`, `#simultaneousCreatesAcrossInstancesCannotOverrunPlan` |
| BR2-3 | `branch/BranchIntegrationTest#softDeletedBranchStillReservesItsNameForCreateAndRename`, `branch/BranchServiceTest` |
| BR2-4 | `branch/BranchIntegrationTest#assignmentIsAtomicAndOneManagerCanBeAssignedToMultipleBranches` |
| BR2-5 | `branch/BranchStaffServiceTest#managerCannotCreateManagerAndInvalidRolesAreRejected`, `#updateBlocksPrivilegeEscalationAndAllowsStaffToKdsChange`, `#updateStatusBlocksSelfLockAdminBannedAndConflictingPayload` |
| BR2-6 | `table/RoomTableIntegrationTest#movesBulkWithinOneBranchAndLeavesDataIntactAfterInvalidRequests` |
| BR2-7 | `table/RoomTableIntegrationTest#handlesAvailabilitySessionsAndProtectsTablesWithActiveOrderItems`, `table/TableStatusServiceTest#blocksPaymentReleaseWhenActiveOrderItemsRemainWithoutEmittingEvent` |
| BR2-8 | `admin-fe/tests/tableQr.test.mjs` (giải mã QR và so link) |
| BR2-9 | `table/TableStatusServiceTest#opensGuestSessionSynchronizesTableAndPublishesOccupiedEventAfterCommit`, `#doesNotEmitEventWhenDatabaseUpdateFails` |
| BR2-10 | `customer/GuestFlowIntegrationTest#guestsScanningTheSameTableTogetherShareOneSessionAndHoldTheTable` (6 khách quét cùng lúc qua HTTP), `table/TableStatusRealtimeIntegrationTest#concurrentQrScansCreateOneOpenGuestSessionWithoutMarkingTableOccupied`, `table/TableSessionsTest` |
| BR2-11, BR2-12 | `activity/AuditLogServiceTest` |
| BR2-13 | `admin-fe/tests/roomExcelImport.test.mjs`; phần xem trước ✋ |
| BR2-14, BR2-15 | `table/RoomTableIntegrationTest#importsRoomsAndTablesTogetherIntoTheVerifiedBranch`, `#rejectsTheWholeImportBeforeCreatingAnything` |
| BR2-16 | `admin-fe/tests/roomExcelImport.test.mjs`; phần xem trước ✋ |
| BR2-17 | `table/RoomTableIntegrationTest#rejectsDuplicateTableNamesInARoomWhenCreatingRenamingAndMoving`, `admin-fe/tests/roomExcelImport.test.mjs` |
| BR2-18 | `table/RoomTableIntegrationTest#auditsOnlyTheOpeningHoursThatReallyChanged` |
| BR2-19 | `table/RoomTableIntegrationTest#rejectsDuplicateRoomNamesInABranchWhenCreatingAndRenaming` |
| BR2-21 | `table/RoomTableIntegrationTest#auditsRoomTableAndBankChangesWithoutNoOpsOrSecrets`, `branch/BranchStaffIntegrationTest#staffChangesAreAuditedInTheirBranchWithoutPasswords` |
| BR2-22 | `table/RoomTableIntegrationTest#staffReleasesTableWhoseGuestLeftWithoutOrdering`, `admin-fe/tests/tableStatus.test.mjs` |
| BR2-23 | `customer/GuestFlowIntegrationTest#staffMovesAGuestSessionWithItsOrdersToAnotherTable`, `#transferIsRefusedWithoutChangingAnything`, `#onlyOneOfTwoStaffMovesTheSameSession`, `admin-fe/tests/tableStatus.test.mjs` |
| BR2-20 | `branch/BranchServiceTest#updatesAutoAssignNewMenuItemsWithoutRequiringOtherFields` |

## 4. Lịch sử

Xem [`CHANGELOG.md`](CHANGELOG.md).

## 5. Xác nhận

| Vai trò | Người | Đồng ý (ký / ngày) |
|---|---|---|
| Phụ trách WF2 | Đức | |
| Trưởng nhóm | Trường Anh | |
