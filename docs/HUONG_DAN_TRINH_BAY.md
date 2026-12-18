# Hướng dẫn trình bày dự án theo spec

Bài nói khoảng 20 phút, bắt đầu từ constitution. Mỗi phần có: file cần mở, chỗ cần chỉ và lời nói mẫu.

**Ý chính của cả bài:** luật chung → hợp đồng chung → yêu cầu từng phần → test → code → chạy thật. Hội đồng thấy được một luật đi từ giấy tới sản phẩm.

## Chuẩn bị trước khi nói

- Mở sẵn 5 tab theo thứ tự: [`constitution.md`](../.sdd/global/constitution.md), [`system-arch.md`](../.sdd/global/system-arch.md), [`SPEC.md` của WF4](../.sdd/specs/wf4-ordering/SPEC.md), [`OrderItemStatus.java`](../src/main/java/com/dineaura/order/OrderItemStatus.java), [`OrderRulesTest.java`](../src/test/java/com/dineaura/order/OrderRulesTest.java).
- Trong VS Code bấm `Ctrl+Shift+V` để xem file `.md` dạng đã trình bày, không chiếu ký hiệu thô.
- Chạy sẵn backend, hai frontend và link QR. Chạy thử hết kịch bản demo ít nhất một lần.
- Không mở file `.env`, biến môi trường hay cửa sổ có mật khẩu khi đang chiếu.

## Thứ tự và thời gian

| # | Phần | File | Phút |
|---|---|---|---|
| 1 | Mở đầu: bài toán | `system-arch.md` mục 1 | 1 |
| 2 | Constitution: luật bất biến | `constitution.md` | 3 |
| 3 | Hợp đồng chung | `system-arch.md` mục 2, 4, 7, 10 | 3 |
| 4 | Spec từng WF | 5 file `SPEC.md` | 5 |
| 5 | Một luật đi từ spec tới code | WF4 | 2 |
| 6 | Demo | Ứng dụng | 5 |
| 7 | Kết quả kiểm thử và hạn chế | `system-arch.md` mục 14 | 1 |

## 1. Mở đầu (1 phút)

> "Nhà hàng nhiều chi nhánh gọi món bằng giấy thì dễ sai, bếp nhận chậm, chủ không có số liệu. DineAura cho khách quét QR tại bàn để tự gọi món; nhân viên, bếp và thu ngân nhận thông tin ngay. Nhóm em quản lý dự án bằng đặc tả, nên em xin trình bày từ bộ luật chung của dự án."

## 2. Constitution: luật bất biến (3 phút)

**Constitution là gì:** bộ luật đứng trên mọi spec và code. Spec hay code mâu thuẫn với nó thì nó thắng.

> "Đây là file đầu tiên nhóm em dùng để thống nhất. Năm người cùng code và có dùng AI, nên cần một bộ luật ai cũng phải theo. Luật chia ba lớp theo mức nghiêm trọng."

**Chỉ vào ba lớp:**

| Lớp | Nghĩa | Vi phạm thì sao | Ví dụ để nói |
|---|---|---|---|
| 1. Luật cứng | Bảo mật, dữ liệu, tiền | Không được merge | SEC-04, PAY-01 |
| 2. Ràng buộc kiến trúc | Cách tổ chức code | Trưởng nhóm phải duyệt | ARCH-01, ARCH-04 |
| 3. Tiêu chuẩn kỹ thuật | Thói quen làm việc | Ghi lý do trong PR | ENG-01, ENG-02 |

**Chỉ đọc kỹ ba luật, không đọc cả bảng:**

1. **SEC-04, cách ly nhà hàng.** "Nhiều nhà hàng dùng chung một cơ sở dữ liệu. Backend lấy nhà hàng của người dùng từ DB, không tin mã mà trình duyệt gửi lên. Nhờ vậy chủ nhà hàng A không xem được đơn của nhà hàng B."
2. **DATA-02, ảnh chụp giá.** "Giá, tên và thuế được chụp lại lúc khách đặt. Chủ đổi giá sau đó thì hoá đơn cũ không đổi."
3. **PAY-01, trả tiền một lần.** "Mỗi phiên bàn chỉ có tối đa một thanh toán thành công, dù bấm hai lần."

