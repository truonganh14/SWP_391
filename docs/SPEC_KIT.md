# Dùng GitHub Spec Kit trên Windows với Claude Code

Spec Kit **v1.5.1** đã được khởi tạo trong repo này. Thành viên mới chỉ cần làm bước 1 và 2 rồi sang phần "Làm một tính năng". Lý do và cách nối với `.sdd/`: [ADR-007](../.sdd/rfcs/ADR-007-spec-kit.md).

> Backend của dự án là **Java 17 + Spring Boot 3.3 + MongoDB**. Node.js chỉ dùng cho hai frontend React. Khi chạy `/speckit-plan`, đừng ghi backend là Node.js.

## Cài trên máy (mỗi người một lần)

**Bước 1. Cài công cụ nền.** Cần Git, Claude Code, uv và PowerShell 7.

```powershell
winget install --id=astral-sh.uv -e --source winget
```

```powershell
winget install --id Microsoft.PowerShell --source winget
```

**Bước 2. Mở terminal mới rồi cài Spec Kit**, đúng phiên bản của repo.

```powershell
uv tool install specify-cli --from git+https://github.com/github/spec-kit.git@v1.5.1
```

```powershell
uv tool update-shell
```

Mở lại terminal, kiểm tra:

```powershell
specify version
```

**Bước 3. Khởi tạo trong dự án có sẵn: đã làm, không chạy lại.** Ghi lại để biết:

```powershell
specify init --here --force --non-interactive --integration claude --script ps
```

Lệnh này thêm `.specify/` và `.claude/skills/speckit-*`. `--force` có thể ghi đè file trong `.specify/`, nên commit trước khi chạy ở dự án khác.

## Làm một tính năng

Các lệnh `/speckit-*` gõ trong **khung chat Claude Code** mở tại thư mục repo, không gõ trong terminal. Không thấy lệnh thì mở phiên Claude Code mới. Làm từng bước, đọc kết quả rồi mới sang bước sau.

| # | Gõ trong chat | Kết quả |
|---|---|---|
| 1 | Không cần gõ. Luật chung đã có ở [`constitution.md`](../.sdd/global/constitution.md), đọc trước khi làm | — |
| 2 | `/speckit-specify SPECIFY_FEATURE_DIRECTORY=.sdd/specs/feature-<tên> <mô tả: cần gì, cho ai, giữ nguyên gì>` | `spec.md` |
| 3 | `/speckit-clarify` | Hỏi lại chỗ chưa rõ, ghi câu trả lời vào spec |
| 4 | `/speckit-plan Theo kiến trúc có sẵn: Spring Boot, MongoDB, React` | `plan.md` và tài liệu thiết kế |
| 5 | `/speckit-checklist` | `checklists/…`: câu hỏi soát chất lượng spec, người đánh dấu |
| 6 | `/speckit-tasks` | `tasks.md` |
| 7 | `/speckit-analyze` | Báo chỗ lệch giữa spec, plan, tasks; không sửa file |
| 8 | `/speckit-implement` | Code và test |
| 9 | `/speckit-converge` | So code với spec, thêm task còn thiếu |

Ví dụ bước 2:

```text
/speckit-specify SPECIFY_FEATURE_DIRECTORY=.sdd/specs/feature-canh-bao-han-dung Manager xem danh sách nguyên liệu sắp hết hạn theo phiếu nhập của chi nhánh. Thuộc WF5. Giữ nguyên API phiếu nhập và phân quyền hiện có.
```

Trước bước 2, tạo nhánh `feature/<tên>` từ `main`. Sau bước 9, gộp luật mới (mã `BR`) vào `SPEC.md` của WF, cập nhật Truy vết và `CHANGELOG.md` trong cùng PR.

## Lưu ý

- Tài liệu sinh ra bằng tiếng Việt nhờ bộ mẫu ở `.specify/templates/overrides/`. Muốn đổi mẫu thì sửa ở đó, không sửa `.specify/templates/*.md` vì nâng cấp Spec Kit sẽ ghi đè. Tên mục tiếng Anh trong ngoặc phải giữ để các skill tìm đúng mục.
- Luật gốc ở [`.sdd/global/constitution.md`](../.sdd/global/constitution.md). Không dùng `/speckit-constitution` để đổi luật.
- `.specify/feature.json` ghi tính năng đang làm trên từng máy, không commit. Đổi nhánh không tự đổi tính năng; muốn làm tiếp tính năng khác thì nói rõ thư mục cho Claude.
- Sửa lỗi nhỏ thì không cần cả quy trình, chỉ cần theo `AGENTS.md`.
