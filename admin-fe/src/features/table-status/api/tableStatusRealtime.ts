import { apiBase } from "../../../shared/api/auth";
import type { TableStatusEvent } from "./tableStatus";

export type RealtimeConnectionState = "connecting" | "connected" | "reconnecting" | "disconnected" | "error";

export interface WebSocketLike {
  readyState: number;
  onopen: ((event: never) => void) | null;
  onmessage: ((event: MessageEvent) => void) | null;
  onerror: ((event: never) => void) | null;
  onclose: ((event: never) => void) | null;
  send(data: string): void;
  close(code?: number, reason?: string): void;
}

export type WebSocketFactory = (url: string) => WebSocketLike;

export interface StompFrame {
  command: string;
  headers: Record<string, string>;
  body: string;
}

const WS_OPEN = 1;
const HEARTBEAT_MS = 10_000;
const INITIAL_RECONNECT_MS = 1_000;
const MAX_RECONNECT_MS = 15_000;

export function tableStatusWsUrl(httpBase = apiBase) {
  const url = new URL(httpBase);
  url.protocol = url.protocol === "https:" ? "wss:" : "ws:";
  url.pathname = `${url.pathname.replace(/\/+$/, "")}/ws/table-status`;
  url.search = "";
  url.hash = "";
  return url.href;
}

export function branchStatusTopic(branchId: string) {
  return `/topic/branches/${branchId}/table-status`;
}

export function encodeStompFrame(command: string, headers: Record<string, string> = {}, body = "") {
  const lines = [command];
  for (const [key, value] of Object.entries(headers)) {
    lines.push(`${key}:${value}`);
  }
  return `${lines.join("\n")}\n\n${body}\0`;
}

export function parseStompFrames(chunk: string, carry = ""): { frames: StompFrame[]; remaining: string } {
  const combined = carry + chunk;
  const frames: StompFrame[] = [];
  let cursor = 0;

  while (cursor < combined.length) {
    while (cursor < combined.length && (combined[cursor] === "\n" || combined[cursor] === "\r")) {
      cursor++;
    }
    if (cursor >= combined.length) {
      return { frames, remaining: "" };
    }
    const nullIndex = combined.indexOf("\0", cursor);
    if (nullIndex === -1) {
      return { frames, remaining: combined.slice(cursor) };
    }
    const raw = combined.slice(cursor, nullIndex);
    cursor = nullIndex + 1;

    const normalized = raw.replace(/\r\n/g, "\n");
    const splitAt = normalized.indexOf("\n\n");
    const head = splitAt === -1 ? normalized : normalized.slice(0, splitAt);
    const body = splitAt === -1 ? "" : normalized.slice(splitAt + 2);
    const headLines = head.split("\n");
    const command = headLines[0]?.trim();
    if (!command) continue;

    const headers: Record<string, string> = {};
    for (let i = 1; i < headLines.length; i++) {
      const colon = headLines[i].indexOf(":");
      if (colon > 0) {
        const key = headLines[i].slice(0, colon);
        const value = headLines[i].slice(colon + 1);
        if (!Object.hasOwn(headers, key)) headers[key] = value;
      }
    }
    frames.push({ command, headers, body });
  }
  return { frames, remaining: "" };
}

export interface RealtimeClientOptions {
  token: string;
  wsUrl?: string;
  webSocketFactory?: WebSocketFactory;
  onStatusChange: (status: RealtimeConnectionState) => void;
  onEvent: (event: TableStatusEvent) => void;
  onReconnected: (branchId: string) => void;
  onAuthError: () => void;
  onAccessError: (message: string) => void;
}

/**
 * Single-connection STOMP 1.2 over WebSocket client for WF2-10 (/ws/table-status).
 * Supports clean branch switching (UNSUBSCRIBE -> SUBSCRIBE), bounded exponential reconnect,
 * duplicate subscription prevention, and strict lifecycle cleanup.
 */
export class TableStatusRealtimeClient {
  private readonly token: string;
  private readonly wsUrl: string;
  private readonly createSocket: WebSocketFactory;
  private readonly onStatusChange: (status: RealtimeConnectionState) => void;
  private readonly onEvent: (event: TableStatusEvent) => void;
  private readonly onReconnected: (branchId: string) => void;
  private readonly onAuthError: () => void;
  private readonly onAccessError: (message: string) => void;

