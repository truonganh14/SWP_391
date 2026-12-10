# SPEC <Tên tính năng>

> Copy file này thành `.sdd/specs/<tên>/SPEC.md` rồi điền; các liên kết bên dưới đúng sau khi copy.

| Mục | Nội dung |
|---|---|
| Phiên bản | **0.1.0** |
| Trạng thái | **DRAFT** → AI soát (`.sdd/reviews/`) → **APPROVED** (gắn tag `spec/<tên>/v<x.y.z>`) |
| Phụ trách | <tên> |
| Mức độ | Sketch / Detailed / Formal (Formal cho phần đụng tiền, bảo mật) |
| Phần chung | [`system-arch.md`](../../global/system-arch.md), [`constitution.md`](../../global/constitution.md) |

## 1. Bối cảnh và mục tiêu

Vấn đề gì, cho ai, đo thành công bằng gì (con số).

## 2. Phạm vi

- **Trong phạm vi:** …
- **Ngoài phạm vi (và lý do):** …
- **Không được tự quyết (người hoặc AI):** …

## 3. Vai trò và quyền

| Vai trò | Được làm |
|---|---|

## 4. Dữ liệu

Collection, trường chính, bất biến (điều luôn đúng).

## 5. Yêu cầu (EARS)

Viết theo mẫu, mỗi yêu cầu một mã `BR<wf>-<số>`; ít nhất 30% là xử lý lỗi `[X]`.

- **BRx-1 [U]:** THE <hệ thống> SHALL <hành vi>.
- **BRx-2 [E]:** WHEN <sự kiện>, THE <hệ thống> SHALL <hành vi>.
- **BRx-3 [S]:** WHILE <trạng thái>, THE <hệ thống> SHALL <hành vi>.
- **BRx-4 [X]:** IF <lỗi>, THEN THE <hệ thống> SHALL <phản ứng>.

| Method | Đường dẫn | Quyền | Chức năng |
|---|---|---|---|

## 6. Yêu cầu phi chức năng

Có số đo: thời gian phản hồi, số người dùng đồng thời…

## 7. Tiêu chí nghiệm thu (Given–When–Then)

- **ACx-1** (BRx-1): **Given** …, **When** …, **Then** ….

## 8. Truy vết

| Yêu cầu | Test |
|---|---|

## 9. Xác nhận

| Vai trò | Người | Đồng ý (ký / ngày) |
|---|---|---|
| Phụ trách | | |
| Trưởng nhóm | | |