**Chỉ thêm cột "Cách kiểm" và mục 4:** "Luật cứng có ghi cách kiểm, bằng test hoặc người soát. Mục 4 quy định AI được làm gì và việc gì phải hỏi người."

**Nói luôn cách làm việc** (mở [`.sdd/README.md`](../.sdd/README.md), mục Nguyên tắc):

> "Nhóm em làm theo nguyên tắc spec có trước, code theo spec. Viết yêu cầu và tiêu chí nghiệm thu, người phụ trách đồng ý, rồi mới viết test và code. Code khác spec thì sửa code."

**Câu chuyển:** "Từ bộ luật này, nhóm viết hợp đồng chung cho năm phần."

## 3. Hợp đồng chung (3 phút)

Mở `system-arch.md`, chỉ bốn chỗ:

| Mục | Nói gì |
|---|---|
| 2. Phạm vi | "Có 5 workflow, mỗi phần giao một người. Bảng Ngoài phạm vi ghi rõ việc nhóm không làm và lý do." |
| 4 và 7. Vai trò, phân quyền | "Có Admin, Owner, Manager, Staff, KDS và khách. Backend kiểm quyền ở mọi API quản lý, giao diện ẩn nút chỉ để dễ dùng." |
| 10.1. Trạng thái món | "Món đi đúng thứ tự: chờ duyệt, đã duyệt, đang nấu, nấu xong, đã mang ra. Chỉ huỷ được khi chưa nấu." |
| 10.2. Trạng thái bàn | "Quét QR thì bàn được giữ. Có đơn đầu tiên thì bàn mới thành có khách." |

**Cách đọc một yêu cầu**, giải thích trước khi sang spec:

| Từ khoá | Nghĩa |
|---|---|
| `SHALL` / `SHALL NOT` | Phải / không được |
| `WHEN` | Khi có sự kiện |
| `WHILE` | Trong suốt lúc |
| `WHERE` | Nếu tính năng được bật |
| `IF … THEN` | Nếu có lỗi … thì |
| `Given` / `When` / `Then` | Cho trước / khi làm / thì kết quả |

> "Nhóm em giữ các từ khoá này bằng tiếng Anh vì đó là chuẩn EARS và Given–When–Then. Phần nội dung viết bằng tiếng Việt."

## 4. Spec từng WF (5 phút, mỗi phần 1 phút)

Mỗi người nói phần mình theo bốn câu: **phần này giải quyết gì → một luật quan trọng → lỗi nào được chặn → kiểm bằng gì**. Không đọc bảng API.

| WF | Người nói | Một câu tóm tắt | Luật nên nêu |
|---|---|---|---|
| [WF1 Tài khoản](../.sdd/specs/wf1-auth/SPEC.md) | (nhóm điền) | Đăng ký bằng OTP, đăng nhập, phân quyền, quản trị gói | BR1-8: sai mật khẩu 5 lần thì khoá tạm 15 phút |
| [WF2 Nhà hàng, bàn](../.sdd/specs/wf2-restaurant/SPEC.md) | Đức | Chi nhánh, nhân sự, phòng bàn, QR, trạng thái bàn | BR2-10: hai khách quét cùng lúc chỉ mở một phiên |
| [WF3 Thực đơn, thanh toán](../.sdd/specs/wf3-menu-payment/SPEC.md) | Tùng | Thực đơn theo chi nhánh, thu tiền, doanh thu | BR3-21: đã trả rồi thì không tạo thanh toán thứ hai |
| [WF4 Gọi món, bếp](../.sdd/specs/wf4-ordering/SPEC.md) | Trường Anh | Giỏ chung, đặt món, duyệt, bếp | BR4-7: không cho nhảy cóc trạng thái |
| [WF5 Kho](../.sdd/specs/wf5-inventory/SPEC.md) | Linh | Nhập kho, tự trừ khi nấu, tự báo hết món | BR5-10: mỗi món chỉ trừ kho một lần |

**Nối các phần bằng một câu chuyện:** Owner mở tài khoản (WF1) → tạo chi nhánh và bàn (WF2) → tạo món (WF3) → khách gọi món, bếp nấu (WF4) → kho tự trừ (WF5) → khách trả tiền, chủ xem doanh thu (WF3).