  private socket: WebSocketLike | null = null;
  private stompConnected = false;
  private hasConnectedOnce = false;
  private disposed = false;
  private targetBranchId: string | null = null;
  private activeSub: { id: string; branchId: string } | null = null;
  private subCounter = 0;
  private reconnectAttempts = 0;
  private reconnectTimer: ReturnType<typeof setTimeout> | null = null;
  private heartbeatTimer: ReturnType<typeof setInterval> | null = null;
  private buffer = "";

  constructor(options: RealtimeClientOptions) {
    this.token = options.token;
    this.wsUrl = options.wsUrl ?? tableStatusWsUrl();
    this.createSocket = options.webSocketFactory ?? ((url) => new WebSocket(url));
    this.onStatusChange = options.onStatusChange;
    this.onEvent = options.onEvent;
    this.onReconnected = options.onReconnected;
    this.onAuthError = options.onAuthError;
    this.onAccessError = options.onAccessError;
  }

  subscribeBranch(branchId: string) {
    if (this.disposed) return;
    const previousBranch = this.targetBranchId;
    this.targetBranchId = branchId;

    if (!this.socket) {
      this.openSocket(false);
      return;
    }

    if (this.stompConnected && this.socket.readyState === WS_OPEN) {
      if (this.activeSub && this.activeSub.branchId === branchId) {
        return;
      }
      if (this.activeSub && previousBranch !== branchId) {
        this.sendUnsubscribe(this.activeSub.id);
        this.activeSub = null;
      }
      this.sendSubscribe(branchId);
    }
  }

  unsubscribeAll() {
    this.targetBranchId = null;
    if (this.stompConnected && this.socket?.readyState === WS_OPEN && this.activeSub) {
      this.sendUnsubscribe(this.activeSub.id);
    }
    this.activeSub = null;
  }

  disconnect() {
    this.disposed = true;
    this.clearTimers();
    const sock = this.socket;
    this.socket = null;
    if (sock) {
      try {
        if (this.stompConnected && sock.readyState === WS_OPEN) {
          if (this.activeSub) {
            sock.send(encodeStompFrame("UNSUBSCRIBE", { id: this.activeSub.id }));
          }
          sock.send(encodeStompFrame("DISCONNECT"));
        }
      } catch {
        // Ignore transport errors while tearing down.
      }
      sock.onopen = null;
      sock.onmessage = null;
      sock.onerror = null;
      sock.onclose = null;
      try {
        sock.close(1000, "Client disconnect");
      } catch {
        // Ignore already-closed sockets.
      }
    }
    this.stompConnected = false;
    this.activeSub = null;
    this.buffer = "";
    this.onStatusChange("disconnected");
  }

  private openSocket(isReconnect: boolean) {
    if (this.disposed || this.socket) return;
    this.clearReconnectTimer();
    this.onStatusChange(isReconnect ? "reconnecting" : "connecting");

    let sock: WebSocketLike;
    try {
      sock = this.createSocket(this.wsUrl);
    } catch {
      this.scheduleReconnect();
      return;
    }
    this.socket = sock;
    this.buffer = "";
    this.stompConnected = false;
    this.activeSub = null;

    sock.onopen = () => {
      if (this.disposed || this.socket !== sock) return;
      const host = new URL(this.wsUrl).host;
      sock.send(encodeStompFrame("CONNECT", {
        "accept-version": "1.2,1.1",
        host,
        "heart-beat": `${HEARTBEAT_MS},${HEARTBEAT_MS}`,
        Authorization: `Bearer ${this.token}`,
      }));
    };

    sock.onmessage = (event) => {
      if (this.disposed || this.socket !== sock || typeof event.data !== "string") return;
      const { frames, remaining } = parseStompFrames(event.data, this.buffer);
      this.buffer = remaining;
      for (const frame of frames) {
        this.handleFrame(frame);
      }
    };

    sock.onerror = () => {
      // Close event handles cleanup and reconnect scheduling.
    };

    sock.onclose = () => {
      if (this.socket !== sock) return;
      this.clearHeartbeatTimer();
      this.socket = null;
      this.stompConnected = false;
      this.activeSub = null;
      this.buffer = "";
      if (!this.disposed) {
        this.scheduleReconnect();
      }
    };
  }

