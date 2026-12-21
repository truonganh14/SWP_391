# CHANGELOG WF4

| Phiên bản | Ngày | Người sửa | Nội dung |
|---|---|---|---|
| 1.0 | 2026-12-10 | Trường Anh | Bản đầu, nằm trong spec hệ thống chung (`doc/SPEC.md`) |
| 1.1.0 | 2026-12-10 | Trường Anh | Viết lại theo EARS, thêm nghiệm thu Given–When–Then và truy vết; tách ra `.sdd/specs/wf4-ordering/` |
| 1.2.0 | 2026-12-10 | Trường Anh | **Làm vỡ hợp đồng:** bỏ `GET /api/customer/tables/{branchId}` (thay bằng `?tableId=` trên API nhà hàng, BR4-19) và `DELETE /api/customer/orders/orderItem/{id}` (thay bằng `PUT` số lượng 0, xoá mềm, BR4-18); bỏ sự kiện `order-item:deleted`. WF4 còn 18 API |
| 1.3.0 | 2026-12-14 | Trường Anh | **Thêm, không vỡ hợp đồng:** lọc lịch sử đơn (`tableId`, `paid`, `guest`), `GET /orders/{orderId}` chi tiết đơn, khách xác nhận đã nhận món (`receivedAt`, mã lỗi `ITEM_NOT_SERVED`), báo món sai qua gọi nhân viên, lọc đơn theo bàn và gom món ở bếp (BR4-20 tới BR4-23). WF4 còn 20 API |
| 1.4.0 | 2026-12-18 | Trường Anh | Đối chiếu với code `8ecd22e`: thêm BR4-24 (bàn `OCCUPIED` khi có đơn), BR4-25 (móc trừ kho WF5), ghi ngoại lệ `order:paid` ở BR4-14, sửa tên tag. Không đổi code |
| 1.5.0 | 2026-12-18 | Trường Anh (Claude hỗ trợ) | Clarify, PLAN, checklist, analyze và converge theo Spec Kit. Thêm AC4-9, truy vết đủ test. **Có đổi code theo spec:** khách quét QR mở phiên qua `TableStatusService`, bàn được giữ ngay (BR4-1) |
| 1.6.0 | 2026-12-18 | Trường Anh (Claude hỗ trợ) | Thêm BR4-26, AC4-10: màn Staff hiện thông báo khi khách gọi. Trước đó backend phát `staff:call` nhưng admin-fe không nghe. Không đổi API hay sự kiện |
| 1.7.0 | 2026-12-18 | Trường Anh (Claude hỗ trợ) | **Thêm, không vỡ hợp đồng:** nút chuông dùng dữ liệu thật thay dữ liệu mẫu (BR4-27 tới BR4-29, AC4-11, AC4-12); 2 API `/api/task-notifs`, sự kiện `task-notif:taken`, mã lỗi `TASK_ALREADY_TAKEN`; `tasknotifs` thêm `type`, `refId`, `takenByName`; nội dung thông báo đổi sang tiếng Việt. BR4-26: thông báo khách gọi còn lại sau khi tải trang. WF4 còn 22 API |
| 1.9.0 | 2026-12-21 | Trường Anh (Claude hỗ trợ) | Thêm BR4-31, AC4-14: chặn đặt và duyệt món vượt kho; BR4-25 ghi sổ kho khi duyệt, đổi số lượng hoặc huỷ món đã duyệt thay vì khi nấu. Đi cùng WF5 0.4.0. Không đổi API hay sự kiện |
| 1.8.0 | 2026-12-19 | Trường Anh (Claude hỗ trợ) | Thêm BR4-30, AC4-13: máy khách tự sang bàn mới qua sự kiện `session:moved`; `GET /api/customer/cart` trả thêm `tableId`; `GET /api/customer/orders/{tableId}` trả mọi đơn của phiên |
| 1.9.1 | 2026-12-21 | Trường Anh (Claude hỗ trợ) | BR4-27: khách gọi, đơn mới, món nấu xong kêu chuông ở mọi trang (BR6-3) |
