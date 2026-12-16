# ADR-005 — Owner mua và gia hạn gói bằng VietQR

Phương án VietQR và webhook Casso của nền tảng được xác nhận trong yêu cầu ngày 2026-12-15. Đây là luồng mua gói online tương ứng phương án B của [RFC-004](RFC-004-mua-goi-online-va-landing.md). Phần landing page không thuộc quyết định này.

- Super Admin quản lý danh mục. Owner chọn gói và kỳ cho nhà hàng của mình. Giá, mã chuyển khoản và tài khoản nhận được lưu lúc tạo yêu cầu.
- Yêu cầu chờ và lịch sử giao dịch được lưu trên nhà hàng. Một cập nhật MongoDB đồng thời ghi lịch sử, đổi hạn và đóng yêu cầu. Chỉ mục duy nhất trên ID Casso chống ghi nhận lại giao dịch giữa các nhà hàng.
- Casso Flow gửi Webhook V2 có chữ ký tới endpoint nền tảng. Giao dịch tại bàn tiếp tục đi qua endpoint và cấu hình của WF5.
- Owner xác nhận chuyển khoản từng kỳ. Luồng này không lưu phương thức thanh toán có thể trích tiền định kỳ.
