# Chức năng từng collection

Mỗi collection MongoDB lưu gì và thao tác nào đọc, ghi nó. Sơ đồ trường và quan hệ: [`dineaura.dbml`](dineaura.dbml) (mở bằng dbdiagram.io).

## WF1: Tài khoản

| Collection | Lưu gì |
|---|---|
| `users` | Mọi tài khoản: ADMIN, OWNER, MANAGER, STAFF, KDS. Gồm email, mật khẩu đã mã hoá, tên, vai trò, nhà hàng hoặc chi nhánh trực thuộc, trạng thái xác thực, số lần đăng nhập sai |
| `otps` | Mã OTP đang chờ nhập, dùng khi đăng ký, quên mật khẩu, đổi email. Dùng xong hoặc hết hạn thì bị xoá |

## WF2: Nhà hàng, chi nhánh, bàn

| Collection | Lưu gì |
|---|---|
| `restaurants` | Hồ sơ nhà hàng: tên, slug, logo, chủ (ownerId), gói dịch vụ đang dùng, tài khoản ngân hàng mặc định |
| `subscriptions` | Các gói dịch vụ (Starter…): giá, số chi nhánh tối đa, quyền tính năng. Tên collection dễ nhầm, nhưng class trong code là Plan |
| `branches` | Chi nhánh: địa chỉ, giờ mở cửa, tài khoản ngân hàng riêng nếu có |
| `branch_staff_assignments` | Ai làm ở chi nhánh nào: gán MANAGER, STAFF, KDS vào chi nhánh |
| `branch_mutation_locks` | Khoá tạm khi tạo hoặc sửa chi nhánh, chống hai người thao tác cùng lúc vượt số chi nhánh của gói. Thường trống |
| `rooms` | Phòng hoặc khu vực trong chi nhánh, ví dụ "Tầng 1", "Phòng VIP" |
| `tables` | Bàn: tên, sức chứa, thuộc phòng nào, trạng thái (trống, có khách, đang dọn…) |
| `table_status_revisions` | Số phiên bản trạng thái bàn của mỗi chi nhánh, giúp màn sơ đồ bàn realtime (STOMP) biết mình đang thiếu cập nhật nào |

## WF3: Thực đơn

| Collection | Lưu gì |
|---|---|
| `categories` | Danh mục món: Khai vị, Món chính, Đồ uống… |
| `defaultmenuitems` | Thực đơn gốc của nhà hàng: tên món, giá gốc, ảnh, mô tả, thuộc danh mục nào |
| `branchmenuitems` | Tuỳ chỉnh theo chi nhánh: giá riêng, ẩn hoặc hiện món ở chi nhánh đó |
| `branchmenuitemsoldouts` | Món hết hàng trong ngày ở một chi nhánh, do bếp bấm "hết món". Qua ngày mới thì tự hết hiệu lực |

## WF4: Khách gọi món, bếp

| Collection | Lưu gì |
|---|---|
| `guests` | Khách đã quét QR và nhập tên, kèm guestToken |
| `guestsessions` | Phiên bàn: một lượt khách ngồi bàn, từ lúc vào tới lúc thanh toán xong (endedAt). Nhiều khách cùng bàn dùng chung một phiên |
| `sessioncarts` | Giỏ hàng chung của phiên bàn: các món đang chọn, chưa đặt |
| `orders` | Đơn đã đặt: bàn, phiên, tổng tiền, trạng thái duyệt |
| `orderitems` | Từng món trong đơn: số lượng, giá, trạng thái (pending → cooking → ready → served, hoặc cancelled) |
| `tasknotifs` | Thông báo cho nhân viên: khách bấm Gọi nhân viên, có đơn mới… Gồm cả việc ai đã nhận xử lý |

## WF3: Thanh toán (trước đây ghi là WF5)

| Collection | Lưu gì |
|---|---|
| `payments` | Mỗi lần thanh toán: tiền mặt hoặc chuyển khoản, số tiền, trạng thái, mã giao dịch. Có 3 index duy nhất chống thu tiền hai lần |

## WF1: Nhật ký hoạt động

| Collection | Lưu gì |
|---|---|
| `audit_logs` | Nhật ký thao tác chính (ai, làm gì, lúc nào), hiện ở màn Lịch sử hoạt động |

## WF5: Kho nguyên liệu

| Collection | Lưu gì |
|---|---|
| `ingredients` | Nguyên liệu của nhà hàng: đơn vị gốc, đơn vị mua, hệ số đổi, tồn tối thiểu |
| `suppliers` | Nhà cung cấp nguyên liệu |
| `recipes` | Định lượng: mỗi món dùng bao nhiêu nguyên liệu, dùng chung mọi chi nhánh |
| `branch_stocks` | Tồn kho hiện tại và giá vốn bình quân của từng nguyên liệu ở từng chi nhánh |
| `stock_movements` | Sổ kho: mọi lần tồn thay đổi (nhập, trừ khi nấu, hủy, kiểm kê, chuyển kho). Tồn luôn bằng tổng sổ kho |
| `stock_receipts` | Phiếu nhập kho, lưu nháp rồi xác nhận |
| `stock_counts` | Phiếu kiểm kê, chênh lệch lớn chờ OWNER duyệt |
| `stock_transfers` | Phiếu chuyển kho giữa hai chi nhánh |

## Từng thao tác dùng những collection nào

| Thao tác | Collection được đọc hoặc ghi |
|---|---|
| Đăng ký tài khoản | users (tạo, chưa xác thực) → otps (tạo mã) → nhập OTP → users (đã xác thực), otps (xoá mã) |
| Đăng nhập | users (kiểm tra mật khẩu, đếm lần sai) |
| Quên mật khẩu | otps → users |
| Tạo nhà hàng | restaurants (tạo) + subscriptions (lấy gói Starter) + users (gắn restaurantId cho chủ) |
| Tạo chi nhánh | branch_mutation_locks (khoá tạm) → subscriptions (kiểm tra giới hạn) → branches |
| Thêm nhân viên | users (tạo tài khoản) + branch_staff_assignments (gán chi nhánh) |
| Tạo phòng, bàn | rooms, tables |
| Sơ đồ bàn realtime | tables + table_status_revisions |
| Tạo menu | categories → defaultmenuitems → (giá hoặc ẩn theo chi nhánh) branchmenuitems |
| Bếp báo hết món | branchmenuitemsoldouts |
| Khách quét QR, nhập tên | restaurants, branches, tables (kiểm tra link) → guests (tạo khách) → guestsessions (mở hoặc tham gia phiên bàn) |
| Khách xem menu | categories, defaultmenuitems, branchmenuitems, branchmenuitemsoldouts |
| Thêm món vào giỏ | sessioncarts |
| Đặt đơn | sessioncarts (lấy rồi xoá giỏ) → orders + orderitems (tạo) → tasknotifs (báo nhân viên) |
| Khách sửa hoặc huỷ món | orderitems (đổi số lượng, hoặc chuyển cancelled) → orders (tính lại tổng tiền) |
| Nhân viên duyệt đơn | orders, orderitems |
| Bếp nấu, báo xong, mang ra | orderitems (đổi trạng thái) |
| Gọi nhân viên | tasknotifs |
| Lịch sử đơn | orders, orderitems |
| Thanh toán | orders, orderitems (tính hoá đơn) → payments (tạo, xác nhận) → guestsessions (đóng phiên) → tables (trả bàn về trạng thái trống) |
| Khai ngân hàng nhận tiền | restaurants (tài khoản mặc định) hoặc branches (tài khoản riêng của chi nhánh) |
| Admin xem tổng quan | restaurants, subscriptions, users |
