// WF4 - Moi thu ve don hang ma admin-fe dung, trong 1 file:
//   1. Kieu du lieu + nhan trang thai
//   2. orderService: moi ham = 1 endpoint (backend: com/dineaura/order/OrderController.java)
//   3. useOrderEvents + playBell: nghe socket va rung chuong (backend phat o OrderEvents.java)
import { useEffect, useRef } from "react";
import { io } from "socket.io-client";
import { apiBase, authenticatedRequest } from "@/shared/auth";

export type ItemStatus = "pending" | "confirmed" | "cooking" | "ready" | "served" | "cancelled";

export interface OrderItem {
  _id: string;
  nameSnapshot: string;
  priceSnapshot: number;
  quantity: number;
  note?: string | null;
  status: ItemStatus;
  createdBy?: string;
  updatedBy?: string | null;
  createdAt?: string | null;
  updatedAt?: string | null;
  /** Luc khach bam "Da nhan" (BR4-21). */
  receivedAt?: string | null;
}

export interface OrderCard {
  orderId: string;
  tableId: string;
  tableName: string | null;
  createdAt: string;
  total: number;
  isPaid: boolean;
  note?: string | null;
  items: OrderItem[];
}

export interface KitchenTicket {
  orderItemId: string;
  orderId: string;
  tableName: string | null;
  name: string;
  quantity: number;
  note?: string | null;
  status: ItemStatus;
  orderedAt: string;
}

/** Chi tiet 1 don o man Lich su don (BR4-20). */
export interface OrderDetail extends OrderCard {
  subtotal: number;
  taxAmount: number;
  guests: string[];
}

/** Bo loc lich su don; de trong = khong loc. */
export interface HistoryFilter {
  tableId?: string;
  paid?: "" | "true" | "false";
  guest?: string;
}

export interface TableOption {
  id: string;
  name: string;
}

export interface HistoryPage {
  orders: OrderCard[];
  totalPages: number;
}

export const statusLabels: Record<ItemStatus, string> = {
  pending: "Chờ duyệt",
  confirmed: "Đã duyệt",
  cooking: "Đang nấu",
  ready: "Đã xong",
  served: "Đã phục vụ",
  cancelled: "Đã hủy",
};

export const money = (value: number) => value.toLocaleString("vi-VN") + "đ";
export const time = (iso: string) => new Date(iso).toLocaleTimeString("vi-VN", { hour: "2-digit", minute: "2-digit" });

/** Goi API, tra ve ca body { data, pagination... }; loi thi nem Error voi message tu backend. */
async function request(token: string, path: string, method = "GET", body?: unknown) {
  const response = await authenticatedRequest(path, token, {
    method,
    body: body === undefined ? undefined : JSON.stringify(body),
  });
  const json = await response.json().catch(() => null);
  if (!response.ok) throw new Error(json?.message || "Không thể kết nối máy chủ.");
  return json;
}

/** Chi lay phan "data" cua body. */
const call = async <T>(token: string, path: string, method = "GET", body?: unknown): Promise<T> =>
  (await request(token, path, method, body)).data as T;

const orders = (branchId: string) => `/api/branches/${branchId}/orders`;
const kitchen = (branchId: string) => `/api/branches/${branchId}/kitchen`;

