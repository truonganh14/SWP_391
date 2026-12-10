# Activity History – Audit Trail Frontend

Tài liệu bàn giao cho tính năng **Lịch sử hoạt động (Audit Trail)** trong `admin-fe/`, nhánh `feature/wf2-restaurant-table`.

---

## 1. Các chức năng & thành phần đã hoàn thành

### Routing & Layout
- **Route chi nhánh (Owner):** `/{slug}/dashboard/branches/{branchId}/activity`
- **Route chi nhánh (Manager):** `/branches/{branchId}/activity`
- **Audit Trail toàn chuỗi:** Hệ thống hiện chưa có route Audit Trail toàn chuỗi trong `App.tsx`; không tạo route trùng hay triển khai lại `AdminLayout`.
- Tái sử dụng hoàn toàn `AdminLayout` và `BranchDetailLayout` (Branch Sub Navigation + `useBranchDetail()` context).

### Danh sách file mới & cập nhật (`admin-fe/`)
- Types: [activity.ts](file:///c:/Users/admin/OneDrive/Ta%CC%80i%20li%C3%AA%CC%A3u/GitHub/SWP_391/admin-fe/src/features/activity/types.ts)
- Service & Domain Helpers (chỉ đọc): [activityService.ts](file:///c:/Users/admin/OneDrive/Ta%CC%80i%20li%C3%AA%CC%A3u/GitHub/SWP_391/admin-fe/src/features/activity/activityService.ts)
- Styles (DineAura `#FAF7F2`, `#C14618`, card trắng, responsive 1440 / 1280 / 1024 / 768 / 390px): [activity.css](file:///c:/Users/admin/OneDrive/Ta%CC%80i%20li%C3%AA%CC%A3u/GitHub/SWP_391/admin-fe/src/features/activity/activity.css)
- Components (`admin-fe/src/features/activity/components/`):
  - [AuditTrailFilters.tsx](file:///c:/Users/admin/OneDrive/Ta%CC%80i%20li%C3%AA%CC%A3u/GitHub/SWP_391/admin-fe/src/features/activity/components/AuditTrailFilters.tsx) — Ô tìm kiếm debounce 350ms (`"Tìm theo hành động, tài khoản..."`), lọc danh mục (chỉ hiển thị danh mục Backend hỗ trợ), lọc vai trò (`Tất cả vai trò`, `Owner`, `Manager`, `Staff`, `Admin` nếu Backend hỗ trợ), lọc thời gian (`Tất cả`, `Hôm nay`, `7 ngày`, `30 ngày`, `Tùy chỉnh` với kiểm tra `from <= to`, tối đa 366 ngày), phân biệt **Tổng bản ghi** và **Sau bộ lọc**, nút xóa bộ lọc.
  - [AuditTrailTable.tsx](file:///c:/Users/admin/OneDrive/Ta%CC%80i%20li%C3%AA%CC%A3u/GitHub/SWP_391/admin-fe/src/features/activity/components/AuditTrailTable.tsx) — Bảng 5 cột (`Thời gian` monospace `vi-VN`, `Tài khoản` + badge vai trò, `Danh mục` badge màu phân biệt, `Mô tả hành động`, `Địa chỉ IP` monospace), Skeleton khi tải, Empty state `"Chưa có bản ghi hoạt động từ backend."`, Filter empty `"Không có bản ghi phù hợp bộ lọc."`, Error state `"Không thể tải lịch sử hoạt động."` kèm nút **Thử lại**, và giao diện thẻ mobile cho `<= 768px` / `390px`.
  - [AuditLogDetailSheet.tsx](file:///c:/Users/admin/OneDrive/Ta%CC%80i%20li%C3%AA%CC%A3u/GitHub/SWP_391/admin-fe/src/features/activity/components/AuditLogDetailSheet.tsx) — Sheet xem chi tiết chỉ đọc (Người thực hiện, Vai trò, Hành động, Danh mục, Thời gian, IP, Đối tượng bị tác động, và bảng thay đổi Trước/Sau **chỉ hiển thị khi Backend trả dữ liệu thật**).
- Page: [BranchActivityPage.tsx](file:///c:/Users/admin/OneDrive/Ta%CC%80i%20li%C3%AA%CC%A3u/GitHub/SWP_391/admin-fe/src/features/activity/BranchActivityPage.tsx) — Header kèm badge xanh lá có icon `Shield` (`Audit Trail`) + nhãn `Chỉ đọc`, tái sử dụng [TablePagination.tsx](file:///c:/Users/admin/OneDrive/Ta%CC%80i%20li%C3%AA%CC%A3u/GitHub/SWP_391/admin-fe/src/features/branch-staff/components/TablePagination.tsx) (`10 / 20 / 50` bản ghi/trang, Trước/Sau, Trang hiện tại/tổng trang, tổng số bản ghi), reset trang về `1` khi thay đổi bất kỳ bộ lọc nào.
- Unit Tests: [activity.test.mjs](file:///c:/Users/admin/OneDrive/Ta%CC%80i%20li%C3%AA%CC%A3u/GitHub/SWP_391/admin-fe/tests/activity.test.mjs)

---

## 2. Mapping Giao diện ↔ API Backend

| Khu vực / Chức năng | API Backend hiện có | Trạng thái tích hợp |
| --- | --- | --- |
| Xác minh Tenant & Owner (`slug`, `restaurantId`, `settings.timezone`) | `GET /api/restaurants/owned` | Đã tích hợp qua `App.tsx` |
| Xác minh Branch Context (`branchId`, `branch.name`, quyền Owner/Manager) | `GET /api/branches/{id}` | Đã tích hợp qua `BranchDetailLayout` |
| Danh sách Audit Log theo chi nhánh (tìm kiếm, lọc danh mục, vai trò, thời gian, phân trang server-side) | **Chưa có trên Backend** (`GET /api/branches/{branchId}/audit-logs`) | Đã sẵn sàng client `activityService.listBranchActivity` (bật qua `VITE_AUDIT_LOG_API_ENABLED=true` khi Backend triển khai). Hiện giữ trạng thái rỗng minh bạch, không tạo dữ liệu giả. |
| Chi tiết bản ghi Audit Log (Trước / Sau) | **Chưa có trên Backend** (`GET /api/branches/{branchId}/audit-logs/{logId}`) | Đã sẵn sàng client `activityService.getBranchActivityDetail` và `AuditLogDetailSheet`. Không tự tạo dữ liệu trước/sau. |

---

## 3. Quyền truy cập & Bảo mật

| Vai trò | Quyền truy cập |
| --- | --- |
| `OWNER` | Xem lịch sử hoạt động của mọi chi nhánh thuộc nhà hàng sở hữu tại `/{slug}/dashboard/branches/{branchId}/activity`. |
| `MANAGER` | Chỉ xem lịch sử hoạt động của chi nhánh được phân công tại `/branches/{branchId}/activity`. |
| `STAFF` / `KDS` / `ADMIN` | Không được truy cập trang quản lý chi nhánh (`App.tsx` chặn route và `canAccessBranchActivity(role)` chặn tầng component). |

Các biện pháp bảo mật đã áp dụng:
- **Chỉ đọc tuyệt đối (Read-only):** `activityService` bị đóng băng (`Object.freeze`) và chỉ cung cấp 2 phương thức `GET`; không có bất kỳ nút/hành động chỉnh sửa hay xóa nhật ký nào.
- **Tenant & Branch Isolation:** `BranchDetailLayout` xác minh `branch.restaurantId === restaurant.id` (Owner) và `branch.id === branchId`; `normalizeAuditLogItem` lọc phòng vệ chéo nếu bản ghi trả về không khớp `branchId` hoặc `restaurantId`.
- **Che dữ liệu nhạy cảm:** `sanitizeAuditSnapshot` và `sanitizeAuditChanges` tự động ẩn mọi trường khớp `password`, `token`, `secret`, `cassoSecretToken`, `bankPin`, `authorization`, `cookie`, `apiKey`, `privateKey`, `hash` thành `"[Đã ẩn vì bảo mật]"`.
- **Phiên hết hạn (401):** Tự động chuyển hướng đăng nhập lại thông qua `onExpired()`.

---

## 4. Phần Backend còn thiếu (Cần triển khai ở Backend / WF1)

Qua kiểm tra toàn bộ 9 Controller trong `src/main/java/com/dineaura/` (`AuthController`, `UserController`, `RestaurantController`, `BranchController`, `BranchStaffController`, `RoomController`, `TableController`, `TableStatusController`, `RootController`) và `SecurityConfig.java`, **Backend chưa triển khai module Audit Log / Activity Trail**.

Các endpoint & nghiệp vụ Backend cần bổ sung:

1. **Entity & Collection `audit_logs`** (chỉ ghi append-only từ Backend, không cung cấp API sửa/xóa):
   - Trường đề xuất: `id`, `restaurantId`, `branchId`, `timestamp` (ISO-8601 UTC), `actorId`, `actorName`, `actorEmail`, `actorRole`, `category`, `action`, `description`, `ipAddress`, `targetType`, `targetId`, `targetLabel`, `changes` / `before` / `after` (đã loại bỏ hoàn toàn mật khẩu, token, secret, `cassoSecretToken`, `bankPin`).
2. **Endpoint danh sách phân trang Server-side:**
   - `GET /api/branches/{branchId}/audit-logs`
   - Query params: `page` (mặc định `1`), `limit` (`10 | 20 | 50`), `search`, `category`, `role`, `from` (`YYYY-MM-DD`), `to` (`YYYY-MM-DD`).
   - Response chuẩn `ApiResponse<AuditLogPageResponse>` gồm: `items`, `pagination` (`page`, `limit`, `total`, `totalPages`), `totalUnfiltered`, `supportedCategories`, `supportedRoles`, `detailSupported`.
3. **Endpoint chi tiết bản ghi (tùy chọn khi có diff trước/sau):**
   - `GET /api/branches/{branchId}/audit-logs/{logId}`
4. **Phân quyền & Tenant Isolation tại Backend:**
   - Xác minh `TenantService` cho `OWNER` (thuộc `restaurantId`) và `MANAGER` (có trong `Branch.managerIds`). Chặn `STAFF` / `KDS` bằng `403 FORBIDDEN`.
   - Trả `404 BRANCH_NOT_FOUND` nếu `branchId` thuộc Tenant khác hoặc đã xóa mềm.
5. **Ghi nhận sự kiện nghiệp vụ:**
   - Chi nhánh (`branch`), Khu vực (`room`), Bàn (`table`), Nhân sự/Tài khoản (`account`), Cấu hình (`settings`), Thanh toán (`payment`), Đăng nhập (`auth`), Thực đơn (`menu`, `branch_menu`), Đơn hàng (`order`), Gói dịch vụ (`subscription`).

---

## 5. Kết quả Kiểm thử & Build

- **TypeScript Check (`tsc --noEmit`):** PASSED (0 lỗi).
- **Unit Tests (`cd admin-fe; npm test`):** **62 / 62 PASSED** (`0 failed`), gồm 5 test mới trong [activity.test.mjs](file:///c:/Users/admin/OneDrive/Ta%CC%80i%20li%C3%AA%CC%A3u/GitHub/SWP_391/admin-fe/tests/activity.test.mjs) và toàn bộ 57 test hiện có của WF2.
- **Production Build (`cd admin-fe; npm run build`):** **PASSED** (`1860 modules transformed`, `dist/assets/index-D5Zrr8Cw.js` 649.82 kB, `dist/assets/index-BcUHPxPr.css` 92.62 kB, built in 6.50s).
- **Browser Tests:** Chưa chạy kiểm thử trình duyệt live đối với dữ liệu Audit Log do Backend chưa có Audit Log API và không khởi chạy backend/dev server trong phiên này.
