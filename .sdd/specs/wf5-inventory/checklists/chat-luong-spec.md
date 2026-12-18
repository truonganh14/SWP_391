# Danh mục kiểm tra (Checklist) chất lượng spec: WF5 Quản lý kho nguyên liệu

**Mục đích (Purpose)**: Kiểm câu chữ của yêu cầu đã đủ, rõ, nhất quán và đo được chưa. Không kiểm code.
**Ngày tạo (Created)**: 2026-12-18
**Tính năng (Feature)**: [SPEC.md](../SPEC.md)

**Người duyệt (Review Ownership)**: Linh. AI tạo danh mục và không tự đánh dấu.
**Ý nghĩa dấu (Marker Semantics)**: `[x]` nghĩa là yêu cầu viết đã đạt, không phải code đã xong.

## Đầy đủ

- [ ] CHK001 Có yêu cầu khi đổi `purchaseFactor` của nguyên liệu đã có phiếu nhập không? [Thiếu]
- [ ] CHK002 Có yêu cầu khi hai người cùng kiểm kê một chi nhánh không? [Trường hợp biên]
- [ ] CHK003 Mỗi nhóm luật BR5-1 → BR5-26 có tiêu chí AC không? [Đầy đủ, SPEC mục 7]

## Rõ ràng

- [ ] CHK004 Ngưỡng 5% có nêu rõ cách tính khi tồn sổ bằng 0 không? [Rõ ràng, BR5-20]
- [ ] CHK005 Cách làm tròn giá vốn có viết đủ để tính tay ra cùng số không? [Rõ ràng, BR5-25, INV5-4]

## Nhất quán

- [ ] CHK006 Múi giờ ở BR5-24 có khớp quy ước triển khai ở mục 5 không? [Mâu thuẫn]
- [ ] CHK007 Mã HTTP ở mục 5.6 có khớp quy ước system-arch 6.2 không? [Mâu thuẫn, T509]

## Phi chức năng

- [ ] CHK008 Chỉ tiêu 200 ms và 2 giây có nêu điều kiện đo (số nguyên liệu, số dòng sổ) không? [Đo được, mục 6]
- [ ] CHK009 Yêu cầu hạ tầng replica set có được ghi trong spec không? [Phụ thuộc]

## Ghi chú (Notes)

- Mục chưa đạt thì để trống, ghi nhận xét ngay dưới mục rồi sửa SPEC
- Mã CHK đánh số liên tiếp, không dùng lại
