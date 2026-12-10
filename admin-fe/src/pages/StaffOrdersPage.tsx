// WF4 - Man "Don theo ban" cho nhan vien (menu trai: Don Theo Ban).
// Nut "Duyet don"  -> orderService.confirm    -> PUT /api/branches/{branchId}/orders/{orderId}/confirm
// Nut "-" / "+"    -> orderService.updateItem -> PUT /api/branches/{branchId}/orders/items/{itemId}
// Nut "Huy mon"    -> orderService.cancelItem -> PUT /api/branches/{branchId}/orders/items/{itemId}/cancel
// Nut "Da mang ra" -> orderService.moveStatus -> PUT /api/branches/{branchId}/kitchen/items/{itemId}/status
import { useCallback, useEffect, useState } from "react";
import type { AdminSession } from "../auth";
import { BranchPicker, useWorkingBranch } from "../components/orders/BranchPicker";
import { money, orderService, playBell, statusLabels, time, useOrderEvents } from "../services/orderService";
import type { KitchenTicket, OrderCard, OrderItem } from "../services/orderService";
import "../orders.css";

const editable = (item: OrderItem) => item.status === "pending" || item.status === "confirmed";

export default function StaffOrdersPage({ session }: { session: AdminSession }) {
  const token = session.accessToken;
  const { branchId, setBranchId, branches } = useWorkingBranch(session);
  const [orders, setOrders] = useState<OrderCard[]>([]);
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

  // 2. Co su kien don hang -> tai lai; don moi hoac mon xong -> rung chuong.
  useOrderEvents(token, (event, data) => {
    if (event === "order:create" || (event === "order:status" && data.status === "ready")) playBell();
    void load();
  });

  // 3. Response cap nhat card ngay; su kien realtime van tai lai danh sach canonical.
  const run = async (action: () => Promise<OrderCard | KitchenTicket>) => {
    try {
      const updated = await action();
      setOrders((current) => current.map((order) => {
        if ("items" in updated) return order.orderId === updated.orderId ? updated : order;
        if (order.orderId !== updated.orderId) return order;
        return {
          ...order,
          items: order.items.map((item) => item._id === updated.orderItemId
            ? { ...item, status: updated.status }
            : item),
        };
      }));
      setError("");
    } catch (e) {
      setError((e as Error).message);
    }
  };

  // Gom don theo ban de nhan vien nhin theo tung ban.
  const tables = new Map<string, OrderCard[]>();
  for (const order of orders) {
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
        <BranchPicker branchId={branchId} branches={branches} onChange={setBranchId} />
      </header>
      {error && <p className="orders-error" role="alert">{error}</p>}
      {!branchId && <p className="orders-empty">Tài khoản chưa được gán chi nhánh.</p>}
      {branchId && orders.length === 0 && <p className="orders-empty">Chưa có đơn nào đang mở.</p>}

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
                      <span className={`order-badge status-${item.status}`}>{statusLabels[item.status]}</span>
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
