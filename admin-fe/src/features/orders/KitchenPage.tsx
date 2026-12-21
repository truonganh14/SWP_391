// WF4 - Man hinh bep KDS (menu trai: Man Hinh Bep).
// 3 cot theo trang thai mon. Mon dat truoc nam tren (backend da sap xep).
// Che do "Gom mon giong nhau": gop mon cung ten + ghi chu trong moi cot, bam 1 nut chuyen ca nhom (BR4-23).
// Nut "Bat dau nau" / "Nau xong" -> orderService.moveStatus
//   -> PUT /api/branches/{branchId}/kitchen/items/{itemId}/status  (KitchenController -> KitchenService.moveStatus)
import { useCallback, useEffect, useState } from "react";
import { Layers, PackageX } from "lucide-react";
import { Link } from "react-router-dom";
import type { AdminSession } from "@/shared/auth";
import { BranchPicker, useWorkingBranch } from "./components/BranchPicker";
import KitchenSoldOutPanel from "@/features/menu/components/KitchenSoldOutPanel";
import { playBell } from "@/shared/bell";
import { orderService, useOrderEvents } from "./orderService";
import type { ItemStatus, KitchenTicket } from "./orderService";
import "./orders.css";

/** Moi cot: trang thai hien trong cot + nut chuyen sang buoc tiep theo. */
const COLUMNS: { status: ItemStatus; title: string; next?: ItemStatus; action?: string }[] = [
  { status: "confirmed", title: "Món mới", next: "cooking", action: "Bắt đầu nấu" },
  { status: "cooking", title: "Đang nấu", next: "ready", action: "Nấu xong" },
  { status: "ready", title: "Chờ mang ra" },
];

/** Mon cung ten va cung ghi chu trong 1 cot -> nau chung 1 luot. */
interface TicketGroup {
  key: string;
  name: string;
  note?: string | null;
  quantity: number;
  tables: string[];
  oldest: string;
  tickets: KitchenTicket[];
}

// Gop the bep cung ban cung don de bep nau mot lan
function groupTickets(list: KitchenTicket[]): TicketGroup[] {
  const groups = new Map<string, TicketGroup>();
  for (const ticket of list) {
    const key = `${ticket.name}\u0000${ticket.note ?? ""}`;
    const group = groups.get(key) ?? { key, name: ticket.name, note: ticket.note, quantity: 0, tables: [], oldest: ticket.orderedAt, tickets: [] };
    group.quantity += ticket.quantity;
    group.tickets.push(ticket);
    const table = ticket.tableName ?? "?";
    if (!group.tables.includes(table)) group.tables.push(table);
    if (ticket.orderedAt < group.oldest) group.oldest = ticket.orderedAt;
    groups.set(key, group);
  }
  return [...groups.values()]; // giu thu tu mon dat truoc len truoc
}

// So phut tu luc dat (hien "x phut" tren the bep)
const minutesAgo = (iso: string) => Math.max(0, Math.round((Date.now() - new Date(iso).getTime()) / 60000));

// Man bep (KDS): cot Mon moi / Dang nau / Nau xong, nut Bat dau nau, Nau xong
export default function KitchenPage({ session }: { session: AdminSession }) {
  const token = session.accessToken;
  const { branchId, setBranchId, branches } = useWorkingBranch(session);
  const [tickets, setTickets] = useState<KitchenTicket[]>([]);
  const [grouped, setGrouped] = useState(false);
  const [error, setError] = useState("");

  // 1. Tai hang doi bep.
  const load = useCallback(async () => {
    if (!branchId) return;
    try {
      setTickets(await orderService.kitchenQueue(token, branchId));
      setError("");
    } catch (e) {
      setError((e as Error).message);
    }
  }, [token, branchId]);

  useEffect(() => { void load(); }, [load]);

  // 2. Nhan vien vua duyet don -> co mon moi cho bep -> rung chuong.
  useOrderEvents(token, (event) => {
    if (event === "order:confirm") playBell();
    void load();
  });

  // 3. Chuyen mon (hoac ca nhom mon) sang buoc tiep theo; mon loi khong chan cac mon con lai.
  const move = async (list: KitchenTicket[], next: ItemStatus) => {
    const results = await Promise.allSettled(
      list.map((ticket) => orderService.moveStatus(token, branchId, ticket.orderItemId, next)));
    const failed = results.find((r): r is PromiseRejectedResult => r.status === "rejected");
    setError(failed ? (failed.reason as Error).message : "");
    await load();
  };

  return (
    <section className="orders-page">
      <header className="orders-header">
        <div>
          <h1>Màn hình bếp</h1>
          <p>Món đã được nhân viên duyệt. Món đặt trước nằm trên.</p>
        </div>
        <div className="orders-filters">
          <BranchPicker branchId={branchId} branches={branches} onChange={setBranchId} />
          <button type="button" className="button kitchen-tool" aria-pressed={grouped} onClick={() => setGrouped(!grouped)}>
            <Layers size={16} aria-hidden="true" /> Gom món giống nhau
          </button>
          <Link className="button kitchen-tool" to={"/inventory?tab=wastes&branch=" + branchId}>
            <PackageX size={16} aria-hidden="true" /> Ghi hủy hàng
          </Link>
        </div>
      </header>
      {error && <p className="orders-error" role="alert">{error}</p>}
      {!branchId && <p className="orders-empty">Tài khoản chưa được gán chi nhánh.</p>}

      <div className="kitchen-columns">
        {COLUMNS.map((column) => {
          const list = tickets.filter((t) => t.status === column.status);
          return (
            <div key={column.status} className={`surface kitchen-column status-${column.status}`}>
              <h2>{column.title} <span>{list.length}</span></h2>
              {grouped && groupTickets(list).map((group) => (
                <article key={group.key} className="kitchen-ticket kitchen-group">
                  <div className="kitchen-ticket-head">
                    <strong>Bàn {group.tables.join(", ")}</strong>
                    <small>{minutesAgo(group.oldest)} phút trước</small>
                  </div>
                  <p className="kitchen-ticket-name">{group.name} × {group.quantity}</p>
                  {group.note && <p className="kitchen-ticket-note">Ghi chú: {group.note}</p>}
                  {column.next && (
                    <button type="button" className="button orders-primary" onClick={() => move(group.tickets, column.next!)}>
                      {column.action}{group.tickets.length > 1 ? ` (${group.tickets.length} phần)` : ""}
                    </button>
                  )}
                </article>
              ))}
              {!grouped && list.map((ticket) => (
                <article key={ticket.orderItemId} className="kitchen-ticket">
                  <div className="kitchen-ticket-head">
                    <strong>Bàn {ticket.tableName}</strong>
                    <small>{minutesAgo(ticket.orderedAt)} phút trước</small>
                  </div>
                  <p className="kitchen-ticket-name">{ticket.name} × {ticket.quantity}</p>
                  {ticket.note && <p className="kitchen-ticket-note">Ghi chú: {ticket.note}</p>}
                  {column.next && (
                    <button type="button" className="button orders-primary" onClick={() => move([ticket], column.next!)}>
                      {column.action}
                    </button>
                  )}
                </article>
              ))}
            </div>
          );
        })}
      </div>

      {/* WF3-13: Bao het mon nhanh trong man bep KDS */}
      <KitchenSoldOutPanel token={token} branchId={branchId} />
    </section>
  );
}
