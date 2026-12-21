// Diem bat dau app khach: gan socket, router, thong bao (toast), ngon ngu roi ve App.
import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { Toaster } from "react-hot-toast";
import { BrowserRouter } from "react-router-dom";

import { SocketProvider } from "@/shared/SocketContext";
import "@/styles/index.css";
import "@/i18n/config";
import App from "./App";

createRoot(document.getElementById("root")!).render(
  <StrictMode>
    <SocketProvider>
      <BrowserRouter>
        <App />
        <Toaster />
      </BrowserRouter>
    </SocketProvider>
  </StrictMode>,
);
