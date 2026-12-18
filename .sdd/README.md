# `.sdd/`: tài liệu Spec-Driven Development của DineAura

Thư mục này giữ mọi tài liệu SDD, theo cấu trúc của playbook SDD + ADD (LinhNDM, chương 6 mục 6.4 và chương 7). Tài liệu tham khảo chi tiết từng API, từng màn hình vẫn nằm ở `docs/`.

```text
AGENTS.md                      Quy tắc chung cho mọi AI agent (nguồn sự thật)
CLAUDE.md                      Bối cảnh dự án cho Claude Code (tự nạp ở gốc repo)
.sdd/
├── README.md                  File này
├── global/                    Lớp 1: dùng chung mọi WF
│   ├── constitution.md        Luật bất biến (bảo mật, dữ liệu, kiến trúc, quy trình)
│   ├── system-arch.md         Bối cảnh, phạm vi, vai trò, quy ước API, phân quyền, dữ liệu,
│   │                          realtime, máy trạng thái, phi chức năng, Definition of Done
│   └── CHANGELOG.md
├── specs/                     Lớp 2: mỗi WF một thư mục
│   ├── _template.md           Mẫu spec cho tính năng mới
│   ├── wf1-auth/              Tài khoản, phân quyền, quản trị
│   ├── wf2-restaurant/        Nhà hàng, chi nhánh, nhân sự, bàn
│   ├── wf3-menu-payment/      Thực đơn, báo cáo món, thanh toán, doanh thu
│   ├── wf4-ordering/          Gọi món, bếp
│   └── wf5-inventory/         Quản lý kho nguyên liệu (DRAFT, đã có code)
│       ├── SPEC.md            Yêu cầu EARS, Clarifications, nghiệm thu Given–When–Then, truy vết → test
│       ├── PLAN.md            Thiết kế, quyết định kỹ thuật, kiểm tra constitution, rủi ro
│       ├── checklists/        Câu hỏi soát chất lượng spec, người phụ trách đánh dấu
│       ├── TASKS.md           Việc đã làm, việc cần người, phần Convergence
│       └── CHANGELOG.md
├── rfcs/                      ADR (quyết định kiến trúc) và RFC xin ngoại lệ constitution
└── reviews/                   Kết quả AI soát spec: <tên>-review-<ngày>.md
```

## Nguyên tắc: spec có trước, code theo spec

1. **Chưa có yêu cầu trong spec thì chưa code.** Viết hoặc sửa mã `BR` và tiêu chí `AC` trước, được người phụ trách WF đồng ý rồi mới viết code.
2. **Code khác spec thì sửa code.** Chỉ sửa spec khi yêu cầu thật sự đổi, và người phụ trách WF đồng ý trước.
3. **Trong một PR:** commit spec đứng trước, rồi tới test, rồi tới code. Mô tả PR ghi mã `BR` đã làm.
4. **Ngoại lệ:** sửa lỗi gấp được code trước, cập nhật spec trong 24 giờ (`system-arch.md` mục 15).

## Quy trình cho một thay đổi

| Pha | Ai | Đầu vào → đầu ra |
|---|---|---|
| 0. Context | Người | Tìm hiểu bài toán → `CONTEXT.md` trong thư mục spec (khi tính năng mới) |
| 1. Spec | Người viết, AI soát | `SPEC.md` v0.x → AI review (`reviews/`) → `SPEC.md` **APPROVED**, gắn tag `spec/<tên>/v<x.y.z>` |
| 2. Plan | AI, người duyệt | `SPEC.md` → `PLAN.md`: thành phần, luồng dữ liệu, rủi ro, câu hỏi cho người |
| 3. Tasks | AI | `PLAN.md` → `TASKS.md`: task độc lập, tối đa 4 giờ mỗi task |
| 4. Code | AI + người | `TASKS.md` + `SPEC.md` → code và test, mỗi task một PR |
| 5. Kiểm | Người | Definition of Done 4 lớp (`system-arch.md` mục 14); cập nhật truy vết |

