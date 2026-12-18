---

description: "Mẫu danh sách công việc để làm tính năng"
---

# Danh sách công việc (Tasks): [TÊN TÍNH NĂNG]

**Đầu vào (Input)**: Tài liệu thiết kế trong `.sdd/specs/feature-[tên]/`

**Cần có trước (Prerequisites)**: plan.md, spec.md (bắt buộc); research.md, data-model.md, contracts/ (nếu có)

**Kiểm thử (Tests)**: BẮT BUỘC có test cho mọi luật nghiệp vụ mới hoặc bị đổi (constitution ENG-01).

**Cách chia (Organization)**: Theo từng câu chuyện người dùng, để mỗi câu chuyện làm và kiểm thử riêng được. Mỗi việc tối đa 4 giờ.

## Định dạng (Format): `[ID] [P?] [Story] Mô tả`

- **[P]**: Làm song song được (khác file, không phụ thuộc nhau)
- **[Story]**: Thuộc câu chuyện nào (US1, US2, US3)
- Mô tả phải ghi đường dẫn file cụ thể

## Đường dẫn (Path Conventions)

- **Backend**: `src/main/java/com/dineaura/<module>/`, test ở `src/test/java/com/dineaura/<module>/`
- **admin-fe**: `admin-fe/src/features/<tính năng>/`, test ở `admin-fe/tests/`
- **customer-fe**: `customer-fe/src/`

<!--
  Các việc dưới đây chỉ là VÍ DỤ. /speckit-tasks PHẢI thay bằng việc thật lấy từ
  spec.md, plan.md, data-model.md và contracts/. Không giữ lại việc ví dụ.
-->

## Giai đoạn 1 (Phase 1): Chuẩn bị (Setup)

**Mục đích (Purpose)**: Chuẩn bị chung

- [ ] T001 Tạo nhánh `feature/[tên]` từ `main`
- [ ] T002 [P] Tạo thư mục và file khung theo plan.md

---

## Giai đoạn 2 (Phase 2): Nền tảng (Foundational)

**Mục đích (Purpose)**: Phần mọi câu chuyện đều cần

**⚠️ QUAN TRỌNG**: Xong giai đoạn này mới bắt đầu các câu chuyện

- [ ] T003 Tạo model và repository trong src/main/java/com/dineaura/[module]/[Entity].java
- [ ] T004 [P] Khai báo quyền trang trong admin-fe/src/app/roleAccess.ts

**Điểm kiểm (Checkpoint)**: Nền tảng sẵn sàng

---

## Giai đoạn 3 (Phase 3): Câu chuyện 1 (User Story 1) - [Tên] (Ưu tiên: P1) 🎯 MVP

**Mục tiêu (Goal)**: [Câu chuyện này mang lại gì]

**Cách kiểm thử riêng (Independent Test)**: [Cách kiểm]

### Kiểm thử cho câu chuyện 1 (Tests) ⚠️

> **Viết test TRƯỚC, chạy thấy RỚT rồi mới viết code**

- [ ] T005 [P] [US1] Test luật [FR-001] trong src/test/java/com/dineaura/[module]/[Name]ServiceTest.java
- [ ] T006 [P] [US1] Test quyền và cách ly nhà hàng trong src/test/java/com/dineaura/[module]/[Name]IntegrationTest.java

### Thực hiện câu chuyện 1 (Implementation)

- [ ] T007 [US1] Viết service trong src/main/java/com/dineaura/[module]/[Name]Service.java
- [ ] T008 [US1] Viết controller có `@PreAuthorize` trong src/main/java/com/dineaura/[module]/[Name]Controller.java
- [ ] T009 [US1] Làm màn hình trong admin-fe/src/features/[tính năng]/[Name]Page.tsx

**Điểm kiểm (Checkpoint)**: Câu chuyện 1 chạy và kiểm thử riêng được

---

[Mỗi câu chuyện tiếp theo là một giai đoạn theo cùng mẫu, xếp theo P2, P3…]

---

## Giai đoạn N (Phase N): Hoàn thiện (Polish & Cross-Cutting Concerns)

**Mục đích (Purpose)**: Việc chung cho mọi câu chuyện

- [ ] TXXX Gộp luật mới thành mã `BR` trong .sdd/specs/[wf]/SPEC.md, cập nhật Truy vết và CHANGELOG.md
- [ ] TXXX [P] Cập nhật .sdd/global/system-arch.md nếu đổi quyền, dữ liệu, sự kiện hoặc mã lỗi
- [ ] TXXX Chạy toàn bộ test, build, lint; ghi số qua/rớt thật
- [ ] TXXX Chạy tay các tiêu chí nghiệm thu theo quickstart.md

---

## Phụ thuộc và thứ tự (Dependencies & Execution Order)

- **Chuẩn bị**: làm ngay được
- **Nền tảng**: sau Chuẩn bị, chặn mọi câu chuyện
- **Các câu chuyện**: sau Nền tảng; làm song song nếu đủ người, hoặc lần lượt P1 → P2 → P3
- **Hoàn thiện**: sau các câu chuyện cần giao
- Trong một câu chuyện: test → model → service → controller → giao diện

## Cơ hội làm song song (Parallel Opportunities)

- [Liệt kê các nhóm việc [P] làm cùng lúc được]

## Chiến lược thực hiện (Implementation Strategy)

1. Xong Chuẩn bị và Nền tảng
2. Xong câu chuyện 1, **DỪNG và KIỂM**, demo được thì mới làm tiếp
3. Thêm từng câu chuyện, không làm hỏng câu chuyện trước

## Ghi chú (Notes)

- Commit sau mỗi việc hoặc nhóm việc liên quan, khi người dùng đồng ý
- Tránh: việc mơ hồ, hai việc song song sửa cùng file, câu chuyện phụ thuộc chéo
