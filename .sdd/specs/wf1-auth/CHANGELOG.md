# CHANGELOG WF1

| Phiên bản | Ngày | Người sửa | Nội dung |
|---|---|---|---|
| 1.0 | 2026-12-10 | Trường Anh | Bản đầu, nằm trong spec hệ thống chung (`doc/SPEC.md`) |
| 1.1.0 | 2026-12-10 | Trường Anh | Viết lại theo EARS, thêm nghiệm thu Given–When–Then và truy vết; tách ra `.sdd/specs/wf1-auth/` |
| 1.1.1 | 2026-12-14 | (người phụ trách WF1) | Bổ sung test cho BR1-3 → BR1-9, BR1-11 → BR1-15 và cập nhật mục Truy vết (T101–T103). Không đổi hợp đồng |
| 1.2.0 | 2026-12-16 | (người phụ trách WF1) | Thêm BR1-19: nhà hàng bị khoá thì chặn cả phiên khách đang ngồi bàn. Dashboard admin thêm `users.active`, `users.inactive`. Trang Gói dịch vụ của ADMIN thêm nút ngừng bán / mở bán. Sửa `BranchAccess` để MANAGER (gán qua `managerIds`) vào được đơn hàng và màn bếp của chi nhánh mình. Chỉ thêm, không phá hợp đồng cũ |
| 1.3.0 | 2026-12-18 | Trường Anh | Đối chiếu với code `8ecd22e`: ghi BR1-20 (gói hết hạn) vốn đã có trong `PlanGuardInterceptor`; ghi rõ `@RequirePlan` chưa được dùng. Không đổi code |
| 1.4.0 | 2026-12-18 | Trường Anh (Claude hỗ trợ) | Clarify, PLAN, checklist, analyze và converge theo Spec Kit. Thêm AC1-7, truy vết BR1-20. **Có đổi code:** 8 API của `RestaurantController`, `UserController` thêm `@PreAuthorize` (quyền không đổi). Test không còn gửi email thật khi máy có đặt `MAIL_HOST` |
