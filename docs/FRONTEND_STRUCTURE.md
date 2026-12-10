# Quy ước tổ chức thư mục frontend

Áp dụng cho `admin-fe/` và `customer-fe/`. Mục tiêu: **muốn sửa màn nào thì mở đúng một thư mục**, và người phụ trách WF nào biết ngay phần nào là của mình.

## 1. Nguyên tắc và nguồn tham khảo

| Nguồn | Ý nhóm áp dụng |
|---|---|
| Tài liệu React, mục "File Structure" | Gom theo tính năng hoặc theo loại file, tránh lồng quá 3–4 cấp. Nhóm chọn **gom theo tính năng** |
| Bulletproof React (alan2207, GitHub) | `src/features/<tên>/{components,hooks,services,types,utils}`; phần dùng chung để ngoài `features/`; tính năng không import ruột của nhau |
| Colocation (Kent C. Dodds) | Đặt code càng gần nơi dùng càng tốt: file chỉ một màn dùng thì để trong thư mục của màn đó |
| Feature-Sliced Design | Chỉ mượn ý "lớp trên được import lớp dưới, không ngược lại"; không áp toàn bộ vì quá nặng cho đồ án |

## 2. Quy tắc

1. **Tính năng là đơn vị.** Mỗi màn / nghiệp vụ một thư mục `src/features/<tên>/`, tên theo nghiệp vụ và khớp WF trong `doc/SPEC.md` (ví dụ `orders`, `payments`, `branch-staff`).
2. **Bên trong tính năng** dùng các thư mục con khi cần: `components/`, `hooks/`, `services/` (gọi API), `types/`, `utils/`, `constants/`. Tính năng nhỏ có thể để phẳng vài file.
3. **Dùng chung:** chỉ đưa ra ngoài `features/` khi **hai tính năng trở lên** cùng dùng.
4. **Không import ruột tính năng khác.** Tính năng A cần đồ của B thì B xuất ra qua `features/B/index.ts`, hoặc chuyển thứ đó ra thư mục dùng chung.
5. **CSS nằm cạnh component / trang của nó**, không để ở gốc `src/`. Gốc chỉ có CSS toàn cục (`styles.css`).
6. **Import đi ra khỏi thư mục hiện tại dùng alias `@/`** (cả hai frontend đã có). Import trong cùng thư mục dùng `./`.
7. **Một tên file, một nghĩa.** Không có hai file trùng tên ở hai thư mục khác nhau mà làm việc khác nhau; tên file trùng tên component được export.
8. **Không commit file sao chép, file xung đột** (`*-copy.*`, `*-<tên máy>.*`, `* (1).*`). Gặp thì xoá, giữ bản đang được import.
9. **TypeScript cho code mới.** Không thêm file `.js` vào `src/`.

## 3. customer-fe: đã theo quy ước

Xem [`customer-fe/README.md`](../customer-fe/README.md). Phần lớn code nằm trong `src/features/home/`; `cart`, `orders`, `menu-detail` là các trang mỏng dùng lại component của `home`.

## 4. admin-fe: hiện trạng và bản đồ tìm code

admin-fe đang **chia theo loại file** (`pages/`, `components/`, `services/`, `hooks/`, `types/`) và còn khoảng 30 file `.ts`/`.css` để phẳng ở gốc `src/`. Trong lúc chưa chuyển sang `features/` (mục 5), tra bảng sau:

