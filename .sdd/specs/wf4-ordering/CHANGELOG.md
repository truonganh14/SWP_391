# CHANGELOG WF4

| Phiên bản | Ngày | Người sửa | Nội dung |
|---|---|---|---|
| 1.0 | 2026-12-10 | Trường Anh | Bản đầu, nằm trong spec hệ thống chung (`doc/SPEC.md`) |
| 1.1.0 | 2026-12-10 | Trường Anh | Viết lại theo EARS, thêm nghiệm thu Given–When–Then và truy vết; tách ra `.sdd/specs/wf4-ordering/` |
| 1.2.0 | 2026-12-10 | Trường Anh | **Làm vỡ hợp đồng:** bỏ `GET /api/customer/tables/{branchId}` (thay bằng `?tableId=` trên API nhà hàng, BR4-19) và `DELETE /api/customer/orders/orderItem/{id}` (thay bằng `PUT` số lượng 0, xoá mềm, BR4-18); bỏ sự kiện `order-item:deleted`. WF4 còn 18 API |
| 1.3.0 | 2026-12-14 | Trường Anh | **Thêm, không vỡ hợp đồng:** lọc lịch sử đơn (`tableId`, `paid`, `guest`), `GET /orders/{orderId}` chi tiết đơn, khách xác nhận đã nhận món (`receivedAt`, mã lỗi `ITEM_NOT_SERVED`), báo món sai qua gọi nhân viên, lọc đơn theo bàn và gom món ở bếp (BR4-20 tới BR4-23). WF4 còn 20 API |
