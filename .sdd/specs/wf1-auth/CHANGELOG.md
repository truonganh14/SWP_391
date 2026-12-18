# CHANGELOG WF1

| Phiên bản | Ngày | Người sửa | Nội dung |
|---|---|---|---|
| 1.0 | 2026-12-10 | Trường Anh | Bản đầu, nằm trong spec hệ thống chung (`doc/SPEC.md`) |
| 1.1.0 | 2026-12-10 | Trường Anh | Viết lại theo EARS, thêm nghiệm thu Given–When–Then và truy vết; tách ra `.sdd/specs/wf1-auth/` |
| 1.1.1 | 2026-12-14 | (người phụ trách WF1) | Bổ sung test cho BR1-3 → BR1-9, BR1-11 → BR1-15 và cập nhật mục Truy vết (T101–T103). Không đổi hợp đồng |
| 1.2.0 | 2026-12-16 | (người phụ trách WF1) | Thêm BR1-19: nhà hàng bị khoá thì chặn cả phiên khách đang ngồi bàn. Dashboard admin thêm `users.active`, `users.inactive`. Trang Gói dịch vụ của ADMIN thêm nút ngừng bán / mở bán. Sửa `BranchAccess` để MANAGER (gán qua `managerIds`) vào được đơn hàng và màn bếp của chi nhánh mình. Chỉ thêm, không phá hợp đồng cũ |
| 1.3.0 | 2026-12-18 | Trường Anh | Đối chiếu với code `8ecd22e`: ghi BR1-20 (gói hết hạn) vốn đã có trong `PlanGuardInterceptor`; ghi rõ `@RequirePlan` chưa được dùng. Không đổi code |
| 1.4.0 | 2026-12-18 | Trường Anh (Claude hỗ trợ) | Clarify, PLAN, checklist, analyze và converge theo Spec Kit. Thêm AC1-7, truy vết BR1-20. **Có đổi code:** 8 API của `RestaurantController`, `UserController` thêm `@PreAuthorize` (quyền không đổi). Test không còn gửi email thật khi máy có đặt `MAIL_HOST` |
| 1.5.0 | 2026-12-16 | (người phụ trách WF1) | Dashboard admin thêm `revenue` (doanh thu bán gói hôm nay / 7 ngày / 30 ngày) và `plans.byPlan[].expired`. Chỉ thêm trường, không phá hợp đồng cũ. Test: `AdminDashboardServiceTest` |
| 1.6.0 | 2026-12-17 | (người phụ trách WF1) | Thêm BR1-23: trang và API ADMIN xem lịch sử thanh toán gói toàn hệ thống (`GET /api/admin/transactions`, `/summary`, `/export`), chỉ đọc từ `subscriptionPayments`. Chỉ thêm API, không phá hợp đồng cũ |
| 1.7.0 | 2026-12-17 | (người phụ trách WF1) | Sửa BR1-4: nhập sai OTP 6 lần thì bắt buộc captcha (tự sinh, `GET /auth/captcha`), tổng 10 lần thì huỷ OTP (trước đây 5 lần thì huỷ). `verify-email` và `reset-password` nhận thêm `captchaId`, `captchaAnswer` (tuỳ chọn). Mã lỗi mới `CAPTCHA_REQUIRED`, `CAPTCHA_INVALID`. Không làm đăng nhập Google (vẫn ở mục 2.2 Ngoài phạm vi) |
| 1.8.0 | 2026-12-17 | (người phụ trách WF1) | Thêm BR1-21: nhà hàng mới không còn được tự gắn gói dùng thử; nhà hàng chưa có gói thì OWNER / MANAGER bị chặn API quản lý (409 `SUBSCRIPTION_NOT_FOUND`) cho tới khi Owner tự chọn gói ở mục Gói dịch vụ: mua gói VietQR hoặc tự bấm kích hoạt gói dùng thử (giữ nguyên `POST /api/restaurants/owned/trial`). |
| 1.9.0 | 2026-12-17 | (người phụ trách WF1) | Trang Admin "Nhà hàng": thêm bộ lọc `planState=expiring`, `planId` cho `GET /api/admin/restaurants` và `restaurantId` cho `/api/admin/transactions*` (tham số tuỳ chọn, tương thích ngược); giao diện chip lọc nhanh, khoá/mở khoá ngay trên hàng, dialog chi tiết 2 tab (Tổng quan, Thanh toán). Test: `AdminRestaurantServiceTest`, `AdminTransactionServiceTest` |
| 1.10.0 | 2026-12-18 | (người phụ trách WF1) | Admin: trang "Cấu hình thanh toán" (tài khoản nhận tiền mua gói lưu DB, `/api/admin/billing/*`) và xác nhận thủ công / huỷ yêu cầu chuyển khoản khi chưa dùng Casso. Thêm BR1-22. Thêm API (tương thích ngược) |
