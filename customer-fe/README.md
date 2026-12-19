# customer-fe: giao diện gọi món cho khách

Ứng dụng web khách mở bằng cách quét QR tại bàn: nhập tên, xem thực đơn, thêm món vào giỏ chung của bàn, đặt món, theo dõi món, gọi nhân viên và thanh toán. Khách không cần tài khoản; backend cấp `guestToken` gắn với phiên bàn.

Quy ước tổ chức thư mục cho cả hai frontend: [`docs/FRONTEND_STRUCTURE.md`](../docs/FRONTEND_STRUCTURE.md).

## Công nghệ

React 19, TypeScript, Vite 7, React Router 7, Axios, Socket.IO Client, i18next (tiếng Việt, tiếng Anh), Tailwind CSS 4, Radix UI, Lucide, react-hot-toast. Yêu cầu Node.js `20.19+` hoặc `22.12+`.

## Chạy

```powershell
npm install
npm run dev      # http://localhost:5173
npm run lint
npm run build
```

Backend phải chạy ở `http://localhost:3800`. Dev server tự chuyển `/api` và `/socket.io` sang backend (xem `server.proxy` trong `vite.config.ts`; đổi địa chỉ backend bằng biến `BACKEND_URL`). Quét QR bằng điện thoại khi dev: chạy `scripts\qr-tunnel.ps1` ở gốc repo.

## Biến môi trường

Copy `.env.example` thành `.env`:

| Biến | Mặc định | Ý nghĩa |
|---|---|---|
| `VITE_APP_API` | `/api` | Gốc REST API; để `/api` thì đi qua proxy của dev server |
| `VITE_APP_SOCKET_URL` | (trống) | Địa chỉ Socket.IO; để trống thì dùng cùng origin |
| `VITE_APP_ENV` | `development` | Môi trường chạy |

## Cấu trúc thư mục

Chia theo **tính năng** (feature-based): code của một màn nằm chung một thư mục trong `src/features/`; thư mục ở gốc `src/` chỉ chứa thứ dùng chung toàn app.

```text
src/
├─ main.tsx                 Khởi động: SocketProvider, BrowserRouter, Toaster, i18n
├─ routes/index.tsx         Khai báo route (đường dẫn lấy từ constants/url.ts)
├─ features/
│  ├─ home/                 Tính năng chính: thực đơn, giỏ, đơn, thanh toán, gọi nhân viên
│  │  ├─ index.tsx          Trang Home
│  │  ├─ components/        Mỗi component một thư mục: MenuItemCard,
│  │  │                     BillDialog, CallStaffButton, GuestAuthScreen
│  │  ├─ hooks/             useCart, useCustomerOrders, usePlaceOrder, useCustomerGuestAuth…
│  │  ├─ services/          Gọi API theo nghiệp vụ: order, cart, bill, payment, menu,
│  │  │                     customer-auth, customer-socket…
│  │  ├─ context/           HomeFeatureContext: trạng thái dùng chung giữa các trang khách
│  │  ├─ layouts/           HomeShell
│  │  └─ types/ utils/ constants/
│  ├─ cart/                 Trang /cart: giỏ chung, nút Đặt món
│  ├─ orders/               Trang /orders: OrderCard, OrderItemRow, EditOrderDialog, CheckoutDialog
│  └─ menu-detail/          Trang chi tiết món
├─ components/              Dùng chung toàn app: Header, BottomNav, LanguageToggle
├─ services/                Hạ tầng: api.ts (Axios, gắn guestToken), socket.ts
├─ contexts/  hooks/        SocketContext, useSocket
├─ constants/               env.ts, url.ts, tab.ts
├─ i18n/                    config.ts, locales/vi, locales/en
├─ styles/                  index.css (Tailwind)
└─ types/                   Kiểu dùng chung
```

Import trong `src/` dùng alias `@/` (ví dụ `@/features/home/services/order.service`).

**Muốn sửa gì thì mở đâu:**

| Việc | Mở |
|---|---|
| Đặt món, sửa / huỷ món của khách | `features/home/hooks/usePlaceOrder.ts`, `features/home/services/order.service.ts`, `features/orders/` |
| Giỏ hàng chung của bàn | `features/home/hooks/useCart.ts`, `features/home/services/cart.service.ts` |
| Thanh toán, hoá đơn | `features/home/components/BillDialog/`, `features/home/services/payment.service.ts`, `bill.service.ts` |
| Khách nhập tên vào bàn | `features/home/components/GuestAuthScreen/`, `features/home/hooks/useCustomerGuestAuth.ts` |
| Nhận sự kiện realtime | `features/home/services/customer-socket.service.ts`, `contexts/SocketContext.tsx` |
| Thêm câu dịch | `i18n/locales/vi`, `i18n/locales/en` |
