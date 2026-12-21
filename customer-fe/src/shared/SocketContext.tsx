// Ket noi Socket.IO bang guest token cua khach. Doi token (khach vao/ra ban) thi ket noi lai.
// Cac man nghe su kien qua useSocketListener (socket.ts).
import { useEffect, useState, type ReactNode } from "react";
import { Socket } from "socket.io-client";

import { CUSTOMER_AUTH_CHANGED_EVENT } from "@/features/guest/useCustomerGuestAuth";
import { readCustomerAuthSession } from "@/features/guest/customer-auth.service";
import { socketService, SocketContext } from "./socket";

// Lay guest token dang luu de ket noi socket
const readToken = () => readCustomerAuthSession()?.accessToken ?? null;

// Ket noi socket cua khach, doi token thi ket noi lai
export const SocketProvider = ({ children }: { children: ReactNode }) => {
  const [token, setToken] = useState(readToken);
  const [socket, setSocket] = useState<Socket | null>(null);
  const [isConnected, setIsConnected] = useState(false);

  // Khach vao ban / roi ban (o tab nay hoac tab khac) -> doc lai token.
  useEffect(() => {
    const sync = () => setToken(readToken());
    window.addEventListener(CUSTOMER_AUTH_CHANGED_EVENT, sync);
    window.addEventListener("storage", sync);
    return () => {
      window.removeEventListener(CUSTOMER_AUTH_CHANGED_EVENT, sync);
      window.removeEventListener("storage", sync);
    };
  }, []);

  // Co token -> ket noi; het token -> ngat. Socket la he thong ben ngoai nen dong bo vao state o day.
  useEffect(() => {
    const active = token ? socketService.connect(token) : null;
    /* eslint-disable react-hooks/set-state-in-effect */
    setSocket(active);
    setIsConnected(Boolean(active?.connected));
    /* eslint-enable react-hooks/set-state-in-effect */
    if (!active) {
      socketService.disconnect();
      return;
    }

    const onConnect = () => setIsConnected(true);
    const onDisconnect = () => setIsConnected(false);
    active.on("connect", onConnect);
    active.on("disconnect", onDisconnect);
    active.on("connect_error", onDisconnect);
    if (!active.connected) active.connect();
    return () => {
      active.off("connect", onConnect);
      active.off("disconnect", onDisconnect);
      active.off("connect_error", onDisconnect);
    };
  }, [token]);

  useEffect(() => () => socketService.disconnect(), []);

  return <SocketContext.Provider value={{ socket, isConnected }}>{children}</SocketContext.Provider>;
};
