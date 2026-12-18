# WF3 — Thanh toán và doanh thu

> Trước 2026-12-16 phần này là WF5 (file cũ `docs/WF5.md`). Spec: [`wf3-menu-payment`](../.sdd/specs/wf3-menu-payment/SPEC.md) mục 1.2. Class CSS `wf5-…` và biến `WF5_CASSO_ENABLED` giữ tên cũ.

Trong `admin-fe`, Owner mở **Cấu Hình Thanh Toán** (`/payment-settings`) để xem doanh thu và cấu hình ngân hàng. Trang mở ở **Ngân hàng mặc định**, nơi thiết lập tài khoản nhận tiền và khóa Casso của nhà hàng. Chọn **Ngân hàng & Casso chi nhánh**, sau đó chọn chi nhánh để thiết lập tài khoản và khóa riêng. Chi nhánh chưa có tài khoản riêng kế thừa cấu hình mặc định.

Ở hai tab cấu hình ngân hàng, chọn **Ngân hàng** từ danh sách VietQR. Mã BIN được điền theo lựa chọn. Nếu danh sách tải lỗi, bấm **Tải lại danh sách ngân hàng**.

Điền `CASSO_LOOKUP_APP_ID` và `CASSO_LOOKUP_APP_SECRET` trong môi trường backend bằng thông tin Casso Open Platform có quyền `paykit:lookup:read`. Ô **Tên chủ tài khoản** tự điền sau khi tra cứu thành công. Khi chưa có kết quả, Owner vẫn có thể nhập tay. [API tra cứu Casso](https://www.vietqr.io/tra-cuu-stk)

Manager và Staff mở **Thanh Toán** (`/payments`) để thu tiền trong phạm vi chi nhánh được gán. Manager xem được doanh thu trong phạm vi đó. Owner mở **Gói Dịch Vụ** (`/subscriptions`) để xem gói, thời hạn và số suất chi nhánh đã dùng. Admin hệ thống quản lý danh mục gói.

Nhà hàng mới chưa có gói: Owner phải chọn gói tại **Gói Dịch Vụ** (mua VietQR hoặc tự bấm **Kích hoạt dùng thử**, một lần, 10 ngày) mới dùng được các chức năng quản lý.

Nhà hàng chưa mua gói trả phí có thể xem các gói đang bán cùng giá theo kỳ, hạn mức chi nhánh và tính năng. Khi đã có gói trả phí, **Gói Dịch Vụ** hiển thị gói hiện tại, thời hạn và mục **Các gói khác** để tham khảo.

Owner chọn kỳ và bấm **Đăng ký gói** hoặc **Gia hạn gói** để nhận VietQR. Mỗi nhà hàng có một yêu cầu chuyển khoản chờ xác nhận. Sau khi chuyển, bấm **Kiểm tra thanh toán** để tải lại thời hạn và lịch sử. Backend kích hoạt gói khi nhận webhook Casso khớp với yêu cầu. Cài các biến `PLATFORM_BILLING_BANK_BIN`, `PLATFORM_BILLING_ACCOUNT_NUMBER`, `PLATFORM_BILLING_ACCOUNT_NAME` và `PLATFORM_BILLING_CASSO_SECRET` trên backend. Trong Casso Flow, chọn tích hợp **Webhook V2**, chọn tài khoản nhận của nền tảng và cấu hình URL HTTPS công khai kết thúc bằng `/api/subscriptions/casso/webhook`. [Thiết lập Webhook Casso Flow](https://flow.casso.vn/docs/v3/webhook/thiet-lap-webhook-thu-cong/)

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
