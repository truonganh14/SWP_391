# Danh mục kiểm tra (Checklist) chất lượng spec: WF4 Gọi món và bếp

**Mục đích (Purpose)**: Kiểm câu chữ của yêu cầu đã đủ, rõ, nhất quán và đo được chưa. Không kiểm code.
**Ngày tạo (Created)**: 2026-12-18
**Tính năng (Feature)**: [SPEC.md](../SPEC.md)

**Người duyệt (Review Ownership)**: Trường Anh. AI tạo danh mục và không tự đánh dấu.
**Ý nghĩa dấu (Marker Semantics)**: `[x]` nghĩa là yêu cầu viết đã đạt, không phải code đã xong.

## Đầy đủ

- [ ] CHK001 BR4-2 có nêu đủ mọi lý do từ chối khách, gồm phòng tắt không? [Đầy đủ]
- [ ] CHK002 Có yêu cầu khi `guestToken` hết hạn giữa bữa ăn không? [Trường hợp biên, BR4-17]
- [ ] CHK003 Có giới hạn số lượng mỗi món, số món mỗi đơn không? [Thiếu]

## Rõ ràng

- [ ] CHK004 BR4-5 có nói rõ hệ thống tự thử lại hay trả lỗi ngay không? [Mơ hồ]
- [ ] CHK005 BR4-11 có nói ai nhận mã lỗi nào không? [Rõ ràng]

## Nhất quán

- [ ] CHK006 BR4-1, BR4-24 có khớp BR2-10 và AC-DEMO bước 4, 5 không? [Nhất quán]
- [ ] CHK007 Tên sự kiện trong BR có khớp bảng system-arch 9.1 không? [Nhất quán]

## Đo được

- [ ] CHK008 Mỗi luật giao diện (BR4-22, BR4-23) có tiêu chí để người kiểm tay kết luận đạt hay không? [Đo được]
- [ ] CHK009 Yêu cầu "cập nhật trong 2 giây" có nêu điều kiện mạng không? [Đo được, AC4-1]

## Ghi chú (Notes)

- Mục chưa đạt thì để trống, ghi nhận xét ngay dưới mục rồi sửa SPEC
- Mã CHK đánh số liên tiếp, không dùng lại
