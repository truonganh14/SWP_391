import { defineConfig, loadEnv, type ProxyOptions } from "vite";
import tailwindcss from "@tailwindcss/vite";
import react from "@vitejs/plugin-react";
import path from "path";

// https://vite.dev/config/
export default defineConfig(({ mode }) => {
  const { WF5_DEV_API_TARGET } = loadEnv(mode, process.cwd(), "WF5_DEV_");
  const proxy: Record<string, string | ProxyOptions> | undefined = WF5_DEV_API_TARGET
    ? Object.fromEntries(["/auth", "/api", "/socket.io"].map((route) => [
      route,
      {
        target: WF5_DEV_API_TARGET,
        ws: route === "/socket.io",
        configure: (server) => {
          server.on("proxyReq", (request) => request.removeHeader("origin"));
        },
      } satisfies ProxyOptions,
    ]))
    : undefined;

  return {
    plugins: [react(), tailwindcss()],
    server: { proxy },
    build: {
      rollupOptions: {
        input: {
          customer: path.resolve(__dirname, "index.html"),
          payments: path.resolve(__dirname, "wf5.html"),
        },
      },
    },
    resolve: {
      alias: {
        "@": path.resolve(__dirname, "./src"),
      },
    },
  };
});
