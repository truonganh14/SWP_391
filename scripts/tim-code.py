"""Sinh docs/TIM-CODE.md: muc luc "viec can tim -> file, ham". So dong tu tim theo mau, chay lai khi code doi:
    python scripts/tim-code.py
"""
import re, pathlib, sys

ROOT = pathlib.Path(__file__).resolve().parent.parent
B, A, C = "src/main/java/com/dineaura/", "admin-fe/src/", "customer-fe/src/"

# (nhom, viec can tim, tu khoa go nhanh, file, mau regex tim dong, ten hien thi)
E = [
 ("Khách vào bàn", "Khách quét QR, nhập tên, tạo khách", "quet qr, nhap ten", B+"customer/CustomerService.java", r"public Map<String, Object> createGuest\(", "CustomerService.createGuest"),
 ("Khách vào bàn", "Màn nhập tên của khách", "nhap ten", C+"features/guest/GuestAuthScreen.tsx", r"const submitGuestName", "GuestAuthScreen.submitGuestName"),
 ("Khách vào bàn", "Mở hoặc lấy phiên bàn đang mở", "phien ban", B+"customer/GuestSessionService.java", r"public GuestSession openOrGet\(", "GuestSessionService.openOrGet"),
 ("Khách vào bàn", "Kiểm tra chi nhánh, nhà hàng còn hoạt động", "chi nhanh hoat dong", B+"customer/BranchOpenCheck.java", r"public Branch activeBranch\(", "BranchOpenCheck.activeBranch"),
 ("Khách vào bàn", "Theo khách khi Staff chuyển bàn", "chuyen ban khach", C+"shared/GuestAppProvider.tsx", r"const followTable", "GuestAppProvider.followTable"),

 ("Đầu trang app khách", "Logo, tên nhà hàng, dòng \"chi nhánh · khu · bàn\"", "dau trang, logo, ten nha hang", C+"shared/Header.tsx", r"data\.logoUrl", "Header"),
 ("Đầu trang app khách", "Chữ \"Khu 2 · Bàn 03\" (tên khu và bàn)", "ten ban, khu", C+"shared/utils.ts", r"export const getTableLabel", "getTableLabel"),
 ("Đầu trang app khách", "Lấy tên nhà hàng, chi nhánh, bàn (app khách)", "thong tin nha hang", C+"shared/useRestaurantBranch.ts", r"export const useRestaurantBranch", "useRestaurantBranch"),
 ("Đầu trang app khách", "Lấy tên nhà hàng, chi nhánh, bàn (backend)", "thong tin nha hang", B+"customer/CustomerService.java", r"public Map<String, Object> restaurantAndBranch\(", "CustomerService.restaurantAndBranch"),
 ("Đầu trang app khách", "Nút đổi ngôn ngữ EN / VI", "doi ngon ngu, tieng anh", C+"shared/LanguageToggle.tsx", r"i18n\.changeLanguage", "LanguageToggle"),
 ("Đầu trang app khách", "Chữ hiển thị tiếng Việt (\"Tìm món...\", \"Tất cả\", \"Hết món\")", "chu tieng viet, dich", C+"i18n/locales/vi/translation.json", r'"searchPlaceholder"', "vi/translation.json"),
 ("Thực đơn", "Ô tìm món", "o tim mon, tim kiem", C+"features/menu/MenuPage.tsx", r"menu\.setSearch\(", "MenuPage (ô tìm)"),
 ("Thực đơn", "Lọc món theo chữ gõ (bỏ dấu) và theo danh mục", "loc mon, bo dau", C+"features/menu/useMenuCatalog.ts", r"filteredItems: items\.filter", "useMenuCatalog.filteredItems"),
 ("Thực đơn", "Nút danh mục: Tất cả, Khai vị, Món chính, Đồ uống…", "danh muc, tat ca, do uong", C+"features/menu/MenuPage.tsx", r"menu\.setSelectedCategory\(", "MenuPage (nút danh mục)"),
 ("Thực đơn", "Danh sách danh mục lấy từ món", "danh sach danh muc", C+"features/menu/useMenuCatalog.ts", r"const categories = useMemo", "useMenuCatalog.categories"),
 ("Thực đơn", "Tải thực đơn cho khách (bỏ món ẩn)", "thuc don, menu", C+"features/menu/menu.service.ts", r"export const getMenu", "getMenu"),
 ("Thực đơn", "Thực đơn tự tải lại khi món hết / đổi số phần", "tai lai thuc don, het mon", C+"features/menu/useMenuCatalog.ts", r"menuItemSoldOut", "useMenuCatalog"),
 ("Thực đơn", "Số phần = min(định mức, kho); kho 0 thì \"Hết món\"", "so phan, het mon", B+"customer/CustomerMenuService.java", r"private static MenuItemView limitByStock\(", "CustomerMenuService.limitByStock"),
 ("Thực đơn", "Thẻ món, nút thêm vào giỏ", "the mon, nut them", C+"features/menu/MenuItemCard.tsx", r"cart\.addToCart\(item\)", "MenuItemCard"),

 ("Giỏ hàng", "Thêm món vào giỏ", "them gio", C+"features/cart/useCart.ts", r"const addToCart = useCallback", "useCart.addToCart"),
 ("Giỏ hàng", "Nút + / − đổi số lượng", "tang giam so luong", C+"features/cart/useCart.ts", r"const updateQuantity = useCallback", "useCart.updateQuantity"),
 ("Giỏ hàng", "Khoá nút + theo số phần còn lại, báo \"chỉ còn N phần\"", "khoa nut cong, chi con", C+"features/cart/useCart.ts", r"const reachedLimit = useCallback", "useCart.reachedLimit"),
 ("Giỏ hàng", "Huỷ cả giỏ", "huy gio", C+"features/cart/useCart.ts", r"const clearCart = useCallback", "useCart.clearCart"),
 ("Giỏ hàng", "Trang giỏ: dòng \"Hết món\", \"Chỉ còn N phần\", khoá Đặt món", "trang gio", C+"features/cart/CartPage.tsx", r"const overLimit", "CartPage.overLimit"),
 ("Giỏ hàng", "Giỏ chung của bàn (backend)", "gio chung", B+"customer/SessionCartService.java", r"public Map<String, Object> add\(", "SessionCartService.add"),

 ("Đặt món", "Nút Đặt món (app khách)", "dat mon", C+"features/cart/usePlaceOrder.ts", r"const placeOrder = async", "usePlaceOrder.placeOrder"),
 ("Đặt món", "Tạo đơn: khoá chi nhánh rồi tạo", "tao don, khoa", B+"customer/CustomerOrderService.java", r"public Order create\(", "CustomerOrderService.create"),
 ("Đặt món", "Kiểm tra món hết, chặn đặt quá số phần kho", "chan dat qua kho", B+"customer/CustomerOrderService.java", r"inventory\.requireStock\(restaurantId", "CustomerOrderService.createOrder"),
 ("Đặt món", "Báo Staff có đơn mới (thông báo + chuông)", "don moi", B+"customer/CustomerOrderService.java", r"TaskNotifType\.NEW_ORDER", "createOrder → taskNotifService.add"),
 ("Đặt món", "Khoá để 2 bàn đặt cùng lúc chạy lần lượt", "dat cung luc, khoa", B+"inventory/StockLock.java", r"public static <T> T within\(", "StockLock.within"),

 ("Đơn của khách", "Khách sửa / huỷ món chưa duyệt", "sua don khach", B+"customer/CustomerOrderService.java", r"public Order updateItems\(", "CustomerOrderService.updateItems"),
 ("Đơn của khách", "Hộp thoại sửa đơn (app khách)", "sua don", C+"features/orders/EditOrderDialog.tsx", r"const save = async", "EditOrderDialog.save"),
 ("Đơn của khách", "Nút \"Đã nhận\" món", "da nhan", B+"customer/CustomerOrderService.java", r"public OrderItem markReceived\(", "CustomerOrderService.markReceived"),
 ("Đơn của khách", "Danh sách đơn của bàn", "don cua ban", C+"features/orders/useCustomerOrders.ts", r"const loadOrders = useCallback", "useCustomerOrders.loadOrders"),

 ("Staff duyệt đơn", "Trang Đơn theo bàn (Staff)", "don theo ban", A+"features/orders/StaffOrdersPage.tsx", r"export default function StaffOrdersPage", "StaffOrdersPage"),
 ("Staff duyệt đơn", "Nút Duyệt đơn", "nut duyet", A+"features/orders/StaffOrdersPage.tsx", r"orderService\.confirm\(", "StaffOrdersPage → orderService.confirm"),
 ("Staff duyệt đơn", "Duyệt đơn (backend): kiểm tra kho, chuyển confirmed", "duyet don", B+"order/OrderService.java", r"private OrderCard confirmOrder\(", "OrderService.confirmOrder"),
 ("Staff duyệt đơn", "Staff sửa số lượng / huỷ món", "sua mon, huy mon", B+"order/OrderService.java", r"private OrderCard changeItemOfOrder\(", "OrderService.changeItemOfOrder"),
 ("Staff duyệt đơn", "Nút Đã mang ra", "da mang ra", A+"features/orders/StaffOrdersPage.tsx", r'"served"', "StaffOrdersPage → moveStatus served"),
 ("Staff duyệt đơn", "Lịch sử đơn", "lich su don", A+"features/orders/OrderHistoryPage.tsx", r"export default function OrderHistoryPage", "OrderHistoryPage"),

 ("Bếp", "Màn bếp: nút Bắt đầu nấu / Nấu xong", "man bep", A+"features/orders/KitchenPage.tsx", r"const move = async", "KitchenPage.move"),
 ("Bếp", "Hàng đợi bếp (backend)", "hang doi bep", B+"order/OrderService.java", r"public List<KitchenTicket> kitchenQueue\(", "OrderService.kitchenQueue"),
 ("Bếp", "Đổi trạng thái món theo đúng thứ tự", "doi trang thai", B+"order/OrderService.java", r"public KitchenTicket moveStatus\(", "OrderService.moveStatus"),
 ("Bếp", "Luật chuyển trạng thái món", "trang thai mon", B+"order/OrderItemStatus.java", r"public static boolean canMove\(", "OrderItemStatus.canMove"),

 ("Kho", "Số phần còn đặt được (trừ phần chờ duyệt)", "so phan con lai", B+"inventory/InventoryService.java", r"public Map<String, Integer> portionsLeft\(", "InventoryService.portionsLeft"),
 ("Kho", "Từ chối khi kho không đủ, báo tên món", "kho khong du", B+"inventory/InventoryService.java", r"public void requireStock\(", "InventoryService.requireStock"),
 ("Kho", "Ghi sổ kho theo món: duyệt thì trừ, huỷ thì cộng trả", "tru kho, cong tra", B+"inventory/InventoryService.java", r"public void syncStock\(", "InventoryService.syncStock"),
 ("Kho", "Cầu nối đơn hàng ↔ kho (thử lại khi lỗi)", "tru kho khi duyet", B+"order/OrderStockService.java", r"void syncStock\(AuthUser", "OrderStockService.syncStock"),
 ("Kho", "Khách huỷ món đã duyệt thì cộng trả", "khach huy cong tra", B+"order/OrderStockService.java", r"public void syncStockForGuest\(", "OrderStockService.syncStockForGuest"),
 ("Kho", "Báo các bàn tải lại thực đơn khi số phần đổi", "bao het phan", B+"inventory/InventoryService.java", r"public void notifyPortionsChanged\(", "InventoryService.notifyPortionsChanged"),

 ("Thông báo, chuông", "Tiếng chuông, mở âm thanh lần bấm đầu", "chuong, am thanh", A+"shared/bell.ts", r"export function playBell", "bell.playBell"),
 ("Thông báo, chuông", "Chuông ở mọi trang: đơn mới, món xong, khách gọi", "chuong moi trang", A+"features/notifications/useNotifications.ts", r"RINGING\.includes", "useNotifications"),
 ("Thông báo, chuông", "Nút chuông thông báo", "nut chuong", A+"features/notifications/NotificationBell.tsx", r"export default function NotificationBell", "NotificationBell"),
 ("Thông báo, chuông", "Tạo thông báo (backend)", "tao thong bao", B+"tasknotif/TaskNotifService.java", r"public TaskNotif add\(", "TaskNotifService.add"),
 ("Thông báo, chuông", "Phát sự kiện đơn hàng (chỗ duy nhất)", "su kien don", B+"order/OrderEvents.java", r"public void send\(String event, Order order, String", "OrderEvents.send"),

 ("Gọi nhân viên", "Nút gọi nhân viên (app khách)", "goi nhan vien", C+"features/call-staff/CallStaffButton.tsx", r"const handleCallStaff", "CallStaffButton.handleCallStaff"),
 ("Gọi nhân viên", "Gọi nhân viên (backend)", "goi nhan vien", B+"customer/CustomerService.java", r"public Map<String, Object> callStaff\(", "CustomerService.callStaff"),
 ("Gọi nhân viên", "Bảng khách gọi trên admin", "khach goi", A+"features/notifications/StaffCallAlerts.tsx", r"export default function StaffCallAlerts", "StaffCallAlerts"),

 ("Bàn", "Chuyển bàn (backend)", "chuyen ban", B+"customer/TableTransferService.java", r"public Result transfer\(", "TableTransferService.transfer"),
 ("Bàn", "Nút Chuyển bàn / Giải phóng bàn (admin)", "chuyen ban, giai phong", A+"features/tables/components/TableStatusDetailPanel.tsx", r"Chuyển bàn", "TableStatusDetailPanel"),
 ("Bàn", "Giữ / giải phóng bàn (backend)", "giai phong ban", B+"table/TableService.java", r"public TableResponse availability\(", "TableService.availability"),

 ("Thanh toán", "Xem hoá đơn (app khách)", "hoa don", C+"features/payment/BillDialog.tsx", r"export default function BillDialog", "BillDialog"),
 ("Thanh toán", "Chọn cách thanh toán (app khách)", "thanh toan", C+"features/payment/CheckoutDialog.tsx", r"const handleContinue", "CheckoutDialog.handleContinue"),
 ("Thanh toán", "Lấy hoá đơn tạm tính (app khách)", "lay hoa don", C+"features/payment/bill.service.ts", r"export const getCustomerBill", "getCustomerBill"),
 ("Thanh toán", "Hoá đơn tạm tính của bàn (backend)", "hoa don tam tinh", B+"customer/CustomerBillService.java", r"UC-C03 View Bill", "CustomerBillService"),
 ("Thanh toán", "Trạng thái thanh toán trên trang Đơn hàng", "trang thai thanh toan", C+"features/payment/useOrderPayment.ts", r"export function useOrderPayment", "useOrderPayment"),
 ("Thanh toán", "Gọi API thanh toán online, VietQR (WF3 - Tùng)", "thanh toan online, vietqr", C+"features/payment/payment.service.ts", r"export const createCustomerOnlinePayment", "createCustomerOnlinePayment"),
 ("Thanh toán", "Thanh toán online (backend, WF3 - Tùng)", "thanh toan online", B+"customer/CustomerPaymentService.java", r"public Map<String, Object> payOnline\(", "CustomerPaymentService.payOnline"),
 ("Thanh toán", "Trả tiền xong: đóng phiên bàn, giải phóng bàn (WF3)", "dong phien, tra tien xong", B+"customer/GuestPaymentHandoff.java", r"class GuestPaymentHandoff", "GuestPaymentHandoff"),
 ("Thanh toán", "Trả tiền xong: đánh dấu đơn đã thanh toán (WF3)", "don da thanh toan", B+"order/OrderPaymentHandoff.java", r"class OrderPaymentHandoff", "OrderPaymentHandoff"),
 ("Thanh toán", "Tài khoản ngân hàng hiện cho khách (VietQR)", "tai khoan ngan hang", B+"customer/PublicBankAccount.java", r"public record PublicBankAccount", "PublicBankAccount"),
 ("Thanh toán", "Khoá theo phiên bàn: sửa đơn và thanh toán không chạy chồng (WF3 dùng chung)", "khoa phien ban", B+"customer/SessionMutationLock.java", r"public final class SessionMutationLock", "SessionMutationLock"),

 ("Khách vào bàn", "Các trang của app khách (đường dẫn)", "cac trang, route", C+"App.tsx", r"export default function App", "App"),
 ("Khách vào bàn", "Điểm bắt đầu app khách (socket, router, toast, ngôn ngữ)", "diem bat dau", C+"main.tsx", r"createRoot\(", "main.tsx"),
 ("Khách vào bàn", "Đọc bàn từ link QR, tải tên bàn", "doc link qr", C+"features/guest/useCustomerSession.ts", r"export const useCustomerSession", "useCustomerSession"),
 ("Khách vào bàn", "Gọi API nhập tên, lưu phiên khách vào máy", "luu phien khach", C+"features/guest/customer-auth.service.ts", r"export const createCustomerGuest", "createCustomerGuest"),
 ("Khách vào bàn", "Phiên khách (tên + token), đổi bàn theo Staff", "phien khach, token", C+"features/guest/useCustomerGuestAuth.ts", r"export const useCustomerGuestAuth", "useCustomerGuestAuth"),
 ("Khách vào bàn", "Khung trang: chưa nhập tên thì hiện màn nhập tên", "khung trang", C+"shared/GuestLayout.tsx", r"export default function GuestLayout", "GuestLayout"),
 ("Khách vào bàn", "Dữ liệu chung app khách (giỏ, đơn, thực đơn, bàn)", "du lieu chung", C+"shared/useGuestApp.ts", r"export const useGuestApp", "useGuestApp"),
 ("Khách vào bàn", "Thanh dưới: Thực đơn / Đơn hàng / Giỏ hàng", "thanh duoi, tab", C+"shared/BottomNav.tsx", r"export default function BottomNav", "BottomNav"),
 ("Khách vào bàn", "Chuyển giữa các trang của khách", "chuyen trang", C+"shared/useGuestNavigation.ts", r"export const useGuestNavigation", "useGuestNavigation"),
 ("Khách vào bàn", "Lấy tên nhà hàng, bàn (gọi API)", "api nha hang", C+"shared/restaurant.service.ts", r"export const getCustomerRestaurantBranch", "getCustomerRestaurantBranch"),
 ("Khách vào bàn", "Cài đặt ngôn ngữ (mặc định tiếng Việt)", "cai dat ngon ngu", C+"i18n/config.ts", r"supportedLngs", "i18n/config.ts"),
 ("Khách vào bàn", "Mã mặc định, ảnh món dự phòng, tên tab", "hang so, mac dinh", C+"shared/constants.ts", r"export const DEFAULT_RESTAURANT_ID", "constants.ts"),
 ("Khách vào bàn", "Kiểu dữ liệu: món, giỏ, đơn, trạng thái món", "kieu du lieu", C+"shared/types.ts", r"export interface MenuItem", "types.ts"),
 ("Khách vào bàn", "Tạo token khách (JWT)", "token khach", B+"customer/GuestTokenService.java", r"public String generate\(", "GuestTokenService.generate"),
 ("Khách vào bàn", "Bắt buộc token khách, phiên bàn còn mở", "kiem tra token", B+"customer/GuestAuthInterceptor.java", r"public class GuestAuthInterceptor", "GuestAuthInterceptor"),
 ("Khách vào bàn", "Danh sách API cần token khách", "api can token", B+"customer/CustomerWebConfig.java", r"addPathPatterns", "CustomerWebConfig"),
 ("Khách vào bàn", "Khách đang gọi API (id, tên, phiên)", "khach dang goi", B+"customer/GuestPrincipal.java", r"public record GuestPrincipal", "GuestPrincipal"),
 ("Khách vào bàn", "Mọi API của khách (controller)", "api khach", B+"customer/CustomerController.java", r"public ResponseEntity<Map<String, Object>> createGuest\(", "CustomerController"),

 ("Giỏ hàng", "Gọi API giỏ chung (thêm, đổi số lượng, xoá)", "api gio", C+"features/cart/cart.service.ts", r"export const addSharedCartItem", "cart.service.ts"),

 ("Thực đơn", "Trang chi tiết món (ảnh, nguyên liệu, nút thêm)", "chi tiet mon", C+"features/menu/MenuDetailPage.tsx", r"export default function MenuDetailPage", "MenuDetailPage"),

 ("Đơn của khách", "Gọi API đơn của khách (đặt, sửa, xoá món, đã nhận)", "api don khach", C+"features/orders/order.service.ts", r"export const createCustomerOrder", "order.service.ts"),
 ("Đơn của khách", "Thẻ một đơn, nút \"Sửa đơn\"", "the don, sua don", C+"features/orders/OrderCard.tsx", r"export default function OrderCard", "OrderCard"),
 ("Đơn của khách", "Nút \"Đã nhận\" (app khách)", "nut da nhan", C+"features/orders/OrderItemRow.tsx", r"const confirmReceived", "OrderItemRow.confirmReceived"),
 ("Đơn của khách", "Nút \"Báo món sai\"", "bao mon sai", C+"features/orders/OrderItemRow.tsx", r"const reportWrongItem", "OrderItemRow.reportWrongItem"),
 ("Đơn của khách", "Lưu sửa đơn, nút thùng rác", "luu sua don", C+"features/orders/useOrderEdit.ts", r"export function useOrderEdit", "useOrderEdit"),

 ("Staff duyệt đơn", "Hàm gọi API đơn hàng của admin (duyệt, sửa, huỷ, bếp)", "api don admin", A+"features/orders/orderService.ts", r"export const orderService", "orderService"),
 ("Staff duyệt đơn", "Nghe socket để tải lại danh sách đơn", "nghe socket admin", A+"features/orders/orderService.ts", r"export function useOrderEvents", "useOrderEvents"),
 ("Staff duyệt đơn", "Chọn chi nhánh đang làm việc", "chon chi nhanh", A+"features/orders/components/BranchPicker.tsx", r"export function useWorkingBranch", "useWorkingBranch"),
 ("Staff duyệt đơn", "Mọi API đơn hàng phía nhà hàng (controller)", "api don hang", B+"order/OrderController.java", r"public class OrderController", "OrderController"),
 ("Staff duyệt đơn", "Kiểm tra người đăng nhập được làm ở chi nhánh này", "quyen chi nhanh", B+"order/BranchAccess.java", r"public Branch check\(", "BranchAccess.check"),

 ("Gọi nhân viên", "Gọi API gọi nhân viên", "api goi nhan vien", C+"features/call-staff/call-staff.service.ts", r"export const callStaff", "callStaff"),
 ("Gọi nhân viên", "Gọi nhân viên và đếm ngược chờ lần sau", "dem nguoc goi", C+"features/call-staff/useCallStaffRequest.ts", r"export function useCallStaffRequest", "useCallStaffRequest"),
 ("Gọi nhân viên", "Chặn gọi liên tục (mỗi phiên 1 lần / khoảng chờ)", "chan goi lien tuc", B+"customer/CallStaffThrottle.java", r"public void acquire\(", "CallStaffThrottle.acquire"),
 ("Gọi nhân viên", "Loại yêu cầu: khăn ướt, thêm nước, hỗ trợ, trả tiền mặt", "loai yeu cau", B+"customer/CallStaffType.java", r"public enum CallStaffType", "CallStaffType"),
 ("Gọi nhân viên", "Gộp các lần khách gọi cùng bàn (admin)", "gop cuoc goi", A+"features/notifications/notification.ts", r"export function openCalls", "openCalls"),

 ("Thông báo, chuông", "Kết nối socket của app khách", "socket khach", C+"shared/SocketContext.tsx", r"export const SocketProvider", "SocketProvider"),
 ("Thông báo, chuông", "Danh sách sự kiện socket khách nghe, hàm nghe", "su kien socket", C+"shared/socket.ts", r"export const CUSTOMER_SOCKET_EVENTS", "socket.ts"),
 ("Thông báo, chuông", "Gắn token khách vào mọi API, hết hạn thì về màn nhập tên", "gan token api", C+"shared/api.ts", r"interceptors\.request", "api.ts"),

 ("Bàn", "API nút Chuyển bàn (controller)", "api chuyen ban", B+"customer/TableTransferController.java", r"public class TableTransferController", "TableTransferController"),

 ("Dữ liệu", "Đơn hàng (collection `orders`), tính lại tổng tiền", "don hang, tong tien", B+"order/Order.java", r"public void recalculate\(", "Order.recalculate"),
 ("Dữ liệu", "Món trong đơn (`orderitems`), chỉ sửa khi chưa nấu", "mon trong don", B+"order/OrderItem.java", r"public void requireEditable\(", "OrderItem.requireEditable"),
 ("Dữ liệu", "Truy vấn đơn hàng", "truy van don", B+"order/OrderRepository.java", r"public interface OrderRepository", "OrderRepository"),
 ("Dữ liệu", "Truy vấn món trong đơn", "truy van mon", B+"order/OrderItemRepository.java", r"public interface OrderItemRepository", "OrderItemRepository"),
 ("Dữ liệu", "Phiên ngồi bàn (`guestsessions`)", "phien ngoi ban", B+"customer/GuestSession.java", r"public class GuestSession", "GuestSession"),
 ("Dữ liệu", "Truy vấn phiên bàn", "truy van phien", B+"customer/GuestSessionRepository.java", r"public interface GuestSessionRepository", "GuestSessionRepository"),
 ("Dữ liệu", "Khách tại bàn (`guests`)", "khach tai ban", B+"customer/Guest.java", r"public class Guest", "Guest"),
 ("Dữ liệu", "Truy vấn khách", "truy van khach", B+"customer/GuestRepository.java", r"public interface GuestRepository", "GuestRepository"),
 ("Dữ liệu", "Giỏ chung (`sessioncarts`)", "gio chung du lieu", B+"customer/SessionCart.java", r"public class SessionCart", "SessionCart"),
 ("Dữ liệu", "Truy vấn giỏ chung", "truy van gio", B+"customer/SessionCartRepository.java", r"public interface SessionCartRepository", "SessionCartRepository"),
]