  private handleFrame(frame: StompFrame) {
    if (frame.command === "CONNECTED") {
      const wasReconnect = this.hasConnectedOnce;
      this.hasConnectedOnce = true;
      this.stompConnected = true;
      this.reconnectAttempts = 0;
      this.startHeartbeat();
      this.onStatusChange("connected");

      if (this.targetBranchId) {
        this.sendSubscribe(this.targetBranchId);
        if (wasReconnect) {
          this.onReconnected(this.targetBranchId);
        }
      }
      return;
    }

    if (frame.command === "MESSAGE") {
      if (!frame.body) return;
      try {
        const parsed = JSON.parse(frame.body) as TableStatusEvent;
        if (parsed && typeof parsed.eventId === "string" && typeof parsed.tableId === "string"
          && (!this.targetBranchId || parsed.branchId === this.targetBranchId)) {
          this.onEvent(parsed);
        }
      } catch {
        // Ignore malformed non-JSON messages safely.
      }
      return;
    }

    if (frame.command === "ERROR") {
      const detail = `${frame.headers.message ?? ""} ${frame.body ?? ""}`.trim();
      if (/UNAUTHORIZED|TOKEN_EXPIRED|INVALID_TOKEN|NOT_LOGGED_IN|USER_NOT_FOUND/i.test(detail)) {
        this.disconnect();
        this.onAuthError();
      } else if (/FORBIDDEN|ACCOUNT_BANNED|BRANCH_NOT_FOUND|403|404/i.test(detail)) {
        this.disposed = true;
        this.clearTimers();
        this.onStatusChange("error");
        this.onAccessError("Không có quyền theo dõi trạng thái bàn của chi nhánh này.");
        try {
          this.socket?.close(1008, "Access denied");
        } catch {
          // Ignore close errors.
        }
      }
    }
  }

  private sendSubscribe(branchId: string) {
    if (!this.socket || !this.stompConnected || this.socket.readyState !== WS_OPEN) return;
    if (this.activeSub?.branchId === branchId) return;
    if (this.activeSub) {
      this.sendUnsubscribe(this.activeSub.id);
    }
    const id = `ts-sub-${++this.subCounter}`;
    this.activeSub = { id, branchId };
    this.socket.send(encodeStompFrame("SUBSCRIBE", {
      id,
      destination: branchStatusTopic(branchId),
    }));
  }

  private sendUnsubscribe(subscriptionId: string) {
    if (!this.socket || this.socket.readyState !== WS_OPEN) return;
    this.socket.send(encodeStompFrame("UNSUBSCRIBE", { id: subscriptionId }));
  }

  private scheduleReconnect() {
    if (this.disposed || this.reconnectTimer) return;
    const delay = Math.min(MAX_RECONNECT_MS, INITIAL_RECONNECT_MS * (2 ** this.reconnectAttempts));
    this.reconnectAttempts = Math.min(this.reconnectAttempts + 1, 6);
    this.onStatusChange("reconnecting");
    this.reconnectTimer = setTimeout(() => {
      this.reconnectTimer = null;
      this.openSocket(true);
    }, delay);
  }

  private startHeartbeat() {
    this.clearHeartbeatTimer();
    this.heartbeatTimer = setInterval(() => {
      if (this.socket && this.stompConnected && this.socket.readyState === WS_OPEN) {
        try {
          this.socket.send("\n");
        } catch {
          // Close handler will manage reconnection.
        }
      }
    }, HEARTBEAT_MS);
  }

  private clearReconnectTimer() {
    if (this.reconnectTimer) {
      clearTimeout(this.reconnectTimer);
      this.reconnectTimer = null;
    }
  }

  private clearHeartbeatTimer() {
    if (this.heartbeatTimer) {
      clearInterval(this.heartbeatTimer);
      this.heartbeatTimer = null;
    }
  }

  private clearTimers() {
    this.clearReconnectTimer();
    this.clearHeartbeatTimer();
  }
}