export const orderService = {
  // --- Man "Don theo ban" (nhan vien) ---
  active: (token: string, branchId: string) =>
    call<OrderCard[]>(token, `${orders(branchId)}/active`),
  confirm: (token: string, branchId: string, orderId: string) =>
    call<OrderCard>(token, `${orders(branchId)}/${orderId}/confirm`, "PUT"),
  updateItem: (token: string, branchId: string, itemId: string, quantity: number) =>
    call<OrderCard>(token, `${orders(branchId)}/items/${itemId}`, "PUT", { quantity }),
  cancelItem: (token: string, branchId: string, itemId: string) =>
    call<OrderCard>(token, `${orders(branchId)}/items/${itemId}/cancel`, "PUT"),

  // --- Man "Lich su don" ---
  async history(token: string, branchId: string, date: string, page: number,
    filter: HistoryFilter = {}): Promise<HistoryPage> {
    const query = new URLSearchParams({ date, page: String(page), limit: "20" });
    if (filter.tableId) query.set("tableId", filter.tableId);
    if (filter.paid) query.set("paid", filter.paid);
    if (filter.guest?.trim()) query.set("guest", filter.guest.trim());
    const json = await request(token, `${orders(branchId)}?${query}`);
    return { orders: json.data, totalPages: json.pagination.totalPages };
  },
  detail: (token: string, branchId: string, orderId: string) =>
    call<OrderDetail>(token, `${orders(branchId)}/${orderId}`),
  /** Danh sach ban cua chi nhanh cho o loc (API cua WF2: GET /api/tables/?branchId=). */
  async tables(token: string, branchId: string): Promise<TableOption[]> {
    const groups = await call<{ tables: { id?: string; _id?: string; name: string }[] }[]>(
      token, `/api/tables/?branchId=${encodeURIComponent(branchId)}`);
    return groups.flatMap((group) => group.tables)
      .map((table) => ({ id: table.id ?? table._id ?? "", name: table.name }))
      .filter((table) => table.id)
      .sort((a, b) => a.name.localeCompare(b.name, "vi", { numeric: true }));
  },

  // --- Man hinh bep ---
  kitchenQueue: (token: string, branchId: string) =>
    call<KitchenTicket[]>(token, `${kitchen(branchId)}/items`),
  moveStatus: (token: string, branchId: string, itemId: string, status: ItemStatus) =>
    call<KitchenTicket>(token, `${kitchen(branchId)}/items/${itemId}/status`, "PUT", { status }),
};

// ---------------------------------------------------------------- realtime

/** Cac su kien lam thay doi danh sach don / mon. */
export const ORDER_EVENTS = [
  "order:create",       // khach vua dat mon
  "order:update",       // sua mon
  "order:confirm",      // nhan vien duyet don
  "order:cancel",       // huy mon
  "order:status",       // bep doi trang thai mon
  "order:paid",         // da thanh toan
];

/**
 * Ket noi socket bang token dang nhap; moi khi co su kien don hang thi goi onEvent(tenSuKien, duLieu).
 * Trang dung hook nay de tai lai danh sach -> man hinh luon cap nhat ma khong can F5.
 */
export function useOrderEvents(token: string, onEvent: (event: string, data: { status?: string }) => void) {
  const handler = useRef(onEvent);
  handler.current = onEvent;

  useEffect(() => {
    const socket = io(apiBase, { auth: { token } });
    for (const event of ORDER_EVENTS) {
      socket.on(event, (data) => handler.current(event, data ?? {}));
    }
    return () => { socket.disconnect(); };
  }, [token]);
}

// Dung chung 1 AudioContext: trinh duyet chi cho phat sau lan bam dau tien vao trang.
let sound: AudioContext | null = null;
const soundContext = () => (sound ??= new AudioContext());

/** Mo khoa am thanh o lan bam / go phim dau tien de chuong ve sau kem duoc (BR6-3). Tra ve ham go bo. */
export function unlockSound() {
  const unlock = () => {
    try { void soundContext().resume(); } catch { /* trinh duyet khong ho tro Web Audio */ }
  };
  window.addEventListener("pointerdown", unlock, { once: true });
  window.addEventListener("keydown", unlock, { once: true });
  return () => {
    window.removeEventListener("pointerdown", unlock);
    window.removeEventListener("keydown", unlock);
  };
}

/** Chuong bao ngan bang Web Audio (khong can file am thanh). */
export function playBell() {
  try {
    const audio = soundContext();
    if (audio.state === "suspended") void audio.resume();
    [0, 0.18].forEach((delay) => {
      const tone = audio.createOscillator();
      const volume = audio.createGain();
      tone.frequency.value = 880;
      volume.gain.setValueAtTime(0.25, audio.currentTime + delay);
      volume.gain.exponentialRampToValueAtTime(0.001, audio.currentTime + delay + 0.15);
      tone.connect(volume).connect(audio.destination);
      tone.start(audio.currentTime + delay);
      tone.stop(audio.currentTime + delay + 0.16);
    });
  } catch {
    // Trinh duyet chan am thanh khi chua tuong tac voi trang: bo qua.
  }
}
