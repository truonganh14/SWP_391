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
│   └── wf5-inventory/         Quản lý kho nguyên liệu (DRAFT, chưa code)
│       ├── SPEC.md            Yêu cầu EARS, nghiệm thu Given–When–Then, truy vết → test
│       ├── TASKS.md           Việc còn lại (hiện là các luật chưa có test)
│       └── CHANGELOG.md
├── rfcs/                      ADR (quyết định kiến trúc) và RFC xin ngoại lệ constitution
└── reviews/                   Kết quả AI soát spec: <tên>-review-<ngày>.md
```

## Quy trình cho một thay đổi

| Pha | Ai | Đầu vào → đầu ra |
|---|---|---|
| 0. Context | Người | Tìm hiểu bài toán → `CONTEXT.md` trong thư mục spec (khi tính năng mới) |
| 1. Spec | Người viết, AI soát | `SPEC.md` v0.x → AI review (`reviews/`) → `SPEC.md` **APPROVED**, gắn tag `spec/<tên>/v<x.y.z>` |
| 2. Plan | AI, người duyệt | `SPEC.md` → `PLAN.md`: thành phần, luồng dữ liệu, rủi ro, câu hỏi cho người |
| 3. Tasks | AI | `PLAN.md` → `TASKS.md`: task độc lập, tối đa 4 giờ mỗi task |
| 4. Code | AI + người | `TASKS.md` + `SPEC.md` → code và test, mỗi task một PR |
| 5. Kiểm | Người | Definition of Done 4 lớp (`system-arch.md` mục 14); cập nhật truy vết |

**Hiện trạng:** WF1–WF4 đã code xong trước khi có spec (WF3 gồm cả thanh toán, trước 2026-12-16 là WF5), nên spec được lập lại từ code (commit `282d662`) và chưa có `CONTEXT.md`, `PLAN.md` cho phần đã làm. Từ giờ, việc mới (kể cả các task trong `TASKS.md`) đi theo đủ quy trình trên; WF5 Quản lý kho là tính năng mới đầu tiên đi từ spec.

## Đặt tên

| Loại | Đường dẫn |
|---|---|
| Spec tính năng mới | `.sdd/specs/feature-<tên>/SPEC.md` |
| Spec sửa lỗi lớn | `.sdd/specs/fix-<số issue>/SPEC.md` |
| Phát sinh khi spec đã khoá | `SPEC_addendum.md` cạnh `SPEC.md` |
| AI soát spec | `.sdd/reviews/<tên>-review-<yyyy-mm-dd>.md` |
| Quyết định kiến trúc | `.sdd/rfcs/ADR-<số>-<tên>.md` |
| Xin ngoại lệ constitution | `.sdd/rfcs/RFC-<số>-<tên>.md`, cần trưởng nhóm duyệt |

## Duyệt và khoá spec

Spec ở trạng thái **DRAFT** cho tới khi người phụ trách WF và trưởng nhóm ký mục Xác nhận. Khi đủ chữ ký: đổi trạng thái thành **APPROVED**, gắn tag git, và không sửa trong sprint nữa (phát sinh ghi vào addendum).
