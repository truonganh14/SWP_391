import { useEffect, useState, type ReactNode } from "react";
import { Socket } from "socket.io-client";
import { socketService } from "@/services/socket";
import { SocketContext } from "./socket-ctx";
import { useAppSelector } from "@/store";
import { CUSTOMER_AUTH_CHANGED_EVENT } from "@/features/home/hooks/useCustomerGuestAuth";
import { readCustomerAuthSession } from "@/features/home/services/customer-auth.service";
import { logCustomerSocket } from "@/features/home/services/customer-socket.service";

interface SocketProviderProps {
  children: ReactNode;
}

export const SocketProvider = ({ children }: SocketProviderProps) => {
  const { isAuthenticated, token } = useAppSelector((state) => state.auth);
  const [customerToken, setCustomerToken] = useState(() => readCustomerAuthSession()?.accessToken ?? null);
  const [socket, setSocket] = useState<Socket | null>(null);
  const [isConnected, setIsConnected] = useState(false);

  useEffect(() => {
    const syncCustomerToken = () => {
      setCustomerToken(readCustomerAuthSession()?.accessToken ?? null);
    };

    window.addEventListener(CUSTOMER_AUTH_CHANGED_EVENT, syncCustomerToken);
    window.addEventListener("storage", syncCustomerToken);

    return () => {
      window.removeEventListener(CUSTOMER_AUTH_CHANGED_EVENT, syncCustomerToken);
      window.removeEventListener("storage", syncCustomerToken);
    };
  }, []);

  useEffect(() => {
    const activeToken = customerToken || token;

    if ((!isAuthenticated && !customerToken) || !activeToken) {
      socketService.disconnect();
      setTimeout(() => {
        setSocket(null);
        setIsConnected(false);
      }, 0);
      return;
    }

    const activeSocket = socketService.connect(activeToken);
    const initialConnected = activeSocket.connected;
    setTimeout(() => {
      setSocket(activeSocket);
      setIsConnected(initialConnected);
    }, 0);

    function onConnect() {
      logCustomerSocket("connected", { id: activeSocket.id, usingCustomerToken: Boolean(customerToken) });
      setIsConnected(true);
    }

    function onDisconnect(reason: string) {
      logCustomerSocket("disconnected", { reason });
      setIsConnected(false);
    }

    function onConnectError(error: Error) {
      logCustomerSocket("connect_error", { message: error.message });
      setIsConnected(false);
    }

    activeSocket.on("connect", onConnect);
    activeSocket.on("disconnect", onDisconnect);
    activeSocket.on("connect_error", onConnectError);

    if (!activeSocket.connected) {
      activeSocket.connect();
    }

    return () => {
      activeSocket.off("connect", onConnect);
      activeSocket.off("disconnect", onDisconnect);
      activeSocket.off("connect_error", onConnectError);
    };
  }, [customerToken, isAuthenticated, token]);

  useEffect(() => {
    return () => {
      socketService.disconnect();
    };
  }, []);

  return (
    <SocketContext.Provider value={{ socket, isConnected }}>
      {children}
    </SocketContext.Provider>
  );
};
