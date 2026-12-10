# DineAura Admin Frontend

ID 8 tạo ứng dụng quản trị độc lập tại `admin-fe/`. Ứng dụng dùng React 19, TypeScript 5.9, Vite 7, React Router, Lucide React và CSS thuần. Dashboard mở được ở chế độ khách để xem layout và các trạng thái trống. Vai trò và thông tin tài khoản xuất hiện sau khi xác minh hồ sơ với Spring Boot.

## Cài đặt và chạy

Yêu cầu Node.js 20.19+ hoặc 22.12+. Từ thư mục gốc của `SWP_391`, chạy:

```powershell
cd admin-fe
npm ci
Copy-Item .env.example .env
npm run dev
```

Mở [localhost:3001](http://localhost:3001). Biến `VITE_API_BASE_URL` mặc định trỏ đến `http://localhost:3800`. Cấu hình này chỉ chứa URL công khai.

```powershell
npm run build
npm run preview
```

Build kiểm tra kiểu TypeScript và xuất tệp tĩnh vào `admin-fe/dist/`. Khi triển khai, cấu hình máy chủ tĩnh trả `index.html` cho đường dẫn SPA để mở trực tiếp và tải lại các route.

## Ổn định frontend

| Dependency | Trước | Sau |
| --- | --- | --- |
| `react-router-dom` và `react-router` | 7.18.1 | 7.18.7 |
| `vite` | 7.3.1 | 7.3.8 |
| `esbuild` của Vite | 0.27.7 | 0.28.1 |

React và React DOM giữ ở 19.2.7, TypeScript ở 5.9.3 và plugin React của Vite ở 5.1.3. Phiên bản esbuild được ghim trong khoảng tương thích của Vite. Các bản cập nhật xử lý cảnh báo React Router, Vite và esbuild đã đối chiếu. `npm ci` thành công và `npm audit` báo 0 lỗ hổng trong lockfile sau cập nhật. [React Router advisory](https://github.com/advisories/GHSA-x8j4-g9rr-8j87) · [Vite advisory](https://github.com/vitejs/vite/security/advisories/GHSA-p4f5-76q4-ffq7) · [esbuild advisory](https://github.com/advisories/GHSA-g7r4-m6w7-qqqr)

Trên npm 11, chính sách lifecycle script có thể cảnh báo về script cài đặt của esbuild. Môi trường kiểm thử đã cài được binary theo nền tảng qua dependency tùy chọn và build thành công. `npm test` chạy unit test xác thực qua Node VM Modules và có thể in cảnh báo tính năng thử nghiệm của Node.

## Cấu trúc

| Tệp hoặc thư mục | Vai trò |
| --- | --- |
| `src/main.tsx` và `src/App.tsx` | Khởi động React, quản lý phiên hiện tại và khai báo route |
| `src/navigation.ts` | Nguồn chung cho route, tên trang, icon và nhóm điều hướng |
| `src/components/AdminLayout.tsx` | Khung dùng chung, điểm render `Outlet` và ngăn điều hướng trên mobile |
| `src/components/Sidebar.tsx` | Logo, vai trò, nhóm menu và nút thu gọn |
| `src/components/Header.tsx` | Tiêu đề theo route, tìm kiếm, thông báo và hồ sơ |
| `src/components/Dropdown.tsx` | Điều khiển mở, đóng khi click bên ngoài, di chuyển focus và Escape |
| `src/pages/` | Dashboard Home và đăng nhập |
| `src/auth.ts` | Gọi các endpoint xác thực và hồ sơ có sẵn |
| `src/shared/api/index.ts` | Điểm export chung cho API helpers dùng lại |
| `src/styles.css` | Màu thương hiệu, component và bố cục responsive |

### HTTP client dùng chung

`auth.ts` giữ Fetch transport hiện có và cung cấp `authenticatedRequest`, `requestEnvelope` và `requestPayload` cho các adapter nghiệp vụ. Client tập trung ghép `VITE_API_BASE_URL`, JSON request body, Bearer header và kết hợp `AbortSignal` của caller với timeout. `requestEnvelope` xác thực envelope `{ success, data }`; `requestPayload` giữ thêm metadata phân trang như `pagination` và `total`. Các helper nhận lớp lỗi của adapter để giữ cách xử lý lỗi theo feature. Timeout mặc định của envelope helpers là 12 giây; `apiJson` vẫn dùng 15 giây khi caller không truyền signal.

Các adapter vẫn quyết định URL, method, DTO và hành vi nghiệp vụ. `apiJson` trả `null` cho HTTP 204; logout bỏ qua body 204. Không áp envelope parsing cho những request có hợp đồng riêng.

## Điều hướng và bố cục

`/` chuyển đến `/dashboard`. Dashboard, `/branches`, `/rooms-tables`, `/kds`, `/menu`, `/payment-settings`, `/reports`, `/subscriptions`, `/settings`, `/change-password`, `/seed` và trang 404 dùng chung `AdminLayout`. Các route ngoài Dashboard và đăng nhập hiện dẫn đến trang chờ triển khai. Sidebar lấy mục hoạt động từ URL; Header cập nhật tên trang trong cùng layout.

Trong Branch Detail, route `/reports` và `/analytics` cùng render `BranchAnalyticsPage`; URL và route hiện có được giữ, không cần wrapper trang báo cáo riêng.

Sidebar desktop bắt đầu ở trạng thái mở rộng. Nút ở Sidebar và Header đều thay đổi trạng thái, được lưu bằng khóa `dineaura.admin.sidebar.collapsed`. Dưới 768 px, Sidebar trở thành drawer, hỗ trợ Escape, nút đóng, click lớp phủ và tự đóng khi chọn mục. Lưới Dashboard giảm số cột khi vùng hiển thị thu hẹp. Các mục thu gọn có tên truy cập và tooltip.

Tìm kiếm nhận từ khóa, có nút xóa và phím tắt `Ctrl+K` hoặc `Cmd+K`. Kết quả tìm kiếm toàn cục đang chờ API.

## Xác thực và vai trò

- `POST /auth/login` nhận email và mật khẩu. Admin frontend dùng access token từ phản hồi để gọi `GET /api/users/me` và lấy hồ sơ xác thực.
- Role Selector đọc vai trò duy nhất trong hồ sơ backend. Các vai trò ứng dụng hỗ trợ gồm Owner, Manager, Staff, Kitchen (KDS) và Admin theo enum hiện tại. Tính năng chuyển vai trò đang chờ hợp đồng backend.
- Hồ sơ có ảnh đại diện hoặc chữ cái đầu, tên, email và vai trò. Đăng xuất gửi `POST /auth/logout`, xóa phiên trong bộ nhớ và chuyển về `/login`. Backend dùng JWT stateless và endpoint logout hiện trả 204.
- Access token chỉ nằm trong bộ nhớ của tab. Reload đưa người dùng về chế độ khách. Form truyền mật khẩu cho endpoint đăng nhập và xóa trường khi đăng nhập thành công.
- Mỗi lượt đăng nhập có một `AbortController` dùng xuyên suốt login và tải hồ sơ. Rời trang hoặc gửi lại sẽ hủy lượt đang chạy. Giao diện chỉ nhận phiên từ lượt còn hiệu lực và bỏ qua lỗi hủy.
- Khi chạy backend cho Admin local, đặt `SPRING_PROFILES_ACTIVE=dev` cho tiến trình Spring Boot. Profile tự thêm `http://localhost:3001` vào các origin cấu hình trong `CORS_ORIGINS`. Khi chưa đặt `CORS_ORIGINS`, profile dùng `http://localhost:3000` và `http://localhost:5173` cho frontend local. Dùng origin chính xác, bao gồm cổng.
- Swagger JSON có tại `http://localhost:3800/api-docs` khi backend đang chạy. Các trang nghiệp vụ sau này cần bảo vệ theo phiên và dựa vào quyền, tenant mà backend xác minh trước khi tải dữ liệu.

## Thông báo và báo cáo

Dropdown thông báo tải danh sách mẫu theo nhu cầu và có bộ lọc **Chưa xử lý** và **Tất cả**. Nút **Nhận** cập nhật trạng thái mẫu và badge trong phiên hiển thị.

Error Boundary chỉ bao quanh danh sách thông báo. Khi module tải hoặc render lỗi, dropdown hiện thông báo lỗi và nút **Thử tải lại**, còn Dashboard, điều hướng và hồ sơ vẫn dùng được. Nút này thử lại việc nạp danh sách trong cùng trang. Lỗi kéo dài vẫn hiển thị trong dropdown, gồm trường hợp trình duyệt lưu lỗi khi thực thi module.

Dashboard dùng số 0 và trạng thái trống cho doanh thu, đơn hàng, giá trị đơn, chi nhánh, biểu đồ và món bán chạy. Nút **Làm mới** đang tắt cho đến khi có API tổng hợp. Các phần còn chờ tích hợp gồm thông báo vận hành, báo cáo tổng hợp, tìm kiếm toàn cục và chuyển ngữ cảnh vai trò.

## Kiểm thử ổn định

- **Unit test** chạy bằng `npm test`, kiểm tra hợp đồng hai request xác thực, phản hồi sai thông tin và việc bỏ dữ liệu đến muộn sau khi hủy login hoặc hồ sơ.
- **Browser test** chạy trên Chrome với bản build production. Bộ kiểm tra bao gồm 1440, 1280, 1024, 768 và 390 px, Sidebar, Router, hồ sơ, thông báo bình thường, lỗi tải module, lỗi khi module thực thi hoặc render và nút thử tải lại.
- **Backend integration test** dùng Spring Boot và MongoDB riêng cho kiểm thử. Kiểm tra đăng nhập, từ chối thông tin sai, logout, hủy login và hồ sơ khi quay lại, và bảo đảm lần gửi thứ hai sử dụng đúng token khi phản hồi lần đầu đến muộn.

## Thêm trang nghiệp vụ

1. Tạo component trang trong `src/pages/` hoặc một module nghiệp vụ riêng khi phần đó lớn hơn.
2. Thay placeholder tương ứng bằng route con dưới `AdminLayout` trong `src/App.tsx`. Nếu thêm đường dẫn mới, cập nhật nhóm menu và nhãn trong `src/navigation.ts`.
3. Xác minh hợp đồng API và quyền trong Swagger, rồi nối service của trang với phiên và thông tin tenant từ backend.

| Nhiệm vụ | Vị trí mở rộng |
| --- | --- |
| ID 9 · Hồ sơ nhà hàng | Route `/settings` hoặc route con của trang cài đặt |
| ID 10 · Quản lý chi nhánh | Route `/branches` |
| ID 11 · Quản lý phòng và bàn | Route `/rooms-tables` |
| ID 15 · Cấu hình thanh toán | Route `/payment-settings` |
| ID 17 · Sơ đồ bàn | Route con của `/rooms-tables` |
