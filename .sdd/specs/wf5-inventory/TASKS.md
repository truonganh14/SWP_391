# Danh sách công việc (Tasks): WF5 Quản lý kho nguyên liệu

**Đầu vào (Input)**: [SPEC.md](./SPEC.md), [PLAN.md](./PLAN.md)

Dấu `[x]`: code và test tự động đã có trong repo. Mã task không dùng lại. Đường dẫn test backend tính từ `src/test/java/com/dineaura/`, code từ `src/main/java/com/dineaura/`.

## Giai đoạn 1 (Phase 1): Đã có trước 2026-12-18

- [x] T502 Nguyên liệu, nhà cung cấp, định lượng (BR5-1 → BR5-5): code trên `main`, **chờ nghiệm thu**
- [x] T503 Sổ kho, tồn đầu kỳ, phiếu nhập, giá vốn (BR5-6 → BR5-8): code trên `main`, **chờ nghiệm thu**
- [x] T504 Trừ kho khi nấu, tự báo hết và mở lại món (BR5-9 → BR5-15): code trên `main`, **chờ nghiệm thu**
- [x] T505 Màn hình kho ở `admin-fe/src/features/inventory/`: code trên `main`, **chờ nghiệm thu**
- [x] T506 Cảnh báo tồn thấp, hủy hàng, kiểm kê (BR5-16 → BR5-20): code trên `main`, **chờ nghiệm thu**
- [x] T507 Báo cáo kho, giá vốn, lãi gộp (BR5-24 → BR5-26): code trên `main`, **chờ nghiệm thu**
- [x] T508 Chuyển kho (BR5-21, BR5-22): code trên `main`, **chờ nghiệm thu**

## Giai đoạn 2 (Phase 2): Làm ngày 2026-12-18

- [x] T510 Test mã lỗi và luật còn thiếu trong `inventory/InventoryIntegrationTest.java`: BR5-2 → BR5-5, BR5-7, BR5-8, BR5-11, BR5-12, BR5-15 → BR5-17, BR5-19 → BR5-23

## Giai đoạn 3 (Phase 3): Cần người làm

- [ ] T501 Duyệt phạm vi và hợp đồng với WF3, WF4; ký SPEC mục 9
- [ ] T509 Chốt mã HTTP cho lỗi xung đột trạng thái (SPEC mục 5.6); đổi thì sửa cả admin-fe
- [ ] Chạy tay AC5-1 → AC5-9 để nghiệm thu T502 → T508 ✋

## Phase 4: Convergence

Việc còn lệch sau khi so code với spec và plan (`/speckit-converge`, 2026-12-18).

- [ ] T511 Chốt múi giờ báo cáo, rồi sửa `inventory/StockReports.java` hoặc câu chữ BR5-24 cho khớp theo BR5-24 (`contradicts`: trái nhau)
- [ ] T512 Đo thời gian trừ kho (p95 ≤ 200 ms) và báo cáo 30 ngày (≤ 2 giây) theo SPEC mục 6 (`missing`: thiếu)
- [ ] T513 Thêm test món huỷ sau khi nấu được tính vào hao hụt, hoặc bỏ luật theo BR5-18 (`partial`: làm một phần)
