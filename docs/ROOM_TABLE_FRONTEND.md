# ID 11 · Quản lý khu vực và bàn

## Đối chiếu API

Các endpoint dùng JWT và envelope `{code, success, message, data}`. Owner cần sở hữu nhà hàng. Manager cần được phân công chi nhánh. Màn hình cần cả ba quyền gói `manage_branch`, `manage_room` và `manage_table` để tải chi tiết chi nhánh, khu vực và bàn. Starter Trial cấp đủ các quyền này. Các ID đều là chuỗi ObjectId.

| Thao tác | Method và URL | Body hoặc query | Kết quả |
| --- | --- | --- | --- |
| Xác minh chi nhánh | GET `/api/branches/{branchId}` | — | 200 · Branch đã xác minh quyền |
| Danh sách khu vực | GET `/api/rooms/{branchId}` | — | 200 · mảng Room gồm cả khu vực ẩn và chưa có bàn |
| Danh sách bàn | GET `/api/tables/?branchId=…` | `branchId` | 200 · nhóm bàn theo ID phòng |
| Thêm khu vực | POST `/api/rooms/` | `{branchId, name}` | 200 · Room |
| Sửa khu vực | PUT `/api/rooms/{id}` | `{name}` | 200 · Room |
| Ẩn hoặc kích hoạt khu vực | PUT `/api/rooms/{id}/deactive` hoặc `/active` | — | 200 · Room |
| Thêm bàn | POST `/api/tables/` | `{branchId, roomId, name, capacity}` | 201 · Table |
| Chỉnh sửa bàn | PUT `/api/tables/{id}` | `{name, capacity}` | 200 · Table |
| Ẩn hoặc kích hoạt bàn | PUT `/api/tables/{id}/deactive` hoặc `/active` | — | 200 · Table |
| Giữ hoặc giải phóng bàn | PUT `/api/tables/change-availability` | `{tableId, isAvailable}` | 200 · Table |
| Chuyển bàn | PUT `/api/tables/change-room` | `{roomId, tableIds}` | 200 · `{matchedCount, modifiedCount}` |

API đầy đủ và quy tắc dữ liệu nằm trong [ROOM_TABLE_API.md](ROOM_TABLE_API.md). Hai endpoint bulk deactivate, danh sách phẳng theo phòng và cập nhật priority vẫn có thể được các luồng khác sử dụng.

`roomTable.ts` và adapter Snapshot trong `tableStatus.ts` dùng `requestEnvelope` từ `auth.ts` cho Fetch, Bearer header, timeout, cancellation, envelope parsing và lớp lỗi feature. Method, URL và contract của từng endpoint vẫn nằm tại adapter; không hợp nhất các endpoint CRUD khác nhau.

## Điều hướng và xác thực

Từ **Chi Nhánh**, chọn **Quản lý** ở một chi nhánh rồi mở **Quản lý phòng/bàn**. Owner dùng `/{slug}/dashboard/branches/{branchId}/rooms-tables`. Manager dùng `/branches/{branchId}/rooms-tables` vì hồ sơ hiện tại chưa cung cấp slug nhà hàng. Mục **Bàn & Đơn Hàng** trong Sidebar dẫn về danh sách để chọn chi nhánh.

Trang giữ nguyên AdminLayout, Sidebar, Header và thông báo thành công của dashboard. Breadcrumb và nút quay lại dẫn về danh sách chi nhánh. Các tab chưa có route được hiển thị ở trạng thái chưa triển khai.

Owner phải có slug khớp hồ sơ đã xác minh. Màn hình kiểm tra định dạng ID, tải Branch bằng API đã xác thực rồi mới tải Room và Table. Room và Table được ghép theo chuỗi nhà hàng, chi nhánh và phòng. Backend dùng JWT, quyền gói và các phân công hiện tại để quyết định quyền. STAFF và KDS không có route quản lý chi nhánh trong admin; các quyền nghiệp vụ riêng theo endpoint vẫn được Backend duy trì. Xem [TENANT_ISOLATION.md](TENANT_ISOLATION.md).

HTTP 401 chuyển về luồng đăng nhập hiện có. Sau khi xác thực lại, người dùng trở về trang đã mở. HTTP 403 và 404 báo lỗi theo phạm vi truy cập.

## Quản lý khu vực và bàn

- Nút **Thêm Khu Vực** tạo phòng. Menu khu vực hỗ trợ đổi tên, chuyển bàn và ẩn. Phòng đã ẩn có nút kích hoạt. Tên được trim và phải có ký tự khác khoảng trắng. DTO hiện tại không đặt giới hạn độ dài tên.
- Nút **Thêm Bàn** xuất hiện trong khu vực đang hoạt động thuộc chi nhánh đang hoạt động. Sức chứa phải là số nguyên dương biểu diễn được bằng Java `Integer`. Sửa bàn chỉ gửi tên và sức chứa. Kích hoạt và vô hiệu hóa dùng endpoint riêng, có xác nhận.
- Availability dùng thao tác **Giữ bàn** hoặc **Giải phóng bàn**. Khi giữ bàn, Backend có thể mở phiên khách. Khi giải phóng, Backend có thể từ chối nếu phiên còn món chưa hủy. Trạng thái hoạt động được lưu độc lập với availability.
- Menu khu vực cho phép chọn một hoặc nhiều bàn để chuyển. Menu bàn chọn sẵn bàn đó. Danh sách đích chỉ gồm phòng đang hoạt động khác phòng nguồn trong cùng chi nhánh. Frontend gửi một request `change-room` và tải lại toàn bộ chi nhánh khi Backend xác nhận. Backend kiểm tra quyền và đồng bộ số bàn của phòng nguồn, phòng đích. MongoDB standalone ghi theo từng document, nên lỗi hạ tầng có thể xảy ra trước khi đồng bộ xong.
- Bật **Hiển thị khu vực / bàn đã ẩn** để xem phòng và bàn có cờ hoạt động tắt. Ẩn phòng giữ các bàn thuộc phòng và cờ hoạt động riêng của từng bàn. API ID 7 không cung cấp thao tác xóa hoặc khôi phục phòng/bàn đã xóa.