## 5. Một luật đi từ spec tới code (2 phút)

Đây là phần chứng minh spec được dùng thật. Mở lần lượt và chỉ vào từng chỗ:

| Bước | Mở | Chỉ vào |
|---|---|---|
| 1. Constitution | `constitution.md` | **ARCH-04**: luật trạng thái món chỉ viết ở một nơi |
| 2. Yêu cầu | `SPEC.md` WF4 mục 1 | **BR4-6, BR4-7**: mỗi lần một bước, không nhảy cóc |
| 3. Nghiệm thu | `SPEC.md` WF4 mục 2 | **AC4-2**: món đã duyệt mà đặt thẳng "nấu xong" thì bị từ chối |
| 4. Truy vết | `SPEC.md` WF4 mục 3 | Dòng BR4-6, BR4-7 ghi tên test |
| 5. Test | `OrderRulesTest.java` | `itemCannotSkipStepsOrGoBack` |
| 6. Code | `OrderItemStatus.java` | Hàm `canMove` |

Có thể chạy test ngay tại chỗ (không cần MongoDB):

```powershell
.\mvnw.cmd test "-Dtest=OrderRulesTest"
```

> "Luật BR4-7 có tiêu chí nghiệm thu, có test tự động và có đúng một hàm thực hiện. Muốn đổi luật, nhóm sửa spec trước rồi mới sửa code."

## 6. Demo (5 phút)

Làm theo bảng **AC-DEMO** ở `system-arch.md` mục 12. Bản rút gọn:

1. Hai điện thoại quét QR cùng bàn, thêm món: giỏ đồng bộ hai máy.
2. Đặt đơn: màn nhân viên hiện đơn, bàn chuyển sang có khách.
3. Nhân viên duyệt: màn bếp có món và chuông.
4. Bếp bấm Bắt đầu nấu. Khách thử sửa món: bị từ chối. Nói "đây là luật BR4-9".
5. Bếp bấm Nấu xong, nhân viên mang ra, thu tiền: bàn trống lại, chủ xem doanh thu.

Tạo sẵn nhà hàng, món, nhân viên và tài khoản ngân hàng để không mất thời gian. Quay sẵn một video phòng khi mất mạng.

## 7. Kết quả và hạn chế (1 phút)

Đo ngày 2026-12-18 trên nhánh `docs/spec-kit`. **Chạy lại trước hôm bảo vệ và thay số mới.**

| Phần | Kết quả |
|---|---|
| Backend | 327/327 test qua |
| admin-fe | 124/124 test qua |

> "Khi so code với spec, nhóm em tìm ra lỗi thật: hai khách quét QR cùng lúc có thể mở hai phiên bàn. Nhóm viết test thấy rớt, sửa code theo spec rồi test qua. Những điểm chưa chốt được ghi rõ ở phần Convergence, nhóm em không giấu."

## Câu hỏi hội đồng hay hỏi

| Câu hỏi | Trả lời ngắn |
|---|---|
| Spec viết trước hay sau code? | "Nhóm làm theo hướng spec có trước. Phần nền của WF1 đến WF4 được dựng sớm, ngày 10/12 nhóm chốt spec cho phần đó. Từ đó tính năng mới được ghi vào spec cùng lúc với code. Rõ nhất là WF5 Kho: spec commit ngày 16/12, code commit ngày 17/12." |
| Làm sao biết code đúng spec? | "Mỗi spec có mục Truy vết nối từng yêu cầu với test. Chỗ chưa có test được ghi rõ." |
| Constitution khác spec thế nào? | "Constitution là luật chung, hiếm khi đổi. Spec là yêu cầu của từng phần, đổi theo tính năng." |
| Ai được sửa constitution? | "Phải mở PR riêng, trưởng nhóm và ít nhất một người phụ trách WF khác đồng ý." |
| Vì sao trạng thái còn là DRAFT? | "Các bên chưa ký mục Xác nhận. Đủ chữ ký mới chuyển thành APPROVED." |
| AI làm phần nào? | "AI hỗ trợ viết code, test và tài liệu theo luật ở mục 4 của constitution. Người quyết định, soát và chịu trách nhiệm." |
| Hai máy quét cùng một QR thì sao? | "Vào chung một phiên bàn và chung giỏ hàng." |
| Vì sao truy cập sai nhà hàng trả 404? | "Để không lộ là dữ liệu đó có tồn tại." |
| Vì sao dùng hai kênh realtime? | "Socket.IO cho đơn hàng, STOMP cho trạng thái bàn. Quyết định ghi ở ADR-001." |

