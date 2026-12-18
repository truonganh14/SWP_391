# Bước 3. Clarify: làm rõ chỗ mơ hồ

**Để làm gì:** Hỏi lại những chỗ spec chưa nói rõ và ghi câu trả lời vào spec.

**Lời nói mẫu:**

> "Ví dụ spec ghi không được trùng tên. Nhóm em phải hỏi lại: Sân và Sàn có trùng không? Câu nào chưa ai quyết thì ghi là còn mở và ghi tên người quyết."

## Một ví dụ: vì sao phải hỏi

Spec ghi "không cho trùng tên khu vực". Vậy **"Sân"** và **"Sàn"** có trùng không?

- Nếu bỏ dấu thì cả hai thành "san", nhập Excel sẽ báo trùng.
- Trả lời trong spec: chỉ bỏ qua chữ hoa, chữ thường. "Sân" và "Sàn" là **hai tên khác nhau**.
- Bộ nhập Excel trước đây bỏ dấu, nên đã sửa code ở [`roomExcelImport.ts`](../../admin-fe/src/features/tables/roomExcelImport.ts).

## WF1 Tài khoản

**Đã rõ:**

| Câu hỏi | Trả lời |
|---|---|
| Gói hết hạn thì ai còn thu tiền được? | STAFF. API `/api/payments/**` là API quản lý nên OWNER và MANAGER nhận 409 `SUBSCRIPTION_EXPIRED`; STAFF và KDS vẫn phục vụ khách (BR1-20, `PlanGuardInterceptor`). |
| Nhà hàng chưa có mốc hết hạn gói thì sao? | Interceptor không chặn. Việc cần gói, như tạo chi nhánh, bị chặn riêng ở service (BR2-2). |

**Còn mở:**

| Câu hỏi | Hiện tại | Chọn thế nào thì làm gì | Người quyết |
|---|---|---|---|
| Ai phụ trách WF1? | Chưa có tên người ký spec | Điền tên một thành viên | Trưởng nhóm |
| Giữ hay bỏ `@RequirePlan`? | Có code chặn theo quyền gói nhưng chưa API nào dùng | Giữ thì gắn vào API; bỏ thì xoá code thừa | Phụ trách WF1 |

Bản gốc: [SPEC.md](../../.sdd/specs/wf1-auth/SPEC.md), mục Clarifications

## WF2 Nhà hàng, bàn

**Đã rõ:**

| Câu hỏi | Trả lời |
|---|---|
| "Trùng tên" có bỏ dấu tiếng Việt không? | Không. Chỉ bỏ qua hoa/thường và khoảng trắng hai đầu: "Sân" và "Sàn" là hai tên (BR2-17, BR2-19). Bộ nhập file từng bỏ dấu, đã sửa theo spec. |
| Khách quét QR rồi bỏ đi thì bàn thế nào? | Bàn ở `UNAVAILABLE` tới khi nhân viên nhả bàn (BR2-7). Spec không yêu cầu tự nhả. |
| File nhập lớn nhất bao nhiêu? | Spec chưa ghi. Code đang chặn ở 5 MB. |

**Còn mở:**

| Câu hỏi | Hiện tại | Chọn thế nào thì làm gì | Người quyết |
|---|---|---|---|
| Quét QR thì chỉ giữ bàn? | Đang làm: quét là `UNAVAILABLE`, có đơn mới `OCCUPIED` | Đồng ý thì ký; không thì sửa BR2-10 rồi sửa code | Đức |
| Có tự nhả bàn khi khách bỏ đi không? | Bàn bị giữ tới khi nhân viên nhả | Có thì cần thêm luật, ví dụ sau 15 phút; không thì giữ nguyên | Đức, Trường Anh |
| Chốt giới hạn file 5 MB? | Code chặn 5 MB, spec chưa ghi | Ghi thêm vào BR2-13 | Đức |

Bản gốc: [SPEC.md](../../.sdd/specs/wf2-restaurant/SPEC.md), mục Clarifications

## WF3 Thực đơn, thanh toán

**Đã rõ:**

