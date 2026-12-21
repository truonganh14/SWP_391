import { io, Socket } from "socket.io-client";
import { createContext, useContext, useEffect, useRef } from "react";

// Socket.IO cua khach: ket noi, ten su kien va hook nghe su kien (useSocketListener).

// Bo dau / cuoi dia chi
const trimTrailingSlash = (value: string) => value.trim().replace(/\/+$/, "");

// Dia chi socket server (tu .env hoac cung trang)
const resolveSocketUrl = () => {
  const socketUrl = trimTrailingSlash(import.meta.env.VITE_APP_SOCKET_URL || "");
  if (socketUrl) return socketUrl.replace(/\/api$/, "");

  const apiUrl = trimTrailingSlash(import.meta.env.VITE_APP_API || "");
  if (apiUrl) return apiUrl.replace(/\/api$/, "");

  return "http://localhost:3000";
};

const SOCKET_URL = resolveSocketUrl();

class SocketService {
  private socket: Socket | null = null;
  private authToken?: string;

  connect(token?: string) {
    const nextToken = token || undefined;

    if (!this.socket) {
      this.socket = io(SOCKET_URL, {
        autoConnect: false,
        reconnection: true,
        reconnectionAttempts: 5,
        reconnectionDelay: 1000,
        auth: { token: nextToken },
      });
      this.authToken = nextToken;
    } else if (this.authToken !== nextToken) {
      this.socket.auth = { token: nextToken };
      this.authToken = nextToken;

      if (this.socket.connected) {
        this.socket.disconnect().connect();
      }
    }

    return this.socket;
  }

  disconnect() {
    if (this.socket) {
      this.socket.disconnect();
      this.socket = null;
      this.authToken = undefined;
    }
  }
}

export const socketService = new SocketService();

export interface SocketContextType {
  socket: Socket | null;
  isConnected: boolean;
}

export const SocketContext = createContext<SocketContextType>({
  socket: null,
  isConnected: false,
});

// Lay ket noi socket hien tai
export const useSocketContext = () => useContext(SocketContext);

// Ten su kien socket khach can nghe (giong SocketEvents.java o backend) va vai ham doc payload.

export const CUSTOMER_SOCKET_EVENTS = {
  orderCreate: "order:create",
  orderUpdate: "order:update",
  orderConfirm: "order:confirm",
  orderCancel: "order:cancel",
  orderStatus: "order:status",
  orderPaid: "order:paid",
  sessionMoved: "session:moved",
  menuItemSoldOut: "menuItem:soldOut",
} as const;

/** Moi su kien lam don thay doi -> trang Don hang tai lai (xem useCustomerOrders). */
export const ORDER_CHANGED_EVENTS = [
  CUSTOMER_SOCKET_EVENTS.orderCreate,
  CUSTOMER_SOCKET_EVENTS.orderUpdate,
  CUSTOMER_SOCKET_EVENTS.orderConfirm,
  CUSTOMER_SOCKET_EVENTS.orderCancel,
  CUSTOMER_SOCKET_EVENTS.orderStatus,
] as const;

/** Nhan vien chuyen phien sang ban khac (BR4-30); sessionId la phien duoc chuyen. */
export type SessionMovedPayload = {
  sessionId: string;
  fromTableId: string;
  tableId: string;
  tableName: string;
};

/** Payload su kien thanh toan (WF5). */
export type CustomerPaymentSocketPayload = {
  tableId?: string;
  amount?: number | string;
  isSuccess?: boolean;
  success?: boolean;
  message?: string;
};

// Doc ket qua thanh toan tu su kien socket
export const getSocketPaymentResult = (payload: CustomerPaymentSocketPayload) => {
  const amount = Number(payload.amount);
  return {
    isSuccess: Boolean(payload.isSuccess ?? payload.success),
    amount: Number.isFinite(amount) ? amount : 0,
    message: payload.message ?? "",
  };
};

/** Su kien khong co tableId thi coi nhu cua ban minh. */
export const isPayloadForTable = (payload: { tableId?: string }, tableId: string) => (
  !payload.tableId || payload.tableId === tableId
);

// Ghi log socket khi dev
export const logCustomerSocket = (message: string, data?: unknown) => {
  if (!import.meta.env.DEV) return;
  console.info("[customer-socket] " + message, data ?? "");
};

/** Nghe 1 hoac nhieu su kien socket; tu go bo khi component bi huy. */
export const useSocketListener = <T = unknown>(
  eventNames: string | readonly string[],
  callback: (data: T, eventName: string) => void,
) => {
  const { socket } = useSocketContext();
  const callbackRef = useRef(callback);
  const key = typeof eventNames === "string" ? eventNames : eventNames.join(",");

  useEffect(() => {
    callbackRef.current = callback;
  });

  useEffect(() => {
    if (!socket) return;

    const names = key.split(",");
    const handlers = names.map((eventName) => {
      const handler = (data: T) => {
        logCustomerSocket("received " + eventName, data);
        callbackRef.current(data, eventName);
      };
      socket.on(eventName, handler);
      return [eventName, handler] as const;
    });

    return () => {
      handlers.forEach(([eventName, handler]) => socket.off(eventName, handler));
    };
  }, [socket, key]);

  return socket;
};
