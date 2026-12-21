// WF4 (BR4-26 toi BR4-28) - Thong bao cho nhan vien (backend: tasknotif/TaskNotifController.java).

export interface TaskNotif {
  id: string;
  type: "CUSTOMER_CALL" | "NEW_ORDER" | "ORDER_READY" | "LOW_STOCK";
  title: string;
  description: string;
  link?: string | null;
  refId?: string | null;
  branchId: string;
  branchName?: string | null;
  isTaken: boolean;
  takenByName?: string | null;
  createdAt: string;
}

/** Mot dong o goc phai; ids gom ca nhung lan goi trung da gop. */
export interface StaffCall {
  ids: string[];
  description: string;
  link?: string | null;
  createdAt: string;
}

const CALL_VISIBLE_MS = 60 * 60_000;

/** Cuoc goi chua ai nhan trong 60 phut; cung ban goi lai cung yeu cau thi gop, giu lan moi nhat. */
export function openCalls(items: TaskNotif[], now: number): StaffCall[] {
  const calls = new Map<string, StaffCall>();
  for (const item of items) {
    if (item.type !== "CUSTOMER_CALL" || item.isTaken || now - Date.parse(item.createdAt) >= CALL_VISIBLE_MS) continue;
    // Tien mat: ghi chu chi la ten khach nen khong tinh la yeu cau khac.
    const key = `${item.refId}|${item.link ?? item.description}`;
    const call = calls.get(key);
    if (call) call.ids.push(item.id);
    else calls.set(key, { ids: [item.id], description: item.description, link: item.link, createdAt: item.createdAt });
  }
  return [...calls.values()];
}

// Doi gio tao thanh "x phut truoc"
export function timeAgo(createdAt: string, now: number): string {
  const minutes = Math.floor((now - Date.parse(createdAt)) / 60_000);
  if (minutes < 1) return "Vừa xong";
  return minutes < 60 ? `${minutes} phút trước` : `${Math.floor(minutes / 60)} giờ trước`;
}