| Câu hỏi | Trả lời |
|---|---|
| Món hết và món hết suất khác nhau thế nào với khách? | Món báo hết vẫn hiện nhưng không đặt được (BR3-7). Món hết suất theo định mức thì ẩn khỏi menu (BR3-16). |
| Kho tự báo hết món có ghi nhật ký không? | Có, dùng chung hành động `MENU_ITEM_SOLD_OUT_UPDATED`. Người thực hiện là người bấm thao tác làm tồn kho đổi. |

**Còn mở:**

| Câu hỏi | Hiện tại | Chọn thế nào thì làm gì | Người quyết |
|---|---|---|---|
| Đổi định mức suất có ghi nhật ký không? | Đổi giá có ghi, đổi định mức thì không | Có thì thêm vào BR3-14 rồi sửa code | Tùng |
| Giá món bắt buộc số nguyên? | Trường giá là `Double`, lưu được 45.000,5đ | Có thì chặn khi lưu và kiểm dữ liệu cũ | Tùng |

Bản gốc: [SPEC.md](../../.sdd/specs/wf3-menu-payment/SPEC.md), mục Clarifications

## WF4 Gọi món, bếp

**Đã rõ:**

| Câu hỏi | Trả lời |
|---|---|
| Phòng của bàn đang tắt thì khách vào được không? | Không, trả 409 `ROOM_INACTIVE`. BR4-2 mới nhắc bàn, chi nhánh, nhà hàng; phòng tắt làm bàn thành `DISABLED` theo system-arch 10.2. |
| Khi nào trả `NOT_ALLOW_UPDATE`, khi nào trả `ORDER_PAID` (BR4-11)? | Khách nhận `NOT_ALLOW_UPDATE`, nhân viên nhận `ORDER_PAID`. |
| Khách gọi nhân viên thất bại có bị tính lượt 60 giây không? | Không, lượt được hoàn lại (BR4-15). |

**Còn mở:**

| Câu hỏi | Hiện tại | Chọn thế nào thì làm gì | Người quyết |
|---|---|---|---|
| Giỏ bị sửa cùng lúc: báo lỗi ngay hay tự thử lại? | Code thử lại tới 5 lần, rồi mới trả `CART_CONFLICT` | Giữ thì sửa câu chữ BR4-5; không thì bỏ phần thử lại | Trường Anh |
| Ghi thêm "phòng tắt" vào BR4-2? | Code đã chặn bằng `ROOM_INACTIVE`, spec chưa ghi | Thêm một cụm từ vào BR4-2 | Trường Anh |

Bản gốc: [SPEC.md](../../.sdd/specs/wf4-ordering/SPEC.md), mục Clarifications

## WF5 Kho

**Đã rõ:**

| Câu hỏi | Trả lời |
|---|---|
| Kiểm kê lệch đúng 5% thì có cần duyệt không? | Không, chỉ khi **vượt** 5% (BR5-20). |
| Tồn đang âm mà nhập hàng thì giá vốn tính sao? | Coi lượng cũ bằng 0, giá vốn lấy theo lần nhập đó (`StockRules.average`). |
| Phiếu chuyển bị huỷ thì ghi sổ thế nào? | Cộng đủ lại cho nơi gửi bằng `TRANSFER_IN` (SPEC mục 5, quy ước triển khai). |

**Còn mở:**

| Câu hỏi | Hiện tại | Chọn thế nào thì làm gì | Người quyết |
|---|---|---|---|
| Báo cáo theo múi giờ nào? | BR5-24 ghi múi giờ nhà hàng, code tính giờ Việt Nam | Chỉ bán ở Việt Nam thì sửa câu chữ; không thì sửa code | Linh |
| Lỗi xung đột trả 400 hay 409? | Kho trả 400, quy ước chung là 409 | Chọn 409 thì sửa cả màn kho | Linh |
| Giữ BR5-18 không? | Luật tính món huỷ sau khi nấu, nhưng WF4 không cho huỷ món đã nấu | Bỏ luật, hoặc mở quyền huỷ | Linh, Trường Anh |

Bản gốc: [SPEC.md](../../.sdd/specs/wf5-inventory/SPEC.md), mục Clarifications

---

[← Bước 2](2-specify.md) | [Mục lục](README.md) | [Bước 4 →](4-plan.md)