| Nghiệp vụ (WF) | Trang | Component | Logic / API / CSS |
|---|---|---|---|
| Khung app, menu, quyền (chung) | `App.tsx` (khai báo route) | `components/AdminLayout.tsx`, `Sidebar.tsx`, `Header.tsx` | `navigation.ts`, `roleAccess.ts`, `styles.css` |
| Đăng nhập, đăng ký, OTP, đổi mật khẩu (WF1) | `pages/LoginPage.tsx`, `pages/auth/*`, `pages/ChangePasswordPage.tsx` | | `auth.ts` (gồm `authenticatedRequest`), `pages/auth/authForm.ts`, `wf1.css` |
| Quản trị nền tảng ADMIN (WF1) | `pages/admin/*` | `pages/admin/AdminDialog.tsx` | `pages/admin/adminApi.ts` |
| Nhà hàng (WF2) | `pages/CreateRestaurantPage.tsx`, `pages/RestaurantSettingsPage.tsx` | `components/RestaurantLogoPreview.tsx` | `restaurant.ts`, `restaurantForm.ts`, `restaurant.css` |
| Chi nhánh (WF2) | `pages/BranchManagementPage.tsx`, `pages/BranchSettingsPage.tsx` | `components/BranchDialog.tsx`, `BranchForm.tsx`, `BranchDetailLayout.tsx` | `branch.ts`, `branchForm.ts`, `branchDetail.ts`, `branch.css`, `branchDetail.css` |
| Nhân sự chi nhánh (WF2) | `pages/BranchStaffPage.tsx` | `components/branch-staff/*` | `services/branchStaffService.ts`, `types/branchStaff.ts`, `branchStaff.css` |
| Phòng, bàn (WF2) | `pages/BranchRoomTablePage.tsx` | `components/RoomTableDialog.tsx` | `roomTable.ts`, `roomTable.css` |
| Sơ đồ, trạng thái bàn realtime (WF2) | `pages/TableStatusDiagramPage.tsx` | `components/TableStatusDetailPanel.tsx` | `tableStatus.ts`, `tableStatusRealtime.ts`, `tableStatus.css` |
| QR bàn (WF2) | (mở từ hai trang trên) | `components/qr/TableQrDialog.tsx` (chọn kiểu in), `qr/SingleTableQrDialog.tsx`, `qr/RoomQrPrintDialog.tsx`, `qr/BranchQrPrintDialog.tsx` | `tableQr.ts`, `services/tableQrService.ts`, `types/tableQr.ts` |
| Thực đơn (WF3) | `pages/MenuManagementPage.tsx`, `pages/BranchMenuPage.tsx` | `components/menu/*` | `hooks/useMenuManagement.ts`, `hooks/useBranchMenu.ts`, `services/menuService.ts`, `menu.css` |
| Đơn theo bàn, màn bếp, lịch sử đơn (WF4) | `pages/StaffOrdersPage.tsx`, `pages/KitchenPage.tsx`, `pages/OrderHistoryPage.tsx` | `components/orders/BranchPicker.tsx` | `services/orderService.ts` (API, socket, chuông), `orders.css` |
| Thanh toán, doanh thu (WF5) | `pages/payments/PaymentsPage.js` | `pages/payments/*.js` | `pages/payments/payment.css` |
| Báo cáo, phân tích | `pages/AnalyticsPage.tsx`, `pages/BranchAnalyticsPage.tsx`, `pages/BranchReportsPage.tsx` | `components/analytics/*` | `analytics.ts`, `analytics.css` |
| Nhật ký hoạt động | `pages/BranchActivityPage.tsx` | `components/activity/*` | `services/activityService.ts`, `types/activity.ts`, `activity.css` |
| Thông báo (chung) | | `components/NotificationList.tsx`, `NotificationErrorBoundary.tsx` | |

## 5. Lộ trình chuyển admin-fe sang `features/`

Đích:

```text
admin-fe/src/
├─ app/          App.tsx, routes, AdminLayout, Sidebar, Header, navigation.ts, roleAccess.ts
├─ features/
│  ├─ auth/  admin/  restaurant/  branches/  branch-staff/  tables/  menu/
│  ├─ orders/    (WF4)
│  ├─ payments/  (WF5)
│  └─ analytics/  activity/
├─ shared/       Dropdown, NotificationList, request helper, kiểu dùng chung
└─ styles.css
```

Cách làm để không vỡ việc của người khác:
1. Chuyển **từng tính năng một**, mỗi tính năng một PR, do người phụ trách WF đó làm hoặc đồng ý.
2. Chỉ chuyển file, sửa import; **không sửa logic** trong cùng PR (để review dễ).
3. Làm khi không có PR đang mở chạm vào cùng file; báo nhóm trước khi merge.
4. Sau mỗi PR: `npm test`, `npm run build`, mở thử trang đó.
5. Trang Thanh toán chuyển sang TypeScript là việc riêng của WF5, không gộp với việc chuyển thư mục.

## 6. Lịch sử

| Ngày | Nội dung |
|---|---|
| 2026-12-10 | Bản đầu: quy ước, bản đồ admin-fe, lộ trình. Cùng PR: xoá 8 file sao chép `-DESKTOP-FKG2HN3`, đổi tên hai `TableQrDialog`, thêm alias `@/` cho admin-fe, viết lại `customer-fe/README.md` |