## Thống kê, lọc và QR

Tổng bàn tính trên toàn bộ dữ liệu đã xác minh, kể cả bàn ẩn. Số bàn hoạt động yêu cầu chi nhánh, phòng và bàn đều bật. **Đang trống** và bộ lọc **Trống** dùng cùng điều kiện hoạt động cộng với `isAvailable=true`. Bàn có `isAvailable=false` được hiển thị là **Đang giữ** khi đang hoạt động. Số bàn trên từng phòng dùng `numberOfTable` từ Backend.

Backend chưa cung cấp dữ liệu khách đang ngồi, đặt bàn hoặc QR URL trong DTO ID 7. Hai thẻ tương ứng hiển thị **Chưa có dữ liệu trạng thái**. Tìm kiếm tên khu vực và bàn hỗ trợ tiếng Việt không dấu, kết hợp với bộ lọc và tùy chọn xem dữ liệu đã ẩn. Card bàn hiển thị **Chưa tạo mã QR**. Tạo, phát hành, xem ảnh và in QR thuộc ID 12.

## Lỗi và responsive

Danh sách có skeleton, trạng thái trống và nút **Thử lại** khi tải lỗi. Lỗi ghi có phản hồi rõ ràng giữ nguyên form và cho sửa để thử lại. Lỗi mạng, timeout, phản hồi 5xx hoặc `BRANCH_MUTATION_BUSY` có thể xảy ra sau khi Backend đã ghi. Hộp thoại giữ nội dung và khóa gửi lại cho đến khi người dùng đóng hộp thoại và tải dữ liệu để đối chiếu. Toast và dữ liệu mới xuất hiện sau khi request thành công.

Thống kê dùng bốn cột trên desktop và hai cột khi không gian giảm. Lưới bàn tự điều chỉnh. Trên mobile, thanh chức năng cuộn ngang trong vùng riêng, các điều khiển khu vực xuống dòng và dialog dùng chiều rộng màn hình.

## Chạy và kiểm thử

Chạy Spring Boot với MongoDB theo README. `VITE_API_BASE_URL` trỏ tới Spring Boot. Cấu hình `CORS_ORIGINS` bao gồm URL frontend. Mở `/api-docs` trên cổng Spring Boot để đối chiếu OpenAPI Room và Table.

```powershell
cd admin-fe
npm ci
npm run dev
npm run build
npm test
```

- **Unit** · `tests/roomTable.test.mjs` kiểm tra payload, JWT, tên/ID/sức chứa, ghép dữ liệu theo tenant, điều kiện báo bàn trống và ánh xạ lỗi. Các request ở lớp unit được mô phỏng.
- **Browser** · `browser-tests/room-table-flow.mjs` dùng Chromium, Spring Boot và MongoDB thật. Kịch bản tạo hai tenant trong database kiểm thử, kiểm tra điều hướng và tải lại, nhập và sửa, giữ và giải phóng, chuyển nhiều bàn, số lượng phòng, ẩn và kích hoạt, giới hạn tenant và responsive tại 1440, 1280, 1024, 768 và 390 px. Kịch bản ngắt request trong Chromium để kiểm tra skeleton, retry đọc, giữ dữ liệu form và chặn gửi lặp khi kết quả ghi chưa xác định.
- **Backend integration** · `RoomTableIntegrationTest` và `TenantIsolationIntegrationTest` dùng MongoDB thử nghiệm trên cổng ngẫu nhiên. Hai suite bao phủ cả quyền Manager, thao tác ngoài phạm vi và JWT.

```powershell
# Từ admin-fe, với frontend và Spring Boot kiểm thử đang chạy
npm install --no-save --package-lock=false playwright
npx playwright install chromium
$env:DINEAURA_TEST_BACKEND = 'http://localhost:3800'
$env:DINEAURA_TEST_FRONTEND = 'http://localhost:3001'
node browser-tests/room-table-flow.mjs
node browser-tests/branch-flow.mjs

# Từ thư mục gốc, dùng binary mongod cục bộ và dữ liệu kiểm thử riêng
$env:DINEAURA_TEST_MONGOD = 'C:\path\to\mongod.exe'
.\mvnw.cmd '-Dtest=RoomTableIntegrationTest,TenantIsolationIntegrationTest' test
```

## Kết quả nghiệm thu

- `npm run build` và 20 kiểm thử đơn vị frontend đạt.
- Chromium đạt luồng Owner của Task 11 ở năm kích thước với Spring Boot và MongoDB thử nghiệm. Luồng hồi quy Task 10 cũng đạt.
- 24 bài kiểm thử tích hợp Java đạt, gồm 14 cho Room/Table và 10 cho tenant. Quyền Manager được xác minh ở lớp tích hợp Backend.
