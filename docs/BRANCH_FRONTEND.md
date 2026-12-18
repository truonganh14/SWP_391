# ID 10 · Quản lý chi nhánh DineAura

Owner quản lý chi nhánh tại `/{slug}/dashboard/branches`. Sidebar dùng slug đã xác minh qua `GET /api/restaurants/owned` và đánh dấu mục **Chi Nhánh** khi mở trang. Route `/branches` chuyển Owner đến đường dẫn chính. Manager dùng `/branches` vì hồ sơ hiện tại của Manager chưa có slug nhà hàng. Dashboard, Header, Sidebar và thông báo dùng các thành phần quản trị hiện có.

## Kiến trúc và API

`BranchManagementPage.tsx` quản lý danh sách, bộ lọc, quota và trạng thái hộp thoại. `BranchDialog.tsx` dùng dialog native để giữ focus khi mở. `BranchForm.tsx` dùng chung cho tạo và sửa, với kiểm tra và dựng payload trong `branchForm.ts`. `branch.ts` khai báo DTO, giữ URL/method của Branch API và dùng `requestEnvelope` chung để gửi JWT, hủy request, áp timeout và đọc response envelope.

| Thao tác | Request | Kết quả |
| --- | --- | --- |
| Danh sách | `GET /api/branches/` | 200 với các chi nhánh trong phạm vi và đối tượng Manager trong `managerIds` |
| Tạo | `POST /api/branches/` | 201 với chi nhánh mới |
| Chi tiết | `GET /api/branches/{id}` | 200 với chi nhánh và mảng ID Manager |
| Sửa | `PUT /api/branches/{id}` với các trường thay đổi | 200 với chi nhánh đã cập nhật |
| Khóa hoặc mở khóa | `PUT /api/branches/{id}/status` với `{isActive: boolean}` | 200 với `data: null` |
| Xóa mềm | `DELETE /api/branches/{id}` | 200 với `data: null` |
| Phân công | `POST /api/branches/managers` với `{branchId, managerId}` | 200 với `data: null` |

Các phản hồi thành công dùng envelope `{code, success, message, data}`. Mô tả đầy đủ ở [Branch API](BRANCH_API.md).

## Danh sách và thao tác

- Hai thẻ trạng thái đếm trên toàn bộ danh sách API đã trả về. Tìm kiếm tiếng Việt có hoặc không có dấu, theo tên và địa chỉ, kết hợp với bộ lọc trạng thái. Dữ liệu nhân viên, KDS và mã chi nhánh chưa có trong Branch DTO. Hai thẻ thống kê tương ứng hiển thị **Chưa có dữ liệu**.
- Tạo yêu cầu tên, địa chỉ, số điện thoại hợp lệ và ít nhất một ngày hoạt động. Tên và địa chỉ được trim. Backend kiểm tra tên trùng trong tenant, phân biệt hoa thường và giữ tên của chi nhánh đã xóa mềm.
- Hộp thoại chi tiết lấy dữ liệu hiện hành khi mở. Form sửa gửi các trường thay đổi, giữ giá trị cũ ở các trường còn lại và báo khi có thay đổi chưa lưu. Lỗi ghi giữ nguyên form. Spinner và khóa request ngăn gửi trùng.
- Khóa, mở khóa và xóa cần xác nhận. Danh sách và quota được tải lại sau khi Backend xác nhận. Nếu chi nhánh còn dữ liệu liên quan, màn hình hiển thị `BRANCH_HAS_DEPENDENCIES` bằng tiếng Việt.
- Tên Manager lấy từ dữ liệu danh sách. Hộp thoại phân công hiển thị Manager hiện tại. Branch API có endpoint ghi nhận phân công cho Manager hoạt động cùng tenant và cho phép một Manager quản lý nhiều chi nhánh. Backend hiện cần thêm API tìm ứng viên đủ điều kiện để người dùng chọn và gửi từ giao diện.

## Giờ mở cửa và tài khoản ngân hàng

Giữ đúng tên trường `openningHours`. Mỗi mục gồm `dayOfWeek` từ `Monday` đến `Sunday`, `openTime` và `closeTime`. Form tạo khởi tạo Thứ Hai đến Thứ Bảy 09:00–18:00 và tắt Chủ Nhật. UI yêu cầu giờ đóng sau giờ mở trong cùng ngày. DTO hiện kiểm tra enum và định dạng giờ. Form chỉ gửi ngày bật. Khi sửa, Backend bỏ qua mảng rỗng nên form yêu cầu giữ ít nhất một ngày khi thay đổi lịch.

`customBankAccount` nhận `bankName`, `accountName` và `accountNumber`. Khi tạo, bỏ qua trường này để Backend dùng tài khoản mặc định của nhà hàng. Khi sửa, Backend hợp nhất các trường được gửi và hiện chưa có thao tác xóa tài khoản riêng. Số tài khoản chỉ ghi. Chi tiết hiển thị tên ngân hàng và tên chủ tài khoản từ phản hồi. Bản nháp giữ trong bộ nhớ của phiên trình duyệt.

## Gói dịch vụ

Thẻ gói lấy `numberOfBranches` và `subscriptionExpireTime` từ hồ sơ Owner. `visibleBranchCount` đếm chi nhánh chưa xóa và có thể khác số suất được dùng. Backend hiện có thể giữ suất của chi nhánh đã xóa khi chi nhánh còn trạng thái hoạt động. UI nhận diện Starter Trial qua ID gói cố định của Backend và dùng ngày hết hạn API trả về.

