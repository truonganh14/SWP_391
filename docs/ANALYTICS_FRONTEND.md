# Analytics & Reporting Frontend (WF2 + WF4/WF5 Integration Ready)

Tài liệu bàn giao cho tính năng **Báo cáo & Thống kê (Analytics & Reporting)** trong `admin-fe/`, nhánh `feature/wf2-restaurant-table`.

---

## 1. Các trang & Component đã hoàn thành

### Routing & Phạm vi truy cập

| Phạm vi | Đường dẫn | Quyền truy cập | Bố cục |
| --- | --- | --- | --- |
| **Báo cáo toàn chuỗi** | `/{slug}/dashboard/analytics` (và alias `/analytics`, `/reports` tự chuẩn hóa cho Owner) | Chỉ `OWNER` (kiểm tra `slug === restaurant.slug` và quyền `manage_report` khi Backend cung cấp) | `AdminLayout` |
| **Báo cáo chi nhánh** | `/{slug}/dashboard/branches/{branchId}/analytics` (Owner) và `/branches/{branchId}/analytics` (Manager)<br>Giữ tương thích ngược với `.../reports` | `OWNER` và `MANAGER` được phân công chi nhánh | `AdminLayout` → `BranchDetailLayout` |

### Danh sách file mới & cập nhật (`admin-fe/`)

