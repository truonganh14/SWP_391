# Tìm code nhanh (WF4 và kho)

Mở file này bằng `Ctrl+P` → gõ `TIM`. Bấm `Ctrl+F`, gõ tiếng Việt có dấu (vd "duyệt đơn"), rồi **Ctrl + bấm** vào link để nhảy tới đúng dòng.
Cột *Gõ nhanh* là chữ không dấu để tìm trong code bằng `Ctrl+Shift+F` (comment trong code viết không dấu). Tên hàm thì gõ vào `Ctrl+T`.

Số dòng do `python scripts/tim-code.py` tự tính; code đổi thì chạy lại lệnh đó.

Nhóm: [Khách vào bàn](#khách-vào-bàn) · [Đầu trang app khách](#đầu-trang-app-khách) · [Thực đơn](#thực-đơn) · [Giỏ hàng](#giỏ-hàng) · [Đặt món](#đặt-món) · [Đơn của khách](#đơn-của-khách) · [Staff duyệt đơn](#staff-duyệt-đơn) · [Bếp](#bếp) · [Kho](#kho) · [Thông báo, chuông](#thông-báo-chuông) · [Gọi nhân viên](#gọi-nhân-viên) · [Bàn](#bàn) · [Thanh toán](#thanh-toán) · [Dữ liệu](#dữ-liệu)


## Khách vào bàn

| Việc | Code | Gõ nhanh |
|---|---|---|
| Khách quét QR, nhập tên, tạo khách | [`CustomerService.createGuest`](../src/main/java/com/dineaura/customer/CustomerService.java#L41) `CustomerService.java:41` | quet qr, nhap ten |
| Màn nhập tên của khách | [`GuestAuthScreen.submitGuestName`](../customer-fe/src/features/guest/GuestAuthScreen.tsx#L17) `GuestAuthScreen.tsx:17` | nhap ten |
| Mở hoặc lấy phiên bàn đang mở | [`GuestSessionService.openOrGet`](../src/main/java/com/dineaura/customer/GuestSessionService.java#L20) `GuestSessionService.java:20` | phien ban |
| Kiểm tra chi nhánh, nhà hàng còn hoạt động | [`BranchOpenCheck.activeBranch`](../src/main/java/com/dineaura/customer/BranchOpenCheck.java#L19) `BranchOpenCheck.java:19` | chi nhanh hoat dong |
| Theo khách khi Staff chuyển bàn | [`GuestAppProvider.followTable`](../customer-fe/src/shared/GuestAppProvider.tsx#L45) `GuestAppProvider.tsx:45` | chuyen ban khach |
| Các trang của app khách (đường dẫn) | [`App`](../customer-fe/src/App.tsx#L21) `App.tsx:21` | cac trang, route |
| Điểm bắt đầu app khách (socket, router, toast, ngôn ngữ) | [`main.tsx`](../customer-fe/src/main.tsx#L12) `main.tsx:12` | diem bat dau |
| Đọc bàn từ link QR, tải tên bàn | [`useCustomerSession`](../customer-fe/src/features/guest/useCustomerSession.ts#L22) `useCustomerSession.ts:22` | doc link qr |
| Gọi API nhập tên, lưu phiên khách vào máy | [`createCustomerGuest`](../customer-fe/src/features/guest/customer-auth.service.ts#L35) `customer-auth.service.ts:35` | luu phien khach |
| Phiên khách (tên + token), đổi bàn theo Staff | [`useCustomerGuestAuth`](../customer-fe/src/features/guest/useCustomerGuestAuth.ts#L10) `useCustomerGuestAuth.ts:10` | phien khach, token |
| Khung trang: chưa nhập tên thì hiện màn nhập tên | [`GuestLayout`](../customer-fe/src/shared/GuestLayout.tsx#L18) `GuestLayout.tsx:18` | khung trang |
| Dữ liệu chung app khách (giỏ, đơn, thực đơn, bàn) | [`useGuestApp`](../customer-fe/src/shared/useGuestApp.ts#L33) `useGuestApp.ts:33` | du lieu chung |
| Thanh dưới: Thực đơn / Đơn hàng / Giỏ hàng | [`BottomNav`](../customer-fe/src/shared/BottomNav.tsx#L9) `BottomNav.tsx:9` | thanh duoi, tab |
| Chuyển giữa các trang của khách | [`useGuestNavigation`](../customer-fe/src/shared/useGuestNavigation.ts#L9) `useGuestNavigation.ts:9` | chuyen trang |
| Lấy tên nhà hàng, bàn (gọi API) | [`getCustomerRestaurantBranch`](../customer-fe/src/shared/restaurant.service.ts#L22) `restaurant.service.ts:22` | api nha hang |
| Cài đặt ngôn ngữ (mặc định tiếng Việt) | [`i18n/config.ts`](../customer-fe/src/i18n/config.ts#L23) `config.ts:23` | cai dat ngon ngu |
| Mã mặc định, ảnh món dự phòng, tên tab | [`constants.ts`](../customer-fe/src/shared/constants.ts#L3) `constants.ts:3` | hang so, mac dinh |
| Kiểu dữ liệu: món, giỏ, đơn, trạng thái món | [`types.ts`](../customer-fe/src/shared/types.ts#L3) `types.ts:3` | kieu du lieu |
| Tạo token khách (JWT) | [`GuestTokenService.generate`](../src/main/java/com/dineaura/customer/GuestTokenService.java#L39) `GuestTokenService.java:39` | token khach |
| Bắt buộc token khách, phiên bàn còn mở | [`GuestAuthInterceptor`](../src/main/java/com/dineaura/customer/GuestAuthInterceptor.java#L16) `GuestAuthInterceptor.java:16` | kiem tra token |
| Danh sách API cần token khách | [`CustomerWebConfig`](../src/main/java/com/dineaura/customer/CustomerWebConfig.java#L18) `CustomerWebConfig.java:18` | api can token |
| Khách đang gọi API (id, tên, phiên) | [`GuestPrincipal`](../src/main/java/com/dineaura/customer/GuestPrincipal.java#L4) `GuestPrincipal.java:4` | khach dang goi |
| Mọi API của khách (controller) | [`CustomerController`](../src/main/java/com/dineaura/customer/CustomerController.java#L53) `CustomerController.java:53` | api khach |

## Đầu trang app khách

| Việc | Code | Gõ nhanh |
|---|---|---|
| Logo, tên nhà hàng, dòng "chi nhánh · khu · bàn" | [`Header`](../customer-fe/src/shared/Header.tsx#L17) `Header.tsx:17` | dau trang, logo, ten nha hang |
| Chữ "Khu 2 · Bàn 03" (tên khu và bàn) | [`getTableLabel`](../customer-fe/src/shared/utils.ts#L58) `utils.ts:58` | ten ban, khu |
| Lấy tên nhà hàng, chi nhánh, bàn (app khách) | [`useRestaurantBranch`](../customer-fe/src/shared/useRestaurantBranch.ts#L14) `useRestaurantBranch.ts:14` | thong tin nha hang |
| Lấy tên nhà hàng, chi nhánh, bàn (backend) | [`CustomerService.restaurantAndBranch`](../src/main/java/com/dineaura/customer/CustomerService.java#L58) `CustomerService.java:58` | thong tin nha hang |
| Nút đổi ngôn ngữ EN / VI | [`LanguageToggle`](../customer-fe/src/shared/LanguageToggle.tsx#L14) `LanguageToggle.tsx:14` | doi ngon ngu, tieng anh |
| Chữ hiển thị tiếng Việt ("Tìm món...", "Tất cả", "Hết món") | [`vi/translation.json`](../customer-fe/src/i18n/locales/vi/translation.json#L35) `translation.json:35` | chu tieng viet, dich |

## Thực đơn

| Việc | Code | Gõ nhanh |
|---|---|---|
| Ô tìm món | [`MenuPage (ô tìm)`](../customer-fe/src/features/menu/MenuPage.tsx#L27) `MenuPage.tsx:27` | o tim mon, tim kiem |
| Lọc món theo chữ gõ (bỏ dấu) và theo danh mục | [`useMenuCatalog.filteredItems`](../customer-fe/src/features/menu/useMenuCatalog.ts#L70) `useMenuCatalog.ts:70` | loc mon, bo dau |
| Nút danh mục: Tất cả, Khai vị, Món chính, Đồ uống… | [`MenuPage (nút danh mục)`](../customer-fe/src/features/menu/MenuPage.tsx#L38) `MenuPage.tsx:38` | danh muc, tat ca, do uong |
| Danh sách danh mục lấy từ món | [`useMenuCatalog.categories`](../customer-fe/src/features/menu/useMenuCatalog.ts#L55) `useMenuCatalog.ts:55` | danh sach danh muc |
| Tải thực đơn cho khách (bỏ món ẩn) | [`getMenu`](../customer-fe/src/features/menu/menu.service.ts#L22) `menu.service.ts:22` | thuc don, menu |
| Thực đơn tự tải lại khi món hết / đổi số phần | [`useMenuCatalog`](../customer-fe/src/features/menu/useMenuCatalog.ts#L35) `useMenuCatalog.ts:35` | tai lai thuc don, het mon |
| Số phần = min(định mức, kho); kho 0 thì "Hết món" | [`CustomerMenuService.limitByStock`](../src/main/java/com/dineaura/customer/CustomerMenuService.java#L44) `CustomerMenuService.java:44` | so phan, het mon |
| Thẻ món, nút thêm vào giỏ | [`MenuItemCard`](../customer-fe/src/features/menu/MenuItemCard.tsx#L43) `MenuItemCard.tsx:43` | the mon, nut them |
| Trang chi tiết món (ảnh, nguyên liệu, nút thêm) | [`MenuDetailPage`](../customer-fe/src/features/menu/MenuDetailPage.tsx#L13) `MenuDetailPage.tsx:13` | chi tiet mon |

## Giỏ hàng

| Việc | Code | Gõ nhanh |
|---|---|---|
| Thêm món vào giỏ | [`useCart.addToCart`](../customer-fe/src/features/cart/useCart.ts#L172) `useCart.ts:172` | them gio |
| Nút + / − đổi số lượng | [`useCart.updateQuantity`](../customer-fe/src/features/cart/useCart.ts#L192) `useCart.ts:192` | tang giam so luong |
| Khoá nút + theo số phần còn lại, báo "chỉ còn N phần" | [`useCart.reachedLimit`](../customer-fe/src/features/cart/useCart.ts#L165) `useCart.ts:165` | khoa nut cong, chi con |
| Huỷ cả giỏ | [`useCart.clearCart`](../customer-fe/src/features/cart/useCart.ts#L206) `useCart.ts:206` | huy gio |
| Trang giỏ: dòng "Hết món", "Chỉ còn N phần", khoá Đặt món | [`CartPage.overLimit`](../customer-fe/src/features/cart/CartPage.tsx#L21) `CartPage.tsx:21` | trang gio |
| Giỏ chung của bàn (backend) | [`SessionCartService.add`](../src/main/java/com/dineaura/customer/SessionCartService.java#L46) `SessionCartService.java:46` | gio chung |
| Gọi API giỏ chung (thêm, đổi số lượng, xoá) | [`cart.service.ts`](../customer-fe/src/features/cart/cart.service.ts#L30) `cart.service.ts:30` | api gio |

## Đặt món

| Việc | Code | Gõ nhanh |
|---|---|---|
| Nút Đặt món (app khách) | [`usePlaceOrder.placeOrder`](../customer-fe/src/features/cart/usePlaceOrder.ts#L20) `usePlaceOrder.ts:20` | dat mon |
| Tạo đơn: khoá chi nhánh rồi tạo | [`CustomerOrderService.create`](../src/main/java/com/dineaura/customer/CustomerOrderService.java#L67) `CustomerOrderService.java:67` | tao don, khoa |
| Kiểm tra món hết, chặn đặt quá số phần kho | [`CustomerOrderService.createOrder`](../src/main/java/com/dineaura/customer/CustomerOrderService.java#L100) `CustomerOrderService.java:100` | chan dat qua kho |
| Báo Staff có đơn mới (thông báo + chuông) | [`createOrder → taskNotifService.add`](../src/main/java/com/dineaura/customer/CustomerOrderService.java#L128) `CustomerOrderService.java:128` | don moi |
| Khoá để 2 bàn đặt cùng lúc chạy lần lượt | [`StockLock.within`](../src/main/java/com/dineaura/inventory/StockLock.java#L19) `StockLock.java:19` | dat cung luc, khoa |

## Đơn của khách

| Việc | Code | Gõ nhanh |
|---|---|---|
| Khách sửa / huỷ món chưa duyệt | [`CustomerOrderService.updateItems`](../src/main/java/com/dineaura/customer/CustomerOrderService.java#L213) `CustomerOrderService.java:213` | sua don khach |
| Hộp thoại sửa đơn (app khách) | [`EditOrderDialog.save`](../customer-fe/src/features/orders/EditOrderDialog.tsx#L42) `EditOrderDialog.tsx:42` | sua don |
| Nút "Đã nhận" món | [`CustomerOrderService.markReceived`](../src/main/java/com/dineaura/customer/CustomerOrderService.java#L267) `CustomerOrderService.java:267` | da nhan |
| Danh sách đơn của bàn | [`useCustomerOrders.loadOrders`](../customer-fe/src/features/orders/useCustomerOrders.ts#L21) `useCustomerOrders.ts:21` | don cua ban |
| Gọi API đơn của khách (đặt, sửa, xoá món, đã nhận) | [`order.service.ts`](../customer-fe/src/features/orders/order.service.ts#L63) `order.service.ts:63` | api don khach |
| Thẻ một đơn, nút "Sửa đơn" | [`OrderCard`](../customer-fe/src/features/orders/OrderCard.tsx#L10) `OrderCard.tsx:10` | the don, sua don |
| Nút "Đã nhận" (app khách) | [`OrderItemRow.confirmReceived`](../customer-fe/src/features/orders/OrderItemRow.tsx#L20) `OrderItemRow.tsx:20` | nut da nhan |
| Nút "Báo món sai" | [`OrderItemRow.reportWrongItem`](../customer-fe/src/features/orders/OrderItemRow.tsx#L34) `OrderItemRow.tsx:34` | bao mon sai |
| Lưu sửa đơn, nút thùng rác | [`useOrderEdit`](../customer-fe/src/features/orders/useOrderEdit.ts#L9) `useOrderEdit.ts:9` | luu sua don |

## Staff duyệt đơn

| Việc | Code | Gõ nhanh |
|---|---|---|
| Trang Đơn theo bàn (Staff) | [`StaffOrdersPage`](../admin-fe/src/features/orders/StaffOrdersPage.tsx#L18) `StaffOrdersPage.tsx:18` | don theo ban |
| Nút Duyệt đơn | [`StaffOrdersPage → orderService.confirm`](../admin-fe/src/features/orders/StaffOrdersPage.tsx#L101) `StaffOrdersPage.tsx:101` | nut duyet |
| Duyệt đơn (backend): kiểm tra kho, chuyển confirmed | [`OrderService.confirmOrder`](../src/main/java/com/dineaura/order/OrderService.java#L80) `OrderService.java:80` | duyet don |
| Staff sửa số lượng / huỷ món | [`OrderService.changeItemOfOrder`](../src/main/java/com/dineaura/order/OrderService.java#L212) `OrderService.java:212` | sua mon, huy mon |
| Nút Đã mang ra | [`StaffOrdersPage → moveStatus served`](../admin-fe/src/features/orders/StaffOrdersPage.tsx#L127) `StaffOrdersPage.tsx:127` | da mang ra |
| Lịch sử đơn | [`OrderHistoryPage`](../admin-fe/src/features/orders/OrderHistoryPage.tsx#L22) `OrderHistoryPage.tsx:22` | lich su don |
| Hàm gọi API đơn hàng của admin (duyệt, sửa, huỷ, bếp) | [`orderService`](../admin-fe/src/features/orders/orderService.ts#L106) `orderService.ts:106` | api don admin |
| Nghe socket để tải lại danh sách đơn | [`useOrderEvents`](../admin-fe/src/features/orders/orderService.ts#L162) `orderService.ts:162` | nghe socket admin |
| Chọn chi nhánh đang làm việc | [`useWorkingBranch`](../admin-fe/src/features/orders/components/BranchPicker.tsx#L8) `BranchPicker.tsx:8` | chon chi nhanh |
| Mọi API đơn hàng phía nhà hàng (controller) | [`OrderController`](../src/main/java/com/dineaura/order/OrderController.java#L36) `OrderController.java:36` | api don hang |
| Kiểm tra người đăng nhập được làm ở chi nhánh này | [`BranchAccess.check`](../src/main/java/com/dineaura/order/BranchAccess.java#L23) `BranchAccess.java:23` | quyen chi nhanh |

## Bếp

| Việc | Code | Gõ nhanh |
|---|---|---|
| Màn bếp: nút Bắt đầu nấu / Nấu xong | [`KitchenPage.move`](../admin-fe/src/features/orders/KitchenPage.tsx#L82) `KitchenPage.tsx:82` | man bep |
| Hàng đợi bếp (backend) | [`OrderService.kitchenQueue`](../src/main/java/com/dineaura/order/OrderService.java#L158) `OrderService.java:158` | hang doi bep |
| Đổi trạng thái món theo đúng thứ tự | [`OrderService.moveStatus`](../src/main/java/com/dineaura/order/OrderService.java#L169) `OrderService.java:169` | doi trang thai |
| Luật chuyển trạng thái món | [`OrderItemStatus.canMove`](../src/main/java/com/dineaura/order/OrderItemStatus.java#L35) `OrderItemStatus.java:35` | trang thai mon |

## Kho

| Việc | Code | Gõ nhanh |
|---|---|---|
| Số phần còn đặt được (trừ phần chờ duyệt) | [`InventoryService.portionsLeft`](../src/main/java/com/dineaura/inventory/InventoryService.java#L103) `InventoryService.java:103` | so phan con lai |
| Từ chối khi kho không đủ, báo tên món | [`InventoryService.requireStock`](../src/main/java/com/dineaura/inventory/InventoryService.java#L130) `InventoryService.java:130` | kho khong du |
| Ghi sổ kho theo món: duyệt thì trừ, huỷ thì cộng trả | [`InventoryService.syncStock`](../src/main/java/com/dineaura/inventory/InventoryService.java#L152) `InventoryService.java:152` | tru kho, cong tra |
| Cầu nối đơn hàng ↔ kho (thử lại khi lỗi) | [`OrderStockService.syncStock`](../src/main/java/com/dineaura/order/OrderStockService.java#L51) `OrderStockService.java:51` | tru kho khi duyet |
| Khách huỷ món đã duyệt thì cộng trả | [`OrderStockService.syncStockForGuest`](../src/main/java/com/dineaura/order/OrderStockService.java#L57) `OrderStockService.java:57` | khach huy cong tra |
| Báo các bàn tải lại thực đơn khi số phần đổi | [`InventoryService.notifyPortionsChanged`](../src/main/java/com/dineaura/inventory/InventoryService.java#L116) `InventoryService.java:116` | bao het phan |

## Thông báo, chuông

| Việc | Code | Gõ nhanh |
|---|---|---|
| Tiếng chuông, mở âm thanh lần bấm đầu | [`bell.playBell`](../admin-fe/src/shared/bell.ts#L24) `bell.ts:24` | chuong, am thanh |
| Chuông ở mọi trang: đơn mới, món xong, khách gọi | [`useNotifications`](../admin-fe/src/features/notifications/useNotifications.ts#L50) `useNotifications.ts:50` | chuong moi trang |
| Nút chuông thông báo | [`NotificationBell`](../admin-fe/src/features/notifications/NotificationBell.tsx#L83) `NotificationBell.tsx:83` | nut chuong |
| Tạo thông báo (backend) | [`TaskNotifService.add`](../src/main/java/com/dineaura/tasknotif/TaskNotifService.java#L29) `TaskNotifService.java:29` | tao thong bao |
| Phát sự kiện đơn hàng (chỗ duy nhất) | [`OrderEvents.send`](../src/main/java/com/dineaura/order/OrderEvents.java#L29) `OrderEvents.java:29` | su kien don |
| Kết nối socket của app khách | [`SocketProvider`](../customer-fe/src/shared/SocketContext.tsx#L14) `SocketContext.tsx:14` | socket khach |
| Danh sách sự kiện socket khách nghe, hàm nghe | [`socket.ts`](../customer-fe/src/shared/socket.ts#L76) `socket.ts:76` | su kien socket |
| Gắn token khách vào mọi API, hết hạn thì về màn nhập tên | [`api.ts`](../customer-fe/src/shared/api.ts#L28) `api.ts:28` | gan token api |

## Gọi nhân viên

| Việc | Code | Gõ nhanh |
|---|---|---|
| Nút gọi nhân viên (app khách) | [`CallStaffButton.handleCallStaff`](../customer-fe/src/features/call-staff/CallStaffButton.tsx#L22) `CallStaffButton.tsx:22` | goi nhan vien |
| Gọi nhân viên (backend) | [`CustomerService.callStaff`](../src/main/java/com/dineaura/customer/CustomerService.java#L113) `CustomerService.java:113` | goi nhan vien |
| Bảng khách gọi trên admin | [`StaffCallAlerts`](../admin-fe/src/features/notifications/StaffCallAlerts.tsx#L9) `StaffCallAlerts.tsx:9` | khach goi |
| Gọi API gọi nhân viên | [`callStaff`](../customer-fe/src/features/call-staff/call-staff.service.ts#L11) `call-staff.service.ts:11` | api goi nhan vien |
| Gọi nhân viên và đếm ngược chờ lần sau | [`useCallStaffRequest`](../customer-fe/src/features/call-staff/useCallStaffRequest.ts#L11) `useCallStaffRequest.ts:11` | dem nguoc goi |
| Chặn gọi liên tục (mỗi phiên 1 lần / khoảng chờ) | [`CallStaffThrottle.acquire`](../src/main/java/com/dineaura/customer/CallStaffThrottle.java#L22) `CallStaffThrottle.java:22` | chan goi lien tuc |
| Loại yêu cầu: khăn ướt, thêm nước, hỗ trợ, trả tiền mặt | [`CallStaffType`](../src/main/java/com/dineaura/customer/CallStaffType.java#L4) `CallStaffType.java:4` | loai yeu cau |
| Gộp các lần khách gọi cùng bàn (admin) | [`openCalls`](../admin-fe/src/features/notifications/notification.ts#L28) `notification.ts:28` | gop cuoc goi |

## Bàn

| Việc | Code | Gõ nhanh |
|---|---|---|
| Chuyển bàn (backend) | [`TableTransferService.transfer`](../src/main/java/com/dineaura/customer/TableTransferService.java#L58) `TableTransferService.java:58` | chuyen ban |
| Nút Chuyển bàn / Giải phóng bàn (admin) | [`TableStatusDetailPanel`](../admin-fe/src/features/tables/components/TableStatusDetailPanel.tsx#L342) `TableStatusDetailPanel.tsx:342` | chuyen ban, giai phong |
| Giữ / giải phóng bàn (backend) | [`TableService.availability`](../src/main/java/com/dineaura/table/TableService.java#L176) `TableService.java:176` | giai phong ban |
| API nút Chuyển bàn (controller) | [`TableTransferController`](../src/main/java/com/dineaura/customer/TableTransferController.java#L25) `TableTransferController.java:25` | api chuyen ban |

## Thanh toán

| Việc | Code | Gõ nhanh |
|---|---|---|
| Xem hoá đơn (app khách) | [`BillDialog`](../customer-fe/src/features/payment/BillDialog.tsx#L31) `BillDialog.tsx:31` | hoa don |
| Chọn cách thanh toán (app khách) | [`CheckoutDialog.handleContinue`](../customer-fe/src/features/payment/CheckoutDialog.tsx#L30) `CheckoutDialog.tsx:30` | thanh toan |
| Lấy hoá đơn tạm tính (app khách) | [`getCustomerBill`](../customer-fe/src/features/payment/bill.service.ts#L64) `bill.service.ts:64` | lay hoa don |
| Hoá đơn tạm tính của bàn (backend) | [`CustomerBillService`](../src/main/java/com/dineaura/customer/CustomerBillService.java#L21) `CustomerBillService.java:21` | hoa don tam tinh |
| Trạng thái thanh toán trên trang Đơn hàng | [`useOrderPayment`](../customer-fe/src/features/payment/useOrderPayment.ts#L14) `useOrderPayment.ts:14` | trang thai thanh toan |
| Gọi API thanh toán online, VietQR (WF3 - Tùng) | [`createCustomerOnlinePayment`](../customer-fe/src/features/payment/payment.service.ts#L170) `payment.service.ts:170` | thanh toan online, vietqr |
| Thanh toán online (backend, WF3 - Tùng) | [`CustomerPaymentService.payOnline`](../src/main/java/com/dineaura/customer/CustomerPaymentService.java#L18) `CustomerPaymentService.java:18` | thanh toan online |
| Trả tiền xong: đóng phiên bàn, giải phóng bàn (WF3) | [`GuestPaymentHandoff`](../src/main/java/com/dineaura/customer/GuestPaymentHandoff.java#L22) `GuestPaymentHandoff.java:22` | dong phien, tra tien xong |
| Trả tiền xong: đánh dấu đơn đã thanh toán (WF3) | [`OrderPaymentHandoff`](../src/main/java/com/dineaura/order/OrderPaymentHandoff.java#L17) `OrderPaymentHandoff.java:17` | don da thanh toan |
| Tài khoản ngân hàng hiện cho khách (VietQR) | [`PublicBankAccount`](../src/main/java/com/dineaura/customer/PublicBankAccount.java#L9) `PublicBankAccount.java:9` | tai khoan ngan hang |
| Khoá theo phiên bàn: sửa đơn và thanh toán không chạy chồng (WF3 dùng chung) | [`SessionMutationLock`](../src/main/java/com/dineaura/customer/SessionMutationLock.java#L7) `SessionMutationLock.java:7` | khoa phien ban |

## Dữ liệu

| Việc | Code | Gõ nhanh |
|---|---|---|
| Đơn hàng (collection `orders`), tính lại tổng tiền | [`Order.recalculate`](../src/main/java/com/dineaura/order/Order.java#L40) `Order.java:40` | don hang, tong tien |
| Món trong đơn (`orderitems`), chỉ sửa khi chưa nấu | [`OrderItem.requireEditable`](../src/main/java/com/dineaura/order/OrderItem.java#L43) `OrderItem.java:43` | mon trong don |
| Truy vấn đơn hàng | [`OrderRepository`](../src/main/java/com/dineaura/order/OrderRepository.java#L10) `OrderRepository.java:10` | truy van don |
| Truy vấn món trong đơn | [`OrderItemRepository`](../src/main/java/com/dineaura/order/OrderItemRepository.java#L10) `OrderItemRepository.java:10` | truy van mon |
| Phiên ngồi bàn (`guestsessions`) | [`GuestSession`](../src/main/java/com/dineaura/customer/GuestSession.java#L16) `GuestSession.java:16` | phien ngoi ban |
| Truy vấn phiên bàn | [`GuestSessionRepository`](../src/main/java/com/dineaura/customer/GuestSessionRepository.java#L9) `GuestSessionRepository.java:9` | truy van phien |
| Khách tại bàn (`guests`) | [`Guest`](../src/main/java/com/dineaura/customer/Guest.java#L14) `Guest.java:14` | khach tai ban |
| Truy vấn khách | [`GuestRepository`](../src/main/java/com/dineaura/customer/GuestRepository.java#L6) `GuestRepository.java:6` | truy van khach |
| Giỏ chung (`sessioncarts`) | [`SessionCart`](../src/main/java/com/dineaura/customer/SessionCart.java#L21) `SessionCart.java:21` | gio chung du lieu |
| Truy vấn giỏ chung | [`SessionCartRepository`](../src/main/java/com/dineaura/customer/SessionCartRepository.java#L6) `SessionCartRepository.java:6` | truy van gio |

## Phím tắt VS Code

| Muốn | Bấm |
|---|---|
| Mở file theo tên | `Ctrl+P` |
| Tìm hàm, class cả dự án | `Ctrl+T` |
| Tìm hàm trong file đang mở | `Ctrl+Shift+O` |
| Tìm chữ trong mọi file | `Ctrl+Shift+F` |
| Nhảy tới định nghĩa | `F12` |
| Xem hàm được gọi ở đâu | `Shift+F12` |
| Quay lại chỗ vừa đứng | `Alt+←` |
