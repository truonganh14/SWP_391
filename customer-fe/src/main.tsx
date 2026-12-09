import { StrictMode } from "react";
import { createRoot } from "react-dom/client";
import { Toaster } from "react-hot-toast";
import { BrowserRouter } from "react-router-dom";

import Routers from "@/routes";
import { SocketProvider } from "@/contexts/SocketContext";

import "@/styles/index.css";
import "@/i18n/config";

createRoot(document.getElementById("root")!).render(
  <StrictMode>
    <SocketProvider>
      <BrowserRouter>
        <Routers />
        <Toaster />
      </BrowserRouter>
    </SocketProvider>
  </StrictMode>,
);
