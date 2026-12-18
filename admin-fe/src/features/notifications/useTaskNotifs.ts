import { useCallback, useEffect, useRef, useState } from "react";
import { io } from "socket.io-client";
import { apiBase, apiJson, AuthError } from "@/shared/auth";
import { playBell } from "@/features/orders/orderService";
import type { TaskNotif } from "./taskNotif";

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
    const socket = io(apiBase, { auth: { token } });
    // Tai lai khi noi lai de khong sot thong bao trong luc mat mang.
    socket.on("connect", () => { void reload(); });
    socket.on("task-notif:taken", () => { void reload(); });
    socket.on("task-notif:created", (event?: { taskNotif?: TaskNotif }) => {
      if (event?.taskNotif?.type === "CUSTOMER_CALL") playBell();
      void reload();
    });
    const clock = setInterval(() => setNow(Date.now()), 60_000);
    return () => {
      latest.current++;
      clearInterval(clock);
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