`numberOfBranch` và `allowedRightKeys` thuộc bản ghi gói nội bộ. API hiện chưa trả hạn mức, số suất còn lại hoặc quyền `manage_branch` trong hồ sơ. Vì vậy UI hiển thị số đã dùng và trạng thái thiếu dữ liệu hạn mức. Backend xác thực quyền gói khi gọi Branch API và quyết định giới hạn tạo hoặc mở khóa. UI hiển thị mã lỗi gói và tắt tạo khi xác định gói hết hạn, thiếu quyền hoặc không hợp lệ.

## Phiên đăng nhập và phạm vi nhà hàng

Owner được tạo, sửa, đổi trạng thái, xóa, cấu hình ngân hàng và phân công theo quyền Backend. Manager chỉ xem và chỉnh các trường vận hành trong phạm vi được phân công. Sidebar chỉ đọc vai trò từ hồ sơ xác thực. Staff và KDS không vào được trang chi nhánh.

Route Owner kiểm tra slug với hồ sơ nhà hàng. Request Branch không gửi restaurant ID hoặc owner ID. Backend tiếp tục quyết định quyền theo JWT, tenant và phân công. Xem [cách ly nhà hàng](TENANT_ISOLATION.md) và [Restaurant API](RESTAURANT_API.md).

HTTP 401 chuyển qua màn đăng nhập hiện có. Bản nháp form được giữ trong bộ nhớ và chỉ khôi phục cho cùng tài khoản và phạm vi nhà hàng. Người dùng tự gửi lại khi sẵn sàng. HTTP 400, 403, 404, 409, 500, 503 và lỗi mạng hiển thị thông báo tiếng Việt. Lỗi trùng tên và lỗi khóa ghi bận có thông báo riêng. Các thao tác ghi không tự gửi lại. Danh sách và chi tiết có nút **Thử lại**.

## Hiển thị theo cỡ màn hình (responsive)

Desktop hiển thị thẻ theo hàng ngang. Tablet dùng lưới hai cột khi không gian giảm. Mobile xếp ô tìm kiếm và form theo cột, giữ bộ lọc cuộn ngang khi cần và cho phép cuộn nội dung dialog. Trình duyệt được kiểm tra tại 1440, 1280, 1024, 768 và 390 px bằng kịch bản bên dưới.

## Chạy và kiểm thử

Chạy Spring Boot với MongoDB theo README. Đặt `CORS_ORIGINS` cho địa chỉ frontend. Mở `/api-docs` trên cổng Spring Boot để đối chiếu OpenAPI.

```powershell
cd admin-fe
npm ci
$env:VITE_API_BASE_URL = 'http://localhost:3800'
npm run dev
npm run build
npm test
```

- **Unit** · `tests/branch.test.mjs` kiểm tra DTO, các route và JWT, tìm kiếm và lọc, validation, partial PUT và ánh xạ lỗi. HTTP được mô phỏng trong kiểm thử đơn vị.
- **Browser** · `browser-tests/branch-flow.mjs` sử dụng Chromium và API thật, kiểm tra đăng nhập, onboarding, danh sách, tìm kiếm, lọc, validation, trùng tên, tạo, sửa, tài khoản ngân hàng, giờ mở cửa, khóa, mở khóa, xóa, quota, slug khác tenant và tràn ngang tại năm kích thước. Kịch bản mô phỏng mất kết nối ở lượt đọc và gửi token không hợp lệ để kiểm tra HTTP 401 từ Backend, đăng nhập lại và khôi phục form. Kịch bản tạo tài khoản riêng và để lại dữ liệu trong database kiểm thử.
- **Backend integration** · Chạy Maven với `DINEAURA_TEST_MONGOD` trỏ đến binary MongoDB để suite Branch và tenant chạy trên MongoDB thật. Phân công, giới hạn tenant và xung đột ghi được kiểm tra ở lớp này.

Chạy kiểm thử trên trình duyệt từ `admin-fe` với Playwright và Chromium đã cài. Có thể đặt `DINEAURA_PLAYWRIGHT_MODULE` thành đường dẫn tuyệt đối tới package Playwright đã có, và `DINEAURA_CHROMIUM` thành đường dẫn executable Chromium hoặc Chrome.

```powershell
npm install --no-save --package-lock=false playwright
npx playwright install chromium
$env:DINEAURA_TEST_BACKEND = 'http://localhost:3800'
$env:DINEAURA_TEST_FRONTEND = 'http://localhost:3001'
node browser-tests/branch-flow.mjs
```

## Kết quả nghiệm thu

- `npm run build` và 14 kiểm thử đơn vị frontend đạt.
- Chromium đạt luồng trên Spring Boot biên dịch từ source hiện tại và MongoDB cục bộ tại cả năm kích thước.
- Branch có 30 bài kiểm thử đạt, gồm 20 bài tích hợp MongoDB. Tenant và Restaurant cũng đạt. Bộ Java đầy đủ có kết quả qua nhiều lượt chạy. Room/Table đạt 14 bài ở lượt đầu, sau đó MongoDB không khởi động được trong lượt chạy lại vì ổ đĩa hết chỗ.