## Nếu được hỏi về 9 bước Spec Kit

Mở bảng "9 bước Spec Kit của 5 WF" ở [`.sdd/README.md`](../.sdd/README.md), rồi lấy WF4 làm ví dụ:

| Bước | Mở file | Chỉ vào |
|---|---|---|
| 1. Constitution | [`constitution.md`](../.sdd/global/constitution.md) | Ba lớp luật |
| 2. Specify | [`SPEC.md`](../.sdd/specs/wf4-ordering/SPEC.md) | Mục Yêu cầu, BR4-1 |
| 3. Clarify | `SPEC.md` | Mục Clarifications: câu hỏi, câu trả lời, câu còn mở |
| 4. Plan | [`PLAN.md`](../.sdd/specs/wf4-ordering/PLAN.md) | Quyết định kỹ thuật, kiểm tra constitution |
| 5. Checklist | [`chat-luong-spec.md`](../.sdd/specs/wf4-ordering/checklists/chat-luong-spec.md) | Câu hỏi soát câu chữ của spec |
| 6. Tasks | [`TASKS.md`](../.sdd/specs/wf4-ordering/TASKS.md) | Việc đã làm và file tương ứng |
| 7. Analyze | [Báo cáo soát](../.sdd/reviews/wf4-ordering-review-2026-12-18.md) | Dòng A1: lỗi quét QR |
| 8. Implement | [`GuestFlowIntegrationTest.java`](../src/test/java/com/dineaura/customer/GuestFlowIntegrationTest.java) | Test 6 khách quét cùng lúc |
| 9. Converge | `TASKS.md` | Phần Convergence: việc còn lại |

> "Nhóm em áp dụng đủ 9 bước ngày 18/12, khi phần lớn code đã có. Vì vậy PLAN ghi lại thiết kế đang chạy. Giá trị lớn nhất là bước analyze và converge: so lại thì thấy chỗ code chưa đúng spec và sửa."

## Nên mở và không nên mở

- **Nên mở:** `constitution.md`, `system-arch.md`, `SPEC.md` của WF đang nói, một file test, một file code.
- **Chỉ mở khi được hỏi:** `.sdd/rfcs/` (lý do các quyết định), `PLAN.md`, `TASKS.md`, `.sdd/reviews/`, [`COLLECTIONS.md`](COLLECTIONS.md), [`WF4-luong-code.md`](WF4-luong-code.md).
- **Không cần mở:** `AGENTS.md`, `CLAUDE.md`, `.claude/`, `.specify/`, các file `*_API.md`, `*_FRONTEND.md`. Đây là tài liệu cho AI và cho người code, một số file ghi lại tình trạng cũ.

## Bằng chứng spec trước, code sau (WF5 Kho)

Mở terminal và chạy hai lệnh. Lệnh đầu cho ngày tạo spec, lệnh sau cho ngày tạo code:

```powershell
git log --diff-filter=A --date=short --format="%ad %h %s" -- .sdd/specs/wf5-inventory/SPEC.md
```

```powershell
git log --diff-filter=A --date=short --format="%ad %h %s" -- src/main/java/com/dineaura/inventory
```

Đừng nói "toàn bộ dự án có spec trước code": lịch sử git cho thấy phần nền có từ 05/12, spec đầu tiên có ngày 10/12.

## Việc cần làm trước hôm bảo vệ

- [ ] Điền người phụ trách WF1.
- [ ] Năm người ký mục Xác nhận trong spec của mình; đủ chữ ký thì đổi DRAFT thành APPROVED.
- [ ] Trả lời các câu "Còn mở" trong mục Clarifications của spec mình phụ trách.
- [ ] Đánh dấu danh mục kiểm tra ở `checklists/` của WF mình.
- [ ] Chạy lại toàn bộ test và cập nhật số liệu.
- [ ] Chạy thử trọn kịch bản AC-DEMO.
- [ ] Mỗi người tập nói phần mình trong 1 phút.
