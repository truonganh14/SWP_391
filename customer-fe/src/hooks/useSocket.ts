import { useEffect, useRef } from "react";

import { useSocketContext } from "@/contexts/socket-ctx";
import { logCustomerSocket } from "@/features/home/services/customer-socket.service";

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

export const useSocketEmitter = () => {
  const { socket } = useSocketContext();

  const emit = <T = unknown>(eventName: string, data?: T) => {
    if (socket?.connected) {
      logCustomerSocket("emit " + eventName, data);
      socket.emit(eventName, data);
    } else {
      console.warn("Socket not connected, cannot emit event:", eventName);
    }
  };

  return { emit };
};
