# ADR-003: Quét QR bằng điện thoại khi dev qua một Cloudflare quick tunnel

| Mục | Nội dung |
|---|---|
| Trạng thái | **Accepted** (PR #14) |
| Ngày | 2026-12-10 |
| Liên quan | `scripts/qr-tunnel.ps1`, `customer-fe/vite.config.ts` |

## Bối cảnh

QR bàn chứa link `http://localhost:5173/...`; điện thoại không mở được `localhost` của laptop. Cách cũ cần hai tunnel (customer-fe và backend), sửa tay hai file env và `CORS_ORIGINS` mỗi lần link đổi.

## Phương án đã cân nhắc

| Phương án | Lý do không chọn |
|---|---|
| IP Wi-Fi của laptop | Mạng trường thường chặn các máy nói chuyện với nhau |
| Deploy thật (backend + 2 frontend) | Tốn thời gian, cần mỗi lần đổi code |
| Hai tunnel | Phải sửa env và CORS mỗi lần |

## Quyết định

Một tunnel cho cổng 5173. Dev server của `customer-fe` chuyển `/api` và `/socket.io` về backend (`BACKEND_URL`, mặc định `http://localhost:3800`), nên backend không cần thêm CORS. `scripts/qr-tunnel.ps1` ghi link vào `admin-fe/.env.development.local` để QR dùng link đó, tắt thì trả về localhost.

## Hệ quả

- Chỉ dùng khi dev; build production không đổi.
- Link đổi mỗi lần chạy script; laptop tắt là link chết. Demo cho hội đồng ở mạng khác vẫn dùng được.
