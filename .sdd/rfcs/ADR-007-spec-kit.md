# ADR-007: Dùng GitHub Spec Kit trên nền `.sdd/`

| Mục | Nội dung |
|---|---|
| Trạng thái | Triển khai theo yêu cầu ngày 2026-12-18 |
| Phạm vi | Quy trình làm tính năng mới, mọi WF |

## Bối cảnh

Dự án đã có spec, constitution và truy vết trong `.sdd/`. Nhóm muốn dùng GitHub Spec Kit (v1.5.1) với Claude Code. Mặc định Spec Kit đọc luật ở `.specify/memory/constitution.md` và tạo spec ở `specs/`, dễ thành hai nguồn sự thật.

## Quyết định

- `.sdd/` vẫn là nguồn sự thật. Spec Kit là công cụ tạo và kiểm tài liệu.
- `.specify/memory/constitution.md` chỉ trỏ về `.sdd/global/constitution.md` và tóm tắt theo mã luật.
- Tính năng mới nằm ở `.sdd/specs/feature-<tên>/` với tên file của Spec Kit (`spec.md`, `plan.md`, `tasks.md`). Làm xong thì gộp luật vào `SPEC.md` của WF.
- Spec của WF1–WF5 giữ nguyên dạng EARS, không chuyển sang mẫu Spec Kit.
- Mẫu tiếng Việt đặt ở `.specify/templates/overrides/`; hướng dẫn của skill giữ tiếng Anh để nâng cấp không xung đột.
- Commit `.specify/` và `.claude/skills/speckit-*` để cả nhóm dùng cùng phiên bản.

## Phương án đã loại

- Chuyển toàn bộ `.sdd/specs` sang `specs/NNN-…`: mất mã `BR`, truy vết và liên kết đang dùng.
- Để Spec Kit tạo `specs/` riêng: hai nơi chứa spec, dễ lệch nhau.

## Hệ quả

Phải truyền `SPECIFY_FEATURE_DIRECTORY` khi chạy `/speckit-specify`. Đổi constitution gốc thì phải cập nhật tóm tắt. Trên Windows cần PowerShell 7.
