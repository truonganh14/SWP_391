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

1. **Tính năng là đơn vị.** Mỗi màn / nghiệp vụ một thư mục `src/features/<tên>/`, tên theo nghiệp vụ và khớp WF trong `.sdd/specs/` (ví dụ `orders`, `payments`, `branch-staff`).
2. **Bên trong tính năng** dùng các thư mục con khi cần: `components/`, `hooks/`, `services/` (gọi API), `types/`, `utils/`, `constants/`. Tính năng nhỏ có thể để phẳng vài file.
3. **Dùng chung:** chỉ đưa ra ngoài `features/` khi **hai tính năng trở lên** cùng dùng.
4. **Hạn chế import ruột tính năng khác.** Được import file API / logic của tính năng khác (ví dụ `@/features/branches/branch`, `@/features/restaurant/restaurant`); không import component con của tính năng khác. Thứ gì nhiều tính năng cùng cần thì chuyển ra `shared/`.
5. **CSS nằm cạnh component / trang của nó**, không để ở gốc `src/`. Gốc chỉ có CSS toàn cục (`styles.css`).
6. **Import đi ra khỏi thư mục hiện tại dùng alias `@/`** (cả hai frontend đã có). Import trong cùng thư mục dùng `./`.
7. **Một tên file, một nghĩa.** Không có hai file trùng tên ở hai thư mục khác nhau mà làm việc khác nhau; tên file trùng tên component được export.
8. **Không commit file sao chép, file xung đột** (`*-copy.*`, `*-<tên máy>.*`, `* (1).*`). Gặp thì xoá, giữ bản đang được import.
9. **TypeScript cho code mới.** Không thêm file `.js` vào `src/`.

## 3. customer-fe: đã theo quy ước

Xem [`customer-fe/README.md`](../customer-fe/README.md). Code chia theo việc khách làm: `features/{guest,menu,cart,orders,payment,call-staff}/` để phẳng, phần dùng chung ở `shared/`, route ở `App.tsx`.

## 4. admin-fe: bản đồ tìm code

```text
admin-fe/src/
├─ main.tsx, styles.css       Khởi động React; CSS toàn cục
├─ app/                       Khung app: App.tsx (route), AdminLayout, Sidebar, Header,
│                             navigation.ts (menu), roleAccess.ts (quyền)
├─ shared/                    auth.ts (phiên, authenticatedRequest), Dropdown, BranchDialog (khung dialog chung),
│                             TablePagination (phân trang bảng)
└─ features/
   ├─ auth/  admin/  dashboard/
   ├─ restaurant/  branches/  branch-staff/  tables/
   ├─ menu/  orders/  payments/  notifications/
   └─ analytics/  activity/
```

Trong mỗi tính năng: **trang** (`*Page.tsx`) và file API / logic / CSS nằm ở gốc thư mục; component con ở `components/`; hook ở `hooks/`; kiểu ở `types.ts`.