**Spec đã dẫn code tới đâu:**

| Giai đoạn | Cách làm |
|---|---|
| Từ 2026-12-05 | Dựng phần nền của WF1–WF4 |
| 2026-12-10 | Chốt constitution, hợp đồng chung và spec của từng WF (bản nền, lập từ phần đã có ở commit `282d662`; chưa có `CONTEXT.md`, `PLAN.md`) |
| Sau 2026-12-10 | Tính năng mới thêm yêu cầu vào spec, thường trong cùng PR với code, ví dụ nhập phòng bàn từ Excel, định mức suất bán |
| 2026-12-16 | WF5 Quản lý kho: spec được commit trước (`b6d4221`), code commit sau (`b89fb7a`, 2026-12-17); chờ nghiệm thu |
| 2026-12-18 | Làm đủ 9 bước Spec Kit cho cả 5 WF trên phần code đã có (bảng dưới) |
| Từ nay | Mọi việc mới theo nguyên tắc ở trên, kể cả các task trong `TASKS.md` |

## 9 bước Spec Kit của 5 WF

Làm ngày 2026-12-18, khi phần lớn code đã có. `PLAN.md` ghi lại thiết kế đang chạy, không phải kế hoạch viết trước khi code. Bản để trình bày: [`docs/9-buoc-spec-kit/`](../docs/9-buoc-spec-kit/README.md).

| # | Bước | Kết quả | Tình trạng |
|---|---|---|---|
| 1 | Constitution | [`global/constitution.md`](global/constitution.md) | Có từ 2026-12-10, đã soát lại, không đổi luật |
| 2 | Specify | `SPEC.md` mục Yêu cầu, Tiêu chí nghiệm thu | Đủ 5 WF, còn DRAFT |
| 3 | Clarify | `SPEC.md` mục Clarifications | Đã ghi; câu "Còn mở" chờ người phụ trách |
| 4 | Plan | `PLAN.md` | Đủ 5 WF |
| 5 | Checklist | `checklists/chat-luong-spec.md` | Đã tạo, người phụ trách chưa đánh dấu |
| 6 | Tasks | `TASKS.md` | Đủ 5 WF |
| 7 | Analyze | [`reviews/`](reviews/README.md) | Đủ 5 báo cáo |
| 8 | Implement | Code và test | Test tự động qua hết; phần chạy tay còn lại |
| 9 | Converge | `TASKS.md` phần Convergence | Còn 12 việc mở |

**GitHub Spec Kit:** các pha 1–4 chạy bằng `/speckit-specify`, `/speckit-plan`, `/speckit-tasks`, `/speckit-implement` trong Claude Code. `.sdd/` vẫn là nguồn sự thật ([ADR-007](rfcs/ADR-007-spec-kit.md)). Mẫu `_template.md` dùng khi viết tay.

## Đặt tên

| Loại | Đường dẫn |
|---|---|
| Spec tính năng mới | `.sdd/specs/feature-<tên>/spec.md`, `plan.md`, `tasks.md` (Spec Kit tạo, xem [`docs/SPEC_KIT.md`](../docs/SPEC_KIT.md)) |
| Spec sửa lỗi lớn | `.sdd/specs/fix-<số issue>/SPEC.md` |
| Phát sinh khi spec đã khoá | `SPEC_addendum.md` cạnh `SPEC.md` |
| AI soát spec | `.sdd/reviews/<tên>-review-<yyyy-mm-dd>.md` |
| Quyết định kiến trúc | `.sdd/rfcs/ADR-<số>-<tên>.md` |
| Xin ngoại lệ constitution | `.sdd/rfcs/RFC-<số>-<tên>.md`, cần trưởng nhóm duyệt |

## Duyệt và khoá spec

Spec ở trạng thái **DRAFT** cho tới khi người phụ trách WF và trưởng nhóm ký mục Xác nhận. Khi đủ chữ ký: đổi trạng thái thành **APPROVED**, gắn tag git, và không sửa trong sprint nữa (phát sinh ghi vào addendum).
