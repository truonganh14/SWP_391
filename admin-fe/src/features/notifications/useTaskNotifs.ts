import { useCallback, useEffect, useRef, useState } from "react";
import { io } from "socket.io-client";
import { apiBase, apiJson, AuthError } from "@/shared/auth";
import { playBell, unlockSound } from "@/features/orders/orderService";
import type { TaskNotif } from "./taskNotif";

/** Loai thong bao kem tieng chuong (BR4-26, BR6-3); ton kho thap chi hien, khong kem. */
const RINGING: TaskNotif["type"][] = ["CUSTOMER_CALL", "NEW_ORDER", "ORDER_READY"];

export interface TaskNotifs {
  items: TaskNotif[];
  now: number;
  error: string;
  reload: () => Promise<void>;
  take: (ids: string[]) => Promise<void>;
}

/** Thong bao that cua nguoi dang nhap; token rong (chua dang nhap, KDS, ADMIN) thi khong dung. */
export function useTaskNotifs(token?: string): TaskNotifs | undefined {
  const [items, setItems] = useState<TaskNotif[]>([]);
  const [error, setError] = useState("");
  const [now, setNow] = useState(() => Date.now());
  const latest = useRef(0);

  const reload = useCallback(async () => {
    if (!token) return;
    const request = ++latest.current;
    try {
      const { data } = await apiJson<{ data: TaskNotif[] }>("/api/task-notifs", token);
      if (request !== latest.current) return;
      setItems(data);
      setNow(Date.now());
      setError("");
    } catch {
      if (request === latest.current) setError("Không thể tải thông báo.");
    }
  }, [token]);

  useEffect(() => {
    if (!token) return;
    void reload();
    const relock = unlockSound();
    const socket = io(apiBase, { auth: { token } });
    // Tai lai khi noi lai de khong sot thong bao trong luc mat mang.
    socket.on("connect", () => { void reload(); });
    socket.on("task-notif:taken", () => { void reload(); });
    socket.on("task-notif:created", (event?: { taskNotif?: TaskNotif }) => {
      // BR4-26, BR6-3: khach goi, don moi, mon nau xong -> chuong o moi trang (moi thong bao 1 lan).
      if (event?.taskNotif && RINGING.includes(event.taskNotif.type)) playBell();
      void reload();
    });
    const clock = setInterval(() => setNow(Date.now()), 60_000);
    return () => {
      latest.current++;
      clearInterval(clock);
      relock();
      socket.disconnect();
      setItems([]);
      setError("");
    };
  }, [token, reload]);

  const take = useCallback(async (ids: string[]) => {
    const results = await Promise.allSettled(
      ids.map((id) => apiJson(`/api/task-notifs/${id}/take`, token, { method: "PUT" })));
    await reload();
    const failure = results.find((result) => result.status === "rejected");
    if (failure) {
      setError(failure.reason instanceof AuthError && failure.reason.code === "TASK_ALREADY_TAKEN"
        ? "Người khác đã nhận thông báo này." : "Chưa nhận được thông báo. Vui lòng thử lại.");
    }
  }, [token, reload]);

  return token ? { items, now, error, reload, take } : undefined;
}
