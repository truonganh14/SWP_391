# WF5 — Thanh toán và doanh thu DineAura

Phạm vi lấy từ sheet `WF5 Payment & Revenue` trong `SWP391 - Project Tracking.xlsx`, đối chiếu các mục 1–22. DOCX bổ sung quy tắc tính tiền thừa, doanh thu và in hóa đơn. Bản Express cung cấp định dạng webhook và dữ liệu MongoDB để đối chiếu.

| Mục tracking | Triển khai |
| --- | --- |
| WF5-01, 03–04, 06–09 | Payment, hóa đơn theo phiên bàn, tiền mặt và tiền thừa, VietQR, trạng thái cho khách, xác nhận thủ công và in 80 mm. |
| WF5-05, 09 | Xác nhận từ sao kê là luồng demo chính. Webhook Casso là tích hợp tùy chọn cho thanh toán bàn. |
| WF5-12–17 | Cấu hình ngân hàng mặc định và riêng theo chi nhánh, mã hóa khóa Casso, hóa đơn và checkout khách. |
| WF5-18 | Đã cắt gửi email hóa đơn. Hóa đơn vẫn xem và in được. |
| WF5-19–20 | Báo cáo doanh thu toàn chuỗi và từng chi nhánh, có bộ lọc chi nhánh và thống kê món từ module Menu của WF3. |
| WF5-21–22 | Đã bỏ API và màn hình so sánh doanh thu riêng. |
| WF5-02, 10–11 | Đăng ký Casso và giao dịch thật là phần tùy chọn. Kiểm thử chéo WF1 tập trung vào đăng nhập và phân quyền. |

## Chạy local

- Backend dùng Spring Boot, JDK 17+ và MongoDB. Đặt `MONGODB_URI` nếu DB khác địa chỉ mặc định. Khởi động bằng `mvnw.cmd spring-boot:run`.
- Chạy `npm run dev -- --port 3000` trong `customer-fe`. Mở `http://localhost:3000/wf5.html` bằng tài khoản Owner, Manager hoặc Staff có phạm vi nhà hàng và chi nhánh phù hợp. Worker dùng cùng backend với luồng khách.
- Frontend mặc định gọi API WF5 tại `http://localhost:3800`. Dùng `VITE_APP_API=http://localhost:3800/api` để cấu hình cả màn WF5 và ứng dụng khách. Khi đổi origin, đặt `CORS_ORIGINS` ở backend.
- Mở phiên bàn từ ứng dụng khách. Khi các món đã sẵn sàng hoặc được phục vụ, khách có thể tạo QR từ hóa đơn. Nhân viên chọn chi nhánh, bàn và phiên ở màn WF5 để thu tiền. Khi demo chuyển khoản, nhân viên kiểm tra sao kê, nhập số tiền thực nhận và mã tham chiếu ngân hàng rồi bấm xác nhận. Phiên đã đóng vẫn xuất hiện trong lịch sử gần nhất của bàn để in lại hóa đơn.

## Tích hợp

- `CASSO_MASTER_KEY` là khóa AES-256 gồm 64 ký tự hex, dùng cho khóa ký Casso lưu trong MongoDB. Nếu tái sử dụng dữ liệu Express, dùng đúng khóa đã mã hóa dữ liệu đó. Tài khoản riêng của chi nhánh được ưu tiên. Mỗi yêu cầu mới chụp lại tài khoản nhận tiền để đối soát nếu cấu hình thay đổi sau đó.
- Khi cần tích hợp tự động, đặt `WF5_CASSO_ENABLED=true` và đăng ký webhook HTTPS `POST /api/payments/casso/webhook` theo định dạng dự án cũ. Header là `X-Casso-Signature: t=<epoch milliseconds>,v1=<HMAC-SHA512 hex>`. Nội dung ký gồm timestamp, dấu chấm và JSON sắp xếp khóa. Chữ ký có cửa sổ 10 phút. Khi dùng giao dịch kiểm tra `data.id=0`, đặt `WF5_CASSO_TEST_SECRET`. Khi nhân viên đối soát thủ công, dùng mã tham chiếu trên sao kê để khớp với `data.reference`.
- Listener trong module Order đánh dấu các đơn trong hóa đơn đã thanh toán. Listener trong module phiên bàn đóng phiên khi không còn đơn chưa trả. Các listener xử lý lặp theo cùng Payment. Chạy một instance Spring Boot cho luồng demo vì khóa phối hợp sửa đơn và chốt thanh toán dùng chung trong tiến trình. Các index MongoDB vẫn bảo vệ việc ghi nhận thanh toán trùng ở tầng lưu trữ.

## Kiểm thử

`mvnw.cmd test` chạy các tình huống tiền mặt, hóa đơn thay đổi, xác minh Casso và phân quyền. `npm run build` trong `customer-fe` tạo cả trang khách và `wf5.html`. Khi có môi trường tích hợp, dùng một bàn demo để kiểm tra tiền mặt, VietQR, xác nhận thủ công, in 80 mm, lọc doanh thu và đăng nhập theo vai trò WF1. Chỉ kiểm tra webhook lặp khi bật Casso.

