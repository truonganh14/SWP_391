// WF4 - Man "Don theo ban" cho nhan vien (menu trai: Don Theo Ban).
// Nut "Duyet don"  -> orderService.confirm    -> PUT /api/branches/{branchId}/orders/{orderId}/confirm
// Nut "-" / "+"    -> orderService.updateItem -> PUT /api/branches/{branchId}/orders/items/{itemId}
// Nut "Huy mon"    -> orderService.cancelItem -> PUT /api/branches/{branchId}/orders/items/{itemId}/cancel
// Nut "Da mang ra" -> orderService.moveStatus -> PUT /api/branches/{branchId}/kitchen/items/{itemId}/status
// O loc "Ban" + "Chi don cho duyet": loc tren danh sach da tai, khong goi API (BR4-23)
import { useCallback, useEffect, useState } from "react";
import type { AdminSession } from "@/shared/auth";
import { BranchPicker, useWorkingBranch } from "./components/BranchPicker";
import { money, orderService, statusLabels, time, useOrderEvents } from "./orderService";
import type { OrderCard, OrderItem } from "./orderService";
import "./orders.css";

// Mon con sua / huy duoc: cho duyet hoac da duyet chua nau
const editable = (item: OrderItem) => item.status === "pending" || item.status === "confirmed";

// Trang Don theo ban cua Staff: nut Duyet don, + / -, Huy mon, Da mang ra
export default function StaffOrdersPage({ session }: { session: AdminSession }) {
  const token = session.accessToken;
  const { branchId, setBranchId, branches } = useWorkingBranch(session);
  const [orders, setOrders] = useState<OrderCard[]>([]);
  const [tableFilter, setTableFilter] = useState("");
  const [pendingOnly, setPendingOnly] = useState(false);
  const [error, setError] = useState("");

  // 1. Tai cac don chua thanh toan cua chi nhanh.
  const load = useCallback(async () => {
    if (!branchId) return;
    try {
      setOrders(await orderService.active(token, branchId));
      setError("");
    } catch (e) {
      setError((e as Error).message);
    }
  }, [token, branchId]);

  useEffect(() => { void load(); }, [load]);

  // 2. Co su kien don hang -> tai lai. Chuong don moi / mon xong kem o moi trang qua thong bao (useNotifications, BR6-3).
  useOrderEvents(token, () => { void load(); });

  // 3. Moi nut bam goi 1 API roi tai lai danh sach.
  const run = async (action: () => Promise<unknown>) => {
    try {
      await action();
      await load();
    } catch (e) {
      setError((e as Error).message);
    }
  };

  // Loc theo ban / chi don con mon cho duyet, roi gom theo ban de nhan vien nhin theo tung ban.
  const tableNames = [...new Set(orders.map((o) => o.tableName || "?"))]
    .sort((a, b) => a.localeCompare(b, "vi", { numeric: true }));
  const visible = orders.filter((order) =>
    (!tableFilter || (order.tableName || "?") === tableFilter)
    && (!pendingOnly || order.items.some((i) => i.status === "pending")));
  const tables = new Map<string, OrderCard[]>();
  for (const order of visible) {
    const name = order.tableName || "?";
    tables.set(name, [...(tables.get(name) ?? []), order]);
  }

  return (
    <section className="orders-page">
      <header className="orders-header">
        <div>
          <h1>Đơn theo bàn</h1>
          <p>Đơn chưa thanh toán, tự cập nhật khi khách đặt món hoặc bếp làm xong.</p>
        </div>
        <div className="orders-filters">
          <BranchPicker branchId={branchId} branches={branches} onChange={setBranchId} />
          <label className="order-branch-picker">
            Bàn
            <select value={tableFilter} onChange={(e) => setTableFilter(e.target.value)}>
              <option value="">Tất cả bàn</option>
              {tableNames.map((name) => <option key={name} value={name}>{name}</option>)}
            </select>
          </label>
          <label className="orders-check">
            <input type="checkbox" checked={pendingOnly} onChange={(e) => setPendingOnly(e.target.checked)} />
            Chỉ đơn chờ duyệt
          </label>
        </div>
      </header>
      {error && <p className="orders-error" role="alert">{error}</p>}
      {!branchId && <p className="orders-empty">Tài khoản chưa được gán chi nhánh.</p>}
      {branchId && orders.length === 0 && <p className="orders-empty">Chưa có đơn nào đang mở.</p>}
      {orders.length > 0 && visible.length === 0 && <p className="orders-empty">Không có đơn khớp bộ lọc.</p>}

      <div className="orders-table-grid">
        {[...tables.entries()].map(([tableName, tableOrders]) => (
          <article key={tableName} className="surface orders-table-card">
            <h2>Bàn {tableName}</h2>
            {tableOrders.map((order) => (
              <div key={order.orderId} className="orders-order">
                <div className="orders-order-head">
                  <span>Đơn lúc {time(order.createdAt)} · {money(order.total)}</span>
                  {order.items.some((i) => i.status === "pending") && (
                    <button type="button" className="button orders-primary"
                      onClick={() => run(() => orderService.confirm(token, branchId, order.orderId))}>
                      Duyệt đơn
                    </button>
                  )}
                </div>
                <ul>
                  {order.items.map((item) => (
                    <li key={item._id} className={`orders-item status-${item.status}`}>
                      <div>
                        <strong>{item.nameSnapshot}</strong> × {item.quantity}
                        {item.note && <small> · {item.note}</small>}
                      </div>
                      <span className={`order-badge status-${item.status}`}>
                        {item.receivedAt ? "Khách đã nhận" : statusLabels[item.status]}
                      </span>
                      <div className="orders-actions">
                        {editable(item) && <>
                          <button type="button" className="button button-small" disabled={item.quantity <= 1}
                            onClick={() => run(() => orderService.updateItem(token, branchId, item._id, item.quantity - 1))}>−</button>
                          <button type="button" className="button button-small"
                            onClick={() => run(() => orderService.updateItem(token, branchId, item._id, item.quantity + 1))}>+</button>
                          <button type="button" className="button button-small orders-danger"
                            onClick={() => run(() => orderService.cancelItem(token, branchId, item._id))}>Hủy món</button>
                        </>}
                        {item.status === "ready" && (
                          <button type="button" className="button button-small orders-primary"
                            onClick={() => run(() => orderService.moveStatus(token, branchId, item._id, "served"))}>
                            Đã mang ra
                          </button>
                        )}
                      </div>
                    </li>
                  ))}
                </ul>
              </div>
            ))}
          </article>
        ))}
      </div>
    </section>
  );
}
