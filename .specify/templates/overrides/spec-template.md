# Đặc tả tính năng (Feature Specification): [TÊN TÍNH NĂNG]

**Nhánh (Feature Branch)**: `feature/[tên]`

**Ngày tạo (Created)**: [NGÀY]

**Trạng thái (Status)**: DRAFT

**WF bị ảnh hưởng**: [WF1–WF5, người phụ trách]

**Mã luật liên quan**: [BRx-y giữ nguyên / bị đổi trong `.sdd/specs/<wf>/SPEC.md`]

**Yêu cầu gốc (Input)**: "$ARGUMENTS"

## Kịch bản người dùng và kiểm thử (User Scenarios & Testing) *(bắt buộc)*

<!--
  Xếp các câu chuyện người dùng theo độ quan trọng (P1 cao nhất).
  Mỗi câu chuyện phải làm, kiểm thử và demo được riêng, không cần câu chuyện khác.
-->

### Câu chuyện 1 (User Story 1) - [Tên ngắn] (Ưu tiên: P1)

[Kể lại hành trình bằng lời thường: ai, làm gì, để được gì]

**Vì sao ưu tiên mức này**: [Giá trị mang lại]

**Cách kiểm thử riêng (Independent Test)**: [Làm gì để thấy câu chuyện này chạy được]

**Tiêu chí nghiệm thu (Acceptance Scenarios)**:

1. **Given** [trạng thái ban đầu], **When** [hành động], **Then** [kết quả mong đợi]
2. **Given** [trạng thái ban đầu], **When** [hành động], **Then** [kết quả mong đợi]

---

### Câu chuyện 2 (User Story 2) - [Tên ngắn] (Ưu tiên: P2)

[Kể lại hành trình bằng lời thường]

**Vì sao ưu tiên mức này**: [Giá trị mang lại]

**Cách kiểm thử riêng (Independent Test)**: [Cách kiểm]

**Tiêu chí nghiệm thu (Acceptance Scenarios)**:

1. **Given** [trạng thái ban đầu], **When** [hành động], **Then** [kết quả mong đợi]

---

[Thêm câu chuyện khác nếu cần, mỗi câu chuyện một mức ưu tiên]

### Trường hợp biên (Edge Cases)

- Điều gì xảy ra khi [điều kiện biên]?
- Hệ thống xử lý thế nào khi [lỗi]?
- Người dùng thuộc nhà hàng hoặc chi nhánh khác truy cập thì sao? (mặc định 404)

## Yêu cầu (Requirements) *(bắt buộc)*

### Yêu cầu chức năng (Functional Requirements)

<!-- Viết theo EARS: [U] luôn đúng, [E] sự kiện, [S] trạng thái, [O] tuỳ chọn, [X] lỗi. Mỗi yêu cầu phải kiểm thử được. -->

- **FR-001 [U]**: THE hệ thống SHALL [hành vi]
- **FR-002 [E]**: WHEN [sự kiện], THE hệ thống SHALL [hành vi]
- **FR-003 [X]**: IF [lỗi], THEN THE hệ thống SHALL [phản ứng, mã lỗi]

*Đánh dấu chỗ chưa rõ như sau:*

- **FR-004 [U]**: THE hệ thống SHALL giữ dữ liệu trong [NEEDS CLARIFICATION: chưa nói giữ bao lâu]

### Vai trò và quyền

| Vai trò | Được làm |
|---|---|
| [OWNER / MANAGER / STAFF / KDS / ADMIN / Khách] | [Việc được làm, phạm vi chi nhánh] |

### Thực thể chính (Key Entities) *(nếu có dữ liệu)*

- **[Thực thể 1]**: [Là gì, thuộc tính chính, quan hệ]

## Tiêu chí thành công (Success Criteria) *(bắt buộc)*

### Kết quả đo được (Measurable Outcomes)

<!-- Có con số, không nói tới công nghệ. -->

- **SC-001**: [Ví dụ: Manager tạo xong phiếu nhập trong dưới 2 phút]
- **SC-002**: [Ví dụ: Thay đổi hiện ở màn liên quan trong dưới 2 giây, không cần F5]

## Ngoài phạm vi

- [Việc không làm và lý do]

## Giả định (Assumptions)

- [Giả định về người dùng, dữ liệu, phần có sẵn được dùng lại]