| Nghiệp vụ (WF) | Thư mục | File chính |
|---|---|---|
| Khung app, menu, quyền (chung) | `app/` | `App.tsx` (khai báo route), `navigation.ts`, `roleAccess.ts`, `AdminLayout.tsx`, `Sidebar.tsx`, `Header.tsx` |
| Phiên đăng nhập, gọi API, component dùng chung | `shared/` | `auth.ts` (`authenticatedRequest`, `verifyAdminSession`), `Dropdown.tsx`, `BranchDialog.tsx`, `TablePagination.tsx` |
| Đăng nhập, đăng ký, OTP, đổi mật khẩu (WF1) | `features/auth/` | `LoginPage.tsx`, `RegisterPage.tsx`, `VerifyEmailPage.tsx`, `ForgotPasswordPage.tsx`, `ChangePasswordPage.tsx`, `authForm.ts`, `wf1.css` |
| Quản trị nền tảng ADMIN (WF1) | `features/admin/` | `Admin*Page.tsx`, `AdminDialog.tsx`, `adminApi.ts` |
| Dashboard chủ nhà hàng | `features/dashboard/` | `DashboardPage.tsx` |
| Nhà hàng (WF2) | `features/restaurant/` | `CreateRestaurantPage.tsx`, `RestaurantSettingsPage.tsx`, `restaurant.ts` (API), `restaurantForm.ts`, `components/` |
| Chi nhánh (WF2) | `features/branches/` | `BranchManagementPage.tsx`, `BranchSettingsPage.tsx`, `branch.ts` (API, `branchListPath`), `branchForm.ts`, `branchDetail.ts`, `useBranchDetail.ts` (hook cho các tab chi nhánh), `components/BranchForm.tsx`, `components/BranchDetailLayout.tsx` (khung tab chi nhánh) |
| Nhân sự chi nhánh (WF2) | `features/branch-staff/` | `BranchStaffPage.tsx`, `branchStaffService.ts`, `types.ts`, `components/` |
| Phòng, bàn, sơ đồ bàn realtime (WF2) | `features/tables/` | `BranchRoomTablePage.tsx`, `TableStatusDiagramPage.tsx`, `roomTable.ts`, `tableStatus.ts`, `tableStatusRealtime.ts` (STOMP), `components/` |
| QR bàn (WF2) | `features/tables/qr/` | `TableQrDialog.tsx` (chọn kiểu in), `SingleTableQrDialog.tsx`, `RoomQrPrintDialog.tsx`, `BranchQrPrintDialog.tsx`, `tableQr.ts`, `tableQrService.ts`, `types.ts` |
| Thực đơn (WF3) | `features/menu/` | `MenuManagementPage.tsx`, `BranchMenuPage.tsx`, `menuService.ts`, `hooks/`, `components/` |
| Đơn theo bàn, màn bếp, lịch sử đơn (WF4) | `features/orders/` | `StaffOrdersPage.tsx`, `KitchenPage.tsx`, `OrderHistoryPage.tsx`, `orderService.ts` (API, socket, chuông), `components/BranchPicker.tsx`, `orders.css` |
| Nút chuông, thông báo khách gọi (WF4) | `features/notifications/` | `NotificationBell.tsx`, `StaffCallAlerts.tsx`, `useNotifications.ts` (API, socket, chuông), `notification.ts`, `notifications.css` |
| Thanh toán, doanh thu (WF3, trước là WF5; class CSS vẫn `wf5-…`) | `features/payments/` | `PaymentsPage.js`, `staff.js`, `revenue.js`, `bank.js`, `ui.js`, `payment.css` |
| Báo cáo, phân tích | `features/analytics/` | `AnalyticsPage.tsx`, `BranchAnalyticsPage.tsx`, `BranchReportsPage.tsx`, `analytics.ts`, `components/` |
| Nhật ký hoạt động | `features/activity/` | `BranchActivityPage.tsx`, `activityService.ts`, `types.ts`, `components/` |

Test (`admin-fe/tests/*.test.mjs`) nạp file nguồn theo đường dẫn; khi chuyển file, sửa đường dẫn trong test và trong `tests/srcFiles.mjs`.

## 5. Việc còn lại

1. **Trang Thanh toán sang TypeScript** (`features/payments/*.js`): việc của WF3 (phần thanh toán), làm riêng.
2. **`features/index.ts` cho từng tính năng** (xuất ra những gì tính năng khác được dùng) khi số import chéo tăng; hiện nhiều nhất là `branches/branch` (14 chỗ) và `restaurant/restaurant` (11 chỗ).
3. **`shared/BranchDialog.tsx`** là khung dialog dùng chung cho mọi tính năng: có thể đổi tên thành `Dialog.tsx` trong một PR riêng.
4. **Hai ngoại lệ đang chấp nhận:** `orders/KitchenPage.tsx` nhúng `menu/components/KitchenSoldOutPanel.tsx` (panel báo hết món thuộc nghiệp vụ thực đơn), và `dashboard/DashboardPage.tsx` đọc `app/navigation.ts` để dựng lối tắt. Nếu có tính năng thứ hai cần, chuyển ra `shared/`.

Khi thêm tính năng mới: tạo `features/<tên>/`, khai báo route trong `app/App.tsx`, mục menu trong `app/navigation.ts`, quyền trong `app/roleAccess.ts`.

## 6. Lịch sử

| Ngày | Nội dung |
|---|---|
| 2026-12-10 | Bản đầu: quy ước, bản đồ admin-fe. Cùng PR: xoá 8 file sao chép `-DESKTOP-FKG2HN3`, đổi tên hai `TableQrDialog`, thêm alias `@/` cho admin-fe, viết lại `customer-fe/README.md` |
| 2026-12-10 | Chuyển admin-fe sang `app/`, `shared/`, `features/` (131 file, chỉ đổi chỗ và import, không đổi logic); cập nhật test và tài liệu |
| 2026-12-10 | Bỏ import component con chéo tính năng: tách `useBranchDetail` ra `branches/useBranchDetail.ts`, chuyển `TablePagination` (kèm CSS) sang `shared/`, chuyển `branchListPath` từ `tables/roomTable.ts` về `branches/branch.ts` |
| 2026-12-19 | customer-fe: tách `features/home` thành `guest`, `menu`, `cart`, `orders`, `payment`, `call-staff`; gom file dùng chung vào `shared/`; không đổi logic |
