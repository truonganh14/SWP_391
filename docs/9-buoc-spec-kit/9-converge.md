# Bước 9. Converge: so lại code với spec

**Để làm gì:** Sau khi code, so lại một lần nữa. Còn lệch thì ghi thành việc mới.

**Lời nói mẫu:**

> "Nhóm em không nói là đã xong hết. Việc còn lại được ghi rõ, có mã và gắn với luật liên quan."

## Tình hình sau khi so lại

| Câu hỏi | Trả lời |
|---|---|
| Code chính đã chạy đúng spec chưa? | Các luật có test tự động đều qua. Phần cần chạy tay chưa nghiệm thu hết |
| Còn lệch bao nhiêu? | **12 việc**, đa số cần người phụ trách chốt |
| Việc nào nên chốt trước? | T209 (cách giữ bàn), T304 (kiểu tiền), T511 (múi giờ báo cáo) |

## WF1 Tài khoản

| Việc | Loại | Hiện tại | Xong khi | Người làm hoặc chốt |
|---|---|---|---|---|
| T106 | làm một phần | BR1-16 → BR1-18 là đoạn văn dài, chưa có AC | Tách thành câu WHEN/IF, mỗi câu một AC | Phụ trách WF1 |
| T107 | không có trong spec | `@RequirePlan` có code, không API nào dùng | Gắn vào API hoặc xoá | Phụ trách WF1 |

Bản gốc: [TASKS.md](../../.sdd/specs/wf1-auth/TASKS.md), phần Convergence

## WF2 Nhà hàng, bàn

| Việc | Loại | Hiện tại | Xong khi | Người làm hoặc chốt |
|---|---|---|---|---|
| T209 | làm một phần | Code đã giữ bàn khi quét QR, Đức chưa xác nhận | Đức ký BR2-10 | Đức |
| T210 | làm một phần | Test nhập file mới dùng `.csv` | Có test đọc một file `.xlsx` thật | Đức |

Bản gốc: [TASKS.md](../../.sdd/specs/wf2-restaurant/TASKS.md), phần Convergence

## WF3 Thực đơn, thanh toán

| Việc | Loại | Hiện tại | Xong khi | Người làm hoặc chốt |
|---|---|---|---|---|
| T304 | trái nhau | `basePrice`, `customPrice` là `Double` | Lưu giá lẻ bị từ chối, có test | Tùng |
| T305 | làm một phần | Đổi định mức suất không để lại nhật ký | Chốt có hay không, sửa BR3-14 cho khớp | Tùng |
| T306 | làm một phần | Casso tắt mặc định, chưa chạy tài khoản thật trong lần kiểm này | Chuyển khoản thật, đơn tự thành đã trả | Tùng |

Bản gốc: [TASKS.md](../../.sdd/specs/wf3-menu-payment/TASKS.md), phần Convergence

## WF4 Gọi món, bếp

| Việc | Loại | Hiện tại | Xong khi | Người làm hoặc chốt |
|---|---|---|---|---|
| T408 | làm một phần | Code thử lại 5 lần, BR4-5 không nhắc | Câu chữ BR4-5 khớp code | Trường Anh |
| T409 | làm một phần | Phòng tắt trả `ROOM_INACTIVE`, BR4-2 không nhắc | BR4-2 có trường hợp phòng tắt | Trường Anh |

Bản gốc: [TASKS.md](../../.sdd/specs/wf4-ordering/TASKS.md), phần Convergence

## WF5 Kho

| Việc | Loại | Hiện tại | Xong khi | Người làm hoặc chốt |
|---|---|---|---|---|
| T511 | trái nhau | Spec ghi hai múi giờ khác nhau | Chọn một, sửa spec hoặc `StockReports.java` | Linh |
| T512 | thiếu | Chưa đo mục tiêu 200 ms và 2 giây | Có số đo ghi lại trong báo cáo | Linh |
| T513 | làm một phần | BR5-18 chưa có test và hiện chưa dùng tới | Có test, hoặc bỏ luật | Linh |

Bản gốc: [TASKS.md](../../.sdd/specs/wf5-inventory/TASKS.md), phần Convergence

## Việc cần người làm, không thuộc phần này

- Trường Anh: chạy tay trên điện thoại và màn bếp (T407).
- Linh: nghiệm thu tay WF5 theo [kịch bản kho](../WF6-kho.md).
- Cả nhóm: ký mục Xác nhận trong spec.

---

[← Bước 8](8-implement.md) | [Mục lục](README.md)
