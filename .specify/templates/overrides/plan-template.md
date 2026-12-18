# Kế hoạch thực hiện (Implementation Plan): [TÍNH NĂNG]

**Nhánh (Branch)**: `feature/[tên]` | **Ngày (Date)**: [NGÀY] | **Đặc tả (Spec)**: [spec.md](./spec.md)

## Tóm tắt (Summary)

[Yêu cầu chính và hướng kỹ thuật đã chọn]

## Bối cảnh kỹ thuật (Technical Context)

<!-- Các giá trị dưới là của dự án. Chỉ sửa khi tính năng thật sự khác; chỗ chưa rõ ghi NEEDS CLARIFICATION. -->

**Ngôn ngữ (Language/Version)**: Java 17 (backend), TypeScript (frontend)

**Thư viện chính (Primary Dependencies)**: Spring Boot 3.3; React + Vite; Socket.IO, STOMP

**Lưu trữ (Storage)**: MongoDB; giao dịch cần replica set hoặc Atlas

**Kiểm thử (Testing)**: `./mvnw test` với `DINEAURA_TEST_MONGOD`; `npm test` (admin-fe); `npm run lint` (customer-fe)

**Nền tảng (Target Platform)**: Trình duyệt; màn khách dùng tốt từ 375 px

**Loại dự án (Project Type)**: Ứng dụng web, một backend và hai frontend

**Mục tiêu hiệu năng (Performance Goals)**: [Ví dụ: cập nhật realtime dưới 2 giây trong LAN]

**Ràng buộc (Constraints)**: Một instance backend; không thêm thư viện khi trưởng nhóm chưa đồng ý; [khác]

**Quy mô (Scale/Scope)**: [Số màn, số API, số chi nhánh]

## Kiểm tra constitution (Constitution Check)

*CỔNG: phải đạt trước Giai đoạn 0, kiểm lại sau Giai đoạn 1. Luật gốc: `.sdd/global/constitution.md`.*

| Nhóm luật | Đạt? | Ghi chú |
|---|---|---|
| SEC-01 → SEC-06: secret, quyền, lọc tenant, lỗi | [ ] | |
| DATA-01, DATA-02, PAY-01: xoá mềm, ảnh chụp giá, thanh toán một lần | [ ] | |
| ARCH-01 → ARCH-07: phân tầng, `ApiResponse`, sự kiện, ranh giới WF, thư viện | [ ] | |
| ENG-01 → ENG-06: test, truy vết, VND, UTC | [ ] | |
| Không nằm trong `system-arch.md` mục 2.2 (Ngoài phạm vi) | [ ] | |

## Thay đổi hợp đồng

| Loại (API, trường, sự kiện, mã lỗi, quyền) | Hiện tại | Sau thay đổi | Có làm vỡ bên khác? |
|---|---|---|---|

## Cấu trúc dự án (Project Structure)

### Tài liệu của tính năng (Documentation)

```text
.sdd/specs/feature-[tên]/
├── spec.md          # /speckit-specify
├── plan.md          # File này (/speckit-plan)
├── research.md      # Giai đoạn 0 (/speckit-plan)
├── data-model.md    # Giai đoạn 1 (/speckit-plan)
├── quickstart.md    # Giai đoạn 1 (/speckit-plan)
├── contracts/       # Giai đoạn 1 (/speckit-plan)
└── tasks.md         # /speckit-tasks, không do /speckit-plan tạo
```

### Mã nguồn (Source Code)

<!-- Bỏ phần không dùng, ghi đường dẫn file thật sẽ thêm hoặc sửa. -->

```text
src/main/java/com/dineaura/[module]/
src/test/java/com/dineaura/[module]/
admin-fe/src/features/[tính năng]/
admin-fe/tests/
customer-fe/src/
```

**Quyết định cấu trúc (Structure Decision)**: [Thư mục nào được dùng, vì sao]

## Theo dõi độ phức tạp (Complexity Tracking)

> **Chỉ điền khi có luật constitution bị vi phạm và cần giải thích**

| Vi phạm | Vì sao cần | Vì sao không chọn cách đơn giản hơn |
|---|---|---|