def line_of(path, pattern):
    text = (ROOT / path).read_text(encoding="utf-8").splitlines()
    hits = [i + 1 for i, l in enumerate(text) if re.search(pattern, l)]
    if not hits:
        sys.exit(f"Khong thay '{pattern}' trong {path}")
    return hits[0]

out = ["# Tìm code nhanh (WF4 và kho)", "",
       "Mở file này bằng `Ctrl+P` → gõ `TIM`. Bấm `Ctrl+F`, gõ tiếng Việt có dấu (vd \"duyệt đơn\"), rồi **Ctrl + bấm** vào link để nhảy tới đúng dòng.",
       "Cột *Gõ nhanh* là chữ không dấu để tìm trong code bằng `Ctrl+Shift+F` (comment trong code viết không dấu). Tên hàm thì gõ vào `Ctrl+T`.", "",
       "Số dòng do `python scripts/tim-code.py` tự tính; code đổi thì chạy lại lệnh đó.", ""]
order = list(dict.fromkeys(e[0] for e in E))  # nhom theo thu tu xuat hien dau tien
out += ["Nhóm: " + " · ".join(f"[{g}](#{g.lower().replace(' ', '-').replace(',', '')})" for g in order), ""]
for g in order:
  out += ["", f"## {g}", "", "| Việc | Code | Gõ nhanh |", "|---|---|---|"]
  for _, what, keys, path, pat, name in (e for e in E if e[0] == g):
    n = line_of(path, pat)
    out.append(f"| {what} | [`{name}`](../{path}#L{n}) `{pathlib.PurePosixPath(path).name}:{n}` | {keys} |")
out += ["", "## Phím tắt VS Code", "", "| Muốn | Bấm |", "|---|---|",
        "| Mở file theo tên | `Ctrl+P` |", "| Tìm hàm, class cả dự án | `Ctrl+T` |", "| Tìm hàm trong file đang mở | `Ctrl+Shift+O` |",
        "| Tìm chữ trong mọi file | `Ctrl+Shift+F` |", "| Nhảy tới định nghĩa | `F12` |", "| Xem hàm được gọi ở đâu | `Shift+F12` |", "| Quay lại chỗ vừa đứng | `Alt+←` |", ""]
(ROOT / "docs/TIM-CODE.md").write_text("\n".join(out), encoding="utf-8")
print(f"Da ghi docs/TIM-CODE.md ({len(E)} muc)")
