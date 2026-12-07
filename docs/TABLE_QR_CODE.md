# ID12 · Mã QR gọi món theo bàn

## Sử dụng

Đăng nhập bằng Owner, mở **Chi Nhánh → Quản lý → Quản lý phòng/bàn**.

- **Xem QR** mở bản xem trước của từng bàn, kèm tên nhà hàng, chi nhánh, khu vực và bàn. **Tải PNG** lưu ảnh vuông 768 × 768 px, nền trắng và vùng trắng bốn module. Tên file theo dạng `DineAura_[Branch]_[Room]_[Table].png`, với dấu tiếng Việt và ký tự tên file được chuẩn hóa.
- **In QR** mở hộp thoại in của trình duyệt. Bản in A4 chứa QR, nhãn bàn, sức chứa nếu có và logo nếu tải được. Người dùng tự chọn máy in hoặc Save as PDF.
- **In QR khu vực** lấy tất cả bàn đủ điều kiện trong khu vực. **In toàn bộ QR chi nhánh** cho phép chọn theo khu vực hoặc theo từng bàn. Số mã sẽ in cập nhật theo lựa chọn. Mỗi thẻ có tải PNG riêng. Lưới xem trước tự co giãn. CSS in ẩn dashboard, dùng hai cột trên A4 và giữ từng thẻ trên cùng một trang.

Admin lấy dữ liệu qua các API đã xác thực. QR chỉ tạo được cho bàn, khu vực và chi nhánh đang hoạt động. Bàn có `isDeleted: true` bị loại kể cả khi còn `isActive: true`. Trạng thái giữ bàn không ảnh hưởng đến việc in. Bộ lọc và tìm kiếm của ID11 chỉ ảnh hưởng danh sách trên màn hình. Bản in hàng loạt lấy toàn bộ bàn đủ điều kiện trong khu vực hoặc chi nhánh đã chọn. Luồng QR ở Admin dành cho Owner. Manager tiếp tục dùng các chức năng quản lý phòng/bàn trong phạm vi được cấp; chưa có hợp đồng phân quyền QR riêng cho Manager.

## Kiến trúc và API

| Bước | API hoặc route | Mục đích |
| --- | --- | --- |
| Admin lấy hồ sơ | `GET /api/restaurants/owned` | Tên, ID và logo nhà hàng của Owner |
| Admin kiểm tra phạm vi | `GET /api/branches/{branchId}`, `GET /api/rooms/{branchId}`, `GET /api/tables/?branchId=…` | Kiểm tra quan hệ nhà hàng, chi nhánh, khu vực và bàn bằng logic tenant hiện có |
| Khách mở QR | `/` trên Customer Frontend WF4 | Nhận bốn ID từ query string |
| WF4 tải thông tin | `GET /api/customer/restaurants/{restaurantId}/{branchId}`, `GET /api/customer/tables/{branchId}` | Tải nhà hàng, chi nhánh và thông tin bàn |
| Khách nhập tên | `POST /api/customer/auth/{restaurantId}/{branchId}/{tableId}` với `{ "name": "…" }` | Backend WF4 mở hoặc lấy phiên đang hoạt động của bàn, tạo Guest và cấp guest token |

Payload hiện hành, đã đối chiếu trong `origin/feature/wf4-customer` với `customer-fe/src/features/home/hooks/useCustomerSession.ts`, các service khách và `CustomerController`:

```text
<CUSTOMER_BASE_URL>/?restaurantId=<id>&branchId=<id>&roomId=<id>&tableId=<id>
```

Đây là bốn ObjectId mà WF4 hiện dùng làm đầu vào định tuyến. URL không chứa JWT Admin, guest token, tài khoản ngân hàng hay dữ liệu cá nhân. Admin mã hóa URL ngay trong trình duyệt và chỉ lấy các ID từ dữ liệu API đã xác thực. Không gửi nội dung QR tới dịch vụ tạo ảnh bên ngoài. Cờ `isDeleted` có sẵn được đọc và trả về qua DTO nếu tồn tại. Thay đổi này không cần migration hay ghi thêm trường.

## Bàn giao WF4 và giới hạn

