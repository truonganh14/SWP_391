# CHANGELOG WF5

| Phiên bản | Ngày | Người sửa | Nội dung |
|---|---|---|---|
| 0.1.0 | 2026-12-16 | Trường Anh | WF5 đổi thành **Quản lý kho nguyên liệu**: bản đề xuất đầu tiên. Spec thanh toán WF5 cũ (1.1.0) đã gộp vào [WF3](../wf3-menu-payment/CHANGELOG.md) |
| 0.2.0 | 2026-12-18 | Trường Anh | Đối chiếu với code `8ecd22e`: ghi nhận đã có code trên `main`; sửa trạng thái phiếu kiểm kê, trường của phiếu, mã lỗi và HTTP theo code; T502–T508 chuyển "Chờ nghiệm thu"; thêm T509. Không đổi code |
| 0.3.0 | 2026-12-18 | Trường Anh (Claude hỗ trợ) | Clarify, PLAN, checklist, analyze và converge theo Spec Kit; thêm 6 test luật kho và ghi lại truy vết theo từng luật. Không đổi code |
| 0.4.0 | 2026-12-21 | Trường Anh (Claude hỗ trợ) | **Đổi luật:** trừ kho khi nhân viên duyệt món thay vì khi bếp nấu (BR5-9); khách không đặt quá số phần còn nấu được, tính cả món chờ duyệt (BR5-38); duyệt bị từ chối khi tồn không đủ (BR5-39); huỷ hoặc giảm món đã duyệt thì cộng trả bằng dòng sổ mới `RETURN` (BR5-40, INV5-2); BR5-12 không còn cho bán khi tồn âm. Dùng lại mã lỗi `MENU_ITEM_INSUFFICIENT_STOCK`. Cần Linh xác nhận |
| 0.4.1 | 2026-12-21 | Trường Anh (Claude hỗ trợ) | Đổi số các luật trừ kho của 0.4.0 cho khỏi trùng với luật phân trang của WF6: BR5-27→29 thành BR5-38→40, AC5-10, AC5-11 thành AC5-18, AC5-19; AC5-9 (món đã xoá) thành AC5-20. BR5-38: đặt, sửa, huỷ, duyệt món có định lượng thì phát `menuItem:soldOut` để các bàn tải lại thực đơn; giỏ vượt số phần còn lại thì khoá Đặt món, báo rõ tên món |
| 0.3.1 | 2026-12-18 | Linh (luật, code); Trường Anh, Claude hỗ trợ (truy vết) | BR5-19: ô trống khi kiểm kê dùng số sổ lúc mở phiếu, 0 là số đếm thật. BR5-21: hiện số dư khi chuyển, từ chối phiếu chuyển quá tồn. BR5-18: bỏ câu ghi chú về quyền huỷ của WF4. Thêm test chuyển kho vào truy vết |
| 0.3.2 | 2026-12-19 | Trường Anh (Claude hỗ trợ), **chờ Linh xem lại** | BR5-4: định lượng của món đã xoá không còn chặn xoá nguyên liệu. Thêm AC5-20 và test. BR5-13: sửa code cho khớp luật, món đã xoá không còn làm dừng việc báo hết món của các món dùng chung nguyên liệu |
