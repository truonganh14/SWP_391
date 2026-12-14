# WF5 — Thanh toán và doanh thu

Trong `admin-fe`, Owner mở **Cấu Hình Thanh Toán** (`/payment-settings`) để thu tiền, xem doanh thu và cấu hình ngân hàng. Chọn **Ngân hàng mặc định** để thiết lập tài khoản nhận tiền và khóa Casso của nhà hàng. Chọn **Ngân hàng & Casso chi nhánh**, sau đó chọn chi nhánh để thiết lập tài khoản và khóa riêng. Chi nhánh chưa có tài khoản riêng kế thừa cấu hình mặc định.

Manager và Staff mở **Thanh Toán** (`/payments`) để thu tiền trong phạm vi chi nhánh được gán. Manager xem được doanh thu trong phạm vi đó. Owner mở **Gói Dịch Vụ** (`/subscriptions`) để xem gói, thời hạn và số suất chi nhánh đã dùng. Admin hệ thống kích hoạt hoặc gia hạn gói theo luồng quản trị hiện có.

## Chạy local

- Chạy MongoDB, đặt `MONGODB_URI` nếu cần, sau đó chạy `mvnw.cmd spring-boot:run`. API mặc định ở cổng 3800.
- Trong `admin-fe`, chạy `npm ci` và `npm run dev`, rồi mở `http://localhost:3001/payments`. Nếu API dùng cổng khác, đặt `VITE_API_BASE_URL` trước khi chạy frontend. Thêm origin của frontend vào `CORS_ORIGINS` nếu cấu hình backend chưa có.
- Ứng dụng khách tại `customer-fe` vẫn vào bằng QR của bàn. Khách mở hóa đơn và chọn cách thanh toán khi món đã sẵn sàng hoặc được phục vụ.

## Luồng thanh toán

1. Nhân viên chọn chi nhánh, bàn và phiên trong **Thu tiền**.
2. Với tiền mặt, nhập số tiền đã nhận. Backend đối chiếu tổng hóa đơn và tính tiền thừa.
3. Với chuyển khoản, chọn yêu cầu VietQR hiện có hoặc tạo mã, rồi kiểm tra sao kê và xác nhận thủ công. Phiên demo dùng xác nhận thủ công.
4. Sau khi ghi nhận thành công, backend đánh dấu các đơn đã trả, đóng phiên, cập nhật trạng thái bàn và phát Socket.IO `order:paid`. Có thể mở lại phiên đã đóng để in hóa đơn 80 mm.
5. Màn **Doanh thu** tổng hợp các thanh toán thành công và lấy danh sách món bán chạy từ module Menu của WF3.

## Casso tùy chọn

Bật `WF5_CASSO_ENABLED=true` để dùng `POST /api/payments/casso/webhook`. Cấu hình `CASSO_MASTER_KEY` và khóa ký bằng API ngân hàng đã có. Webhook kiểm tra chữ ký HMAC-SHA512, tài khoản, số tiền và giao dịch trùng. Nếu dùng thông báo kiểm tra Casso có `data.id=0`, đặt `WF5_CASSO_TEST_SECRET`.

Các mục 18, 21 và 22 đã hủy. Việc kiểm thử với Casso thật và giao dịch ngân hàng thật cần môi trường tích hợp.