- Khi triển khai, đặt `VITE_CUSTOMER_BASE_URL` tới bản Customer Frontend WF4 trỏ về backend WF4 cùng dữ liệu nhà hàng. Nhánh ID12 hiện không chứa source Customer Frontend có thể build hoặc API khách. Phần Customer được kiểm thử độc lập từ nhánh WF4 và cần được tích hợp khi triển khai chung.
- `roomId` hỗ trợ định tuyến giao diện. WF4 khôi phục phòng từ danh sách bàn khi khách quét lại mã sau khi bàn chuyển khu vực. Backend WF4 hiện kiểm tra nhà hàng–chi nhánh và chi nhánh–bàn trong luồng tạo Guest. Việc xác minh lại toàn bộ chuỗi gồm Room và dấu xóa mềm từ phía public vẫn thuộc WF4. Admin không cấp guest token và không tạo phiên.
- Hợp đồng hiện tại không có mã công khai độc lập, hạn dùng, phát hành lại hay thu hồi từng mã. Admin dùng điều kiện hoạt động và dấu xóa mềm để quyết định khả năng in. Mã giấy đã in có thể dùng lại nếu bàn được kích hoạt lại. QR là đường dẫn, không phải quyền quản lý. Nếu cần hết hạn hoặc thu hồi độc lập, cần duyệt hợp đồng WF4 về định danh ngẫu nhiên do server lưu, resolver công khai chỉ trả thông tin định tuyến tối thiểu, thu hồi phía server và xác minh lại quan hệ trước khi mở phiên. ID12 không mở endpoint mới.
- Chưa tìm thấy tài liệu nghiệp vụ BM01d hoặc BR-09 trong các nhánh nguồn đã kiểm tra. Mọi thay đổi hợp đồng nên đối chiếu hai tài liệu này khi có bản chính thức.

## Cấu hình và xử lý lỗi

Đặt `VITE_CUSTOMER_BASE_URL` trong môi trường chạy/build của `admin-fe`. Máy phát triển có thể dùng Customer Frontend WF4 trên cổng Vite mặc định `http://localhost:5173`. Khi quét từ điện thoại, dùng địa chỉ mạng mà điện thoại truy cập được. Bản production yêu cầu URL HTTPS và từ chối địa chỉ loopback, URL chứa thông tin đăng nhập và origin của Admin. URL production được cấu hình theo môi trường triển khai.

Các lỗi API phòng/bàn giữ cách xử lý ID11. Hết phiên chuyển về đăng nhập. Không có quyền hoặc không tìm thấy dữ liệu sẽ báo lỗi theo phạm vi. Nếu chưa cấu hình URL, bàn bị tắt hoặc không có bàn đủ điều kiện, hộp thoại hiển thị lý do. Lỗi tạo ảnh cho phép thử lại. Xem và in QR không gửi POST hay cập nhật MongoDB.

## Kiểm thử

- `npm.cmd test` kiểm tra URL, phạm vi tenant, loại bàn ẩn/xóa mềm, tên PNG và giải mã lại ảnh về URL gốc. `npm.cmd run build` kiểm tra TypeScript và production bundle.
- `RoomTableIntegrationTest` kiểm tra dấu xóa mềm với MongoDB tạm, xác minh bảng của tenant khác không truy cập được và thao tác tạo bàn không ghi cờ từ request.
- `admin-fe/browser-tests/room-table-flow.mjs` chạy với Admin/Spring Boot/MongoDB thử nghiệm. Đặt `DINEAURA_TEST_BACKEND` và `DINEAURA_TEST_FRONTEND`. Đặt thêm `DINEAURA_TEST_CUSTOMER_BASE` khớp với `VITE_CUSTOMER_BASE_URL` của Admin để chạy kiểm tra QR, gồm tải và giải mã PNG, xác minh PDF A4, lọc bàn in và responsive tại 1440, 1280, 1024, 768, 390 px. Dùng `DINEAURA_CHROMIUM` cho đường dẫn Chrome nếu không dùng browser do Playwright cài.
- Có thể đặt thêm `DINEAURA_TEST_WF4_BACKEND` trỏ tới backend thử nghiệm WF4 và chạy Customer Frontend WF4 tại URL trên để kiểm tra mở QR, hiển thị đúng bàn, tạo hoặc dùng lại GuestSession và từ chối chi nhánh thuộc nhà hàng khác. Cả hai backend thử nghiệm cần dùng chung một MongoDB tạm. Chỉ dùng dữ liệu dùng một lần vì bài test tạo nhà hàng, bàn và Guest thật trong database thử nghiệm.

Kết quả kiểm thử cục bộ gồm 23 bài test frontend và 85 bài test Java với MongoDB tạm. Chromium giải mã ảnh PNG tải từ Admin, tạo PDF A4 từ bản in một bàn, theo khu vực và theo chi nhánh, đồng thời kiểm tra phân trang với 12 bàn. URL giải mã mở đúng bàn trên Customer Frontend WF4 ở viewport 390 px. Backend WF4 cấp guest token sau khi khách nhập tên, dùng lại phiên đang mở cho khách thứ hai và từ chối khi thay ID nhà hàng bằng ID của tenant khác. Phép kiểm tra dùng Chromium thay cho camera điện thoại và không gửi đơn hàng hoặc truy cập Atlas.
