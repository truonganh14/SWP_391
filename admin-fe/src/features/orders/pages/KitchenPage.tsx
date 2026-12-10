// WF4 - Man hinh bep KDS (menu trai: Man Hinh Bep).
// 3 cot theo trang thai mon. Mon dat truoc nam tren (backend da sap xep).
// Nut "Bat dau nau" / "Nau xong" -> orderService.moveStatus
//   -> PUT /api/branches/{branchId}/kitchen/items/{itemId}/status  (KitchenController -> KitchenService.moveStatus)
import { useCallback, useEffect, useState } from "react";
import type { AdminSession } from "../../../shared/api/auth";
import { BranchPicker, useWorkingBranch } from "../components/BranchPicker";
import KitchenSoldOutPanel from "../../menu/components/KitchenSoldOutPanel";
import { orderService, playBell, useOrderEvents } from "../api/orderService";
import type { ItemStatus, KitchenTicket } from "../api/orderService";
import "../orders.css";

/** Moi cot: trang thai hien trong cot + nut chuyen sang buoc tiep theo. */
const COLUMNS: { status: ItemStatus; title: string; next?: ItemStatus; action?: string }[] = [
  { status: "confirmed", title: "Món mới", next: "cooking", action: "Bắt đầu nấu" },
  { status: "cooking", title: "Đang nấu", next: "ready", action: "Nấu xong" },
  { status: "ready", title: "Chờ mang ra" },
];

const minutesAgo = (iso: string) => Math.max(0, Math.round((Date.now() - new Date(iso).getTime()) / 60000));

export default function KitchenPage({ session }: { session: AdminSession }) {
  const token = session.accessToken;
  const { branchId, setBranchId, branches } = useWorkingBranch(session);
  const [tickets, setTickets] = useState<KitchenTicket[]>([]);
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

  // 3. Chuyen mon sang buoc tiep theo.
  const move = async (ticket: KitchenTicket, next: ItemStatus) => {
    try {
      const updated = await orderService.moveStatus(token, branchId, ticket.orderItemId, next);
      setTickets((current) => current.map((item) => (
        item.orderItemId === updated.orderItemId ? updated : item
      )));
      setError("");
    } catch (e) {
      setError((e as Error).message);
    }
  };

  return (
    <section className="orders-page">
      <header className="orders-header">
        <div>
          <h1>Màn hình bếp</h1>
          <p>Món đã được nhân viên duyệt. Món đặt trước nằm trên.</p>
        </div>
        <BranchPicker branchId={branchId} branches={branches} onChange={setBranchId} />
      </header>
      {error && <p className="orders-error" role="alert">{error}</p>}
      {!branchId && <p className="orders-empty">Tài khoản chưa được gán chi nhánh.</p>}

      <div className="kitchen-columns">
        {COLUMNS.map((column) => {
          const list = tickets.filter((t) => t.status === column.status);
          return (
            <div key={column.status} className={`surface kitchen-column status-${column.status}`}>
              <h2>{column.title} <span>{list.length}</span></h2>
              {list.map((ticket) => (
                <article key={ticket.orderItemId} className="kitchen-ticket">
                  <div className="kitchen-ticket-head">
                    <strong>Bàn {ticket.tableName}</strong>
                    <small>{minutesAgo(ticket.orderedAt)} phút trước</small>
                  </div>
                  <p className="kitchen-ticket-name">{ticket.name} × {ticket.quantity}</p>
                  {ticket.note && <p className="kitchen-ticket-note">Ghi chú: {ticket.note}</p>}
                  {column.next && (
                    <button type="button" className="button orders-primary" onClick={() => move(ticket, column.next!)}>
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
