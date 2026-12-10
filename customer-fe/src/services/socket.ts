import { io, Socket } from "socket.io-client";

const trimTrailingSlash = (value: string) => value.trim().replace(/\/+$/, "");

const resolveSocketUrl = () => {
  if (import.meta.env.VITE_WF5_DEV_PROXY === "true") return window.location.origin;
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
export default socketService;
