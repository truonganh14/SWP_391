# TASKS WF5

Nhánh `feature/wf6` triển khai thử T502–T508 theo tài liệu Word và SPEC, bao gồm chuyển kho. T501 còn chờ chữ ký. Các task triển khai chờ kiểm thử và nghiệm thu trước khi đóng.

Việc còn lại của spec này. Mỗi task: làm một PR, xong thì đổi trạng thái và cập nhật bảng truy vết ở `SPEC.md` mục 8.

| ID | Việc | Yêu cầu | Ưu tiên | Trạng thái | Xong khi |
|---|---|---|---|---|---|
| T501 | Nhóm duyệt phạm vi và hợp đồng với WF3, WF4; ký SPEC mục 9 | Mục 2, 4.3 | Cao | Chưa làm | SPEC chuyển APPROVED |
| T502 | Backend: nguyên liệu, nhà cung cấp, định lượng | BR5-1 → BR5-5 | Cao | Chưa làm | API mục 5 chạy, test qua |
| T503 | Backend: sổ kho, tồn đầu kỳ, phiếu nhập, giá vốn bình quân | BR5-6 → BR5-8, INV5-1 → INV5-4 | Cao | Chưa làm | AC5-1 và test đối soát qua |
| T504 | Backend: trừ kho khi nấu, tự báo hết / mở lại món | BR5-9 → BR5-15 | Cao | Chưa làm | AC5-2, AC5-3, AC5-4 qua |
| T505 | admin-fe: màn Nguyên liệu, Nhà cung cấp, Định lượng (tab trong Thực đơn gốc), Tồn kho, Phiếu nhập | BR5-1 → BR5-11 | Cao | Chưa làm | Demo được luồng đợt 1 |
| T506 | Cảnh báo tồn thấp, hủy hàng (nút trên Màn Hình Bếp), kiểm kê | BR5-16 → BR5-20 | Trung bình | Chưa làm | AC5-5, AC5-6 qua |
| T507 | Báo cáo kho, giá vốn và lãi gộp | BR5-24 → BR5-26 | Trung bình | Chưa làm | AC5-7 qua |
| T508 | Chuyển kho giữa chi nhánh (tuỳ chọn) | BR5-21, BR5-22 | Thấp | Chưa làm | Test BR5-21, BR5-22 qua |

Ưu tiên lấy từ bảng khoảng trống chung ở [system-arch mục 13.1](../../global/system-arch.md).
