# Danh sách công việc (Tasks): WF3 Thực đơn, thanh toán và doanh thu

**Đầu vào (Input)**: [SPEC.md](./SPEC.md), [PLAN.md](./PLAN.md)

Dấu `[x]`: code và test tự động đã có trong repo. Mã task không dùng lại. Đường dẫn test backend tính từ `src/test/java/com/dineaura/`, code từ `src/main/java/com/dineaura/`.

## Giai đoạn 1 (Phase 1): Đã có trước 2026-12-18

- [x] T301 Test BR3-7, BR3-8 trong `menu/SoldOutOrderBlockingTest.java`
- [x] T302 Test BR3-24 trong `payment/PaymentLifecycleServiceTest.java`

## Giai đoạn 2 (Phase 2): Làm ngày 2026-12-18

- [x] T303 Test BR3-14 trong `menu/BranchMenuAuditLogTest.java` (gán món, giá, ẩn/hiện, hết món)

## Phase 3: Convergence

Việc còn lệch sau khi so code với spec và plan (`/speckit-converge`, 2026-12-18).

- [ ] T304 Chốt rồi chặn giá món có phần lẻ (hiện `basePrice`, `customPrice` là `Double`) theo ENG-02, BR3-3 (`contradicts`: trái nhau)
- [ ] T305 Chốt việc ghi nhật ký khi đổi định mức suất, cập nhật BR3-14 và code nếu cần theo BR3-14, BR3-15 (`partial`: làm một phần)
- [ ] T306 Chạy thử Casso với tài khoản thật khi bật `WF5_CASSO_ENABLED` theo BR3-26 (`partial`: làm một phần)