- Domain & API aggregation: [analytics.ts](file:///c:/Users/admin/OneDrive/Ta%CC%80i%20li%C3%AA%CC%A3u/GitHub/SWP_391/admin-fe/src/features/analytics/analytics.ts)
- Styling (DineAura palette `#FAF7F2`, `#C14618`, `#1A1410`, responsive 1440/1280/1024/768/390px): [analytics.css](file:///c:/Users/admin/OneDrive/Ta%CC%80i%20li%C3%AA%CC%A3u/GitHub/SWP_391/admin-fe/src/features/analytics/analytics.css)
- Pages:
  - [AnalyticsPage.tsx](file:///c:/Users/admin/OneDrive/Ta%CC%80i%20li%C3%AA%CC%A3u/GitHub/SWP_391/admin-fe/src/features/analytics/AnalyticsPage.tsx)
  - [BranchAnalyticsPage.tsx](file:///c:/Users/admin/OneDrive/Ta%CC%80i%20li%C3%AA%CC%A3u/GitHub/SWP_391/admin-fe/src/features/analytics/BranchAnalyticsPage.tsx)
  - [BranchReportsPage.tsx](file:///c:/Users/admin/OneDrive/Ta%CC%80i%20li%C3%AA%CC%A3u/GitHub/SWP_391/admin-fe/src/features/analytics/BranchReportsPage.tsx) (tái sử dụng `BranchAnalyticsPage`, không trùng chức năng)
- Components (`admin-fe/src/features/analytics/components/`):
  - `AnalyticsWorkspace.tsx` (Khu vực A: Header & Bộ lọc + điều phối 7 khu vực)
  - `AnalyticsSectionShell.tsx` (Trạng thái Loading Skeleton, Empty, Pending Backend, Error & Retry độc lập cho từng khu vực)
  - `ReportSummaryCards.tsx` (Khu vực B: 4 thẻ tổng quan)
  - `RevenueChart.tsx` (Khu vực C1: Xu hướng doanh thu — LineChart theo ngày / BarChart theo tuần-tháng + tooltip)
  - `TopItemsList.tsx` (Khu vực C2: Top 10 món bán chạy + thanh tiến độ)
  - `HourHeatmap.tsx` (Khu vực D: Bản đồ nhiệt 7 ngày × khung giờ, chú thích Thấp → Cao, múi giờ nhà hàng)
  - `ReportCellPaymentsDialog.tsx` (Khu vực D: Dialog chi tiết hóa đơn theo ô doanh thu)
  - `ReportOperationsCard.tsx` (Khu vực E1: Vận hành bàn realtime WF2 + cấu trúc lịch sử phiên bàn WF4)
  - `PaymentMixCard.tsx` (Khu vực E2: Cơ cấu thanh toán tiền mặt / chuyển khoản + Donut chart)
  - `BranchComparison.tsx` (Khu vực F: So sánh chi nhánh — chỉ hiển thị ở trang toàn chuỗi khi chọn Toàn chuỗi)
  - `ReportExportDialog.tsx` (Khu vực G: Dialog xuất CSV dữ liệu vận hành WF2 đã xác minh & trạng thái chờ PDF WF5)
- Routing & Navigation cập nhật:
  - [App.tsx](file:///c:/Users/admin/OneDrive/Ta%CC%80i%20li%C3%AA%CC%A3u/GitHub/SWP_391/admin-fe/src/app/App.tsx)
  - [branchDetail.ts](file:///c:/Users/admin/OneDrive/Ta%CC%80i%20li%C3%AA%CC%A3u/GitHub/SWP_391/admin-fe/src/features/branches/branchDetail.ts)
  - [BranchDetailLayout.tsx](file:///c:/Users/admin/OneDrive/Ta%CC%80i%20li%C3%AA%CC%A3u/GitHub/SWP_391/admin-fe/src/features/branches/components/BranchDetailLayout.tsx)
  - [Sidebar.tsx](file:///c:/Users/admin/OneDrive/Ta%CC%80i%20li%C3%AA%CC%A3u/GitHub/SWP_391/admin-fe/src/app/Sidebar.tsx)

---

## 2. Mapping 7 khu vực giao diện ↔ API Backend

### API Backend hiện có đã tích hợp (WF2)

| API Endpoint | Mục đích sử dụng |
| --- | --- |
| `GET /api/restaurants/owned` | Xác minh `slug`, `restaurantId` (Tenant Isolation), lấy `settings.timezone` và `settings.currency` |
| `GET /api/branches/` | Danh sách chi nhánh thuộc quyền Owner, bộ lọc dropdown chi nhánh, đếm chi nhánh hoạt động / vô hiệu hóa (loại trừ `isDeleted === true`), bảng so sánh chi nhánh |
| `GET /api/branches/{id}` | Xác minh Branch Context qua `BranchDetailLayout` (tái sử dụng, không gọi thừa) |
| `GET /api/branches/{branchId}/table-status` | Snapshot trạng thái bàn realtime: `totalTables`, `occupied`, `available`, `unavailable`, `disabled`, `tables[].capacity` (tính tổng chỗ ngồi chỉ khi đủ dữ liệu sức chứa 100% bàn) |

### Các chỉ số đã xác minh từ dữ liệu thật

- **Chi nhánh hoạt động / Tổng chi nhánh** (Toàn chuỗi, loại trừ chi nhánh soft-deleted, khớp `restaurantId`).
- **Bàn đang phục vụ / Tổng số bàn** (Chi nhánh & tổng hợp toàn chuỗi, chịu lỗi từng phần nếu một chi nhánh lỗi snapshot).
- **Tổng chỗ ngồi**: Chỉ hiển thị khi toàn bộ bàn trong phạm vi có `capacity > 0` hợp lệ; nếu thiếu dữ liệu hiển thị `—` kèm ghi chú rõ ràng.
- **Khoảng ngày báo cáo & kỳ so sánh cùng độ dài**: Tính theo múi giờ nhà hàng (`restaurant.settings.timezone`, mặc định `Asia/Ho_Chi_Minh`), hỗ trợ 7 ngày / 30 ngày / Tháng này / Tùy chỉnh (tối đa 366 ngày).
- **Xuất CSV dữ liệu vận hành WF2**: Tôn trọng phạm vi chi nhánh, khoảng ngày, nhóm dữ liệu và quyền truy cập; không xuất bất kỳ số liệu doanh thu giả nào.

---

## 3. Chức năng còn thiếu do Backend chưa hỗ trợ

Kiểm tra toàn bộ Controller trong `src/main/java/com/dineaura/` trên nhánh `feature/wf2-restaurant-table` cho thấy **Backend chưa triển khai các module WF4 (Order) và WF5 (Payment / Reporting)**. Không tạo Backend API mới hay dữ liệu mẫu theo đúng quy tắc an toàn. Các phần sau đang hiển thị trạng thái minh bạch **Chờ API Backend (WF4/WF5)**:

1. **Quyền `manage_report` ở tầng Subscription**: `StarterSubscription` hiện chỉ cấp `["manage_branch", "manage_room", "manage_table"]` và chưa có API trả danh sách `allowedRightKeys` về Frontend (Frontend đã sẵn sàng helper `canAccessAnalytics(role, scope, allowedRights)`).
2. **Thẻ tổng quan tài chính (Khu vực B — thẻ 1, 2, 3)**: Doanh thu hôm nay & % thay đổi, Đơn hàng hôm nay & % thay đổi, Giá trị đơn trung bình.
3. **Xu hướng doanh thu & So sánh kỳ trước (Khu vực C1)**: Chuỗi doanh thu và số hóa đơn đã thanh toán theo ngày/tuần/tháng (phân biệt đơn đã thanh toán / chưa thanh toán / đã hủy, không tính trùng hóa đơn).
4. **Top 10 món bán chạy (Khu vực C2)**: Sản lượng và doanh thu theo từng món từ đơn hàng WF4.
5. **Bản đồ nhiệt doanh thu & Dialog chi tiết hóa đơn (Khu vực D)**: Ma trận 7 ngày × khung giờ theo múi giờ nhà hàng và danh sách hóa đơn chi tiết (thời gian thanh toán, bàn, chi nhánh, phương thức, số tiền, thu ngân, mã chuyển khoản).
6. **Lịch sử vận hành bàn (Khu vực E1)**: Lượt phục vụ trong kỳ, vòng quay bàn, thời lượng trung bình, biểu đồ phân bố thời gian sử dụng bàn.
7. **Cơ cấu thanh toán (Khu vực E2)**: Tổng tiền đã thu, tiền mặt, chuyển khoản và tỷ trọng phần trăm.
8. **Doanh thu & Donut tỷ trọng theo chi nhánh (Khu vực F)**: Doanh thu theo từng chi nhánh để vẽ biểu đồ cột & Donut (hiện đang hiển thị danh sách chi nhánh và số bàn realtime WF2).
9. **Xuất báo cáo PDF / Excel doanh thu (Khu vực G)**: Endpoint xuất file tài chính từ Backend WF5.

---

## 4. Kết quả kiểm thử & Build

- **Unit Tests (`cd admin-fe; npm test`)**: **57 / 57 PASSED** (`0 failed`), bao gồm 5 test mới trong [analytics.test.mjs](file:///c:/Users/admin/OneDrive/Ta%CC%80i%20li%C3%AA%CC%A3u/GitHub/SWP_391/admin-fe/tests/analytics.test.mjs) và toàn bộ 52 test hiện có của WF2 (`branchDetail`, `branch`, `branchStaff`, `tableStatus`, `roomTable`, `tableQr`, `auth`, `restaurantForm`).
- **TypeScript Check & Production Build (`cd admin-fe; npm run build`)**: **PASSED** (`tsc --noEmit` không lỗi, Vite build thành công `1855 modules transformed`, `dist/assets/index-0CUrU_bi.js` 627.37 kB, `dist/assets/index-xQogcPW5.css` 82.37 kB).
- **Browser Tests & Backend Integration Tests**: Chưa chạy kiểm thử trình duyệt live hoặc Backend Reporting Integration Test do Backend chưa có Reporting APIs và không chạy dev server trong phiên kiểm thử này.
