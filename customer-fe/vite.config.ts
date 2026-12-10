import { defineConfig, type ProxyOptions } from "vite";
import tailwindcss from "@tailwindcss/vite";
import react from "@vitejs/plugin-react";
import path from "path";

// https://vite.dev/config/
const backendUrl = process.env.BACKEND_URL || "http://localhost:3800";

export default defineConfig({
  plugins: [react(), tailwindcss()],
  server: {
    // Cho phép mở trang dev qua Cloudflare Tunnel (link *.trycloudflare.com) để quét QR bằng điện thoại.
    allowedHosts: [".trycloudflare.com"],
    // Chuyển /api và /socket.io sang backend: điện thoại chỉ cần 1 link (customer-fe), không cần tunnel backend.
    // Bỏ header Origin để backend coi đây là request cùng máy, không cần sửa CORS_ORIGINS.
    proxy: Object.fromEntries(
      ["/api", "/socket.io"].map((route) => [
        route,
        {
          target: backendUrl,
          ws: route === "/socket.io",
          configure: (proxy) => {
            proxy.on("proxyReq", (req) => req.removeHeader("origin"));
            proxy.on("proxyReqWs", (req) => req.removeHeader("origin"));
          },
        } satisfies ProxyOptions,
      ]),
    ),
  },
  resolve: {
    alias: {
      "@": path.resolve(__dirname, "./src"),
    },
  },
});
