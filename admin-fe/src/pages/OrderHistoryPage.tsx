// WF4 - Man "Lich su don" cua chi nhanh (menu trai: Lich Su Don).
// Chon ngay -> orderService.history -> GET /api/branches/{branchId}/orders?date=yyyy-MM-dd&page=..
//   (StaffOrderController.history -> StaffOrderService.history)
import { useEffect, useState } from "react";
import type { AdminSession } from "../auth";
import { BranchPicker, useWorkingBranch } from "../components/orders/BranchPicker";
import { money, orderService, statusLabels, time } from "../services/orderService";
import type { OrderCard } from "../services/orderService";
import "../orders.css";

const today = () => new Date().toLocaleDateString("en-CA"); // yyyy-MM-dd theo gio may

export default function OrderHistoryPage({ session }: { session: AdminSession }) {
  const token = session.accessToken;
  const { branchId, setBranchId, branches } = useWorkingBranch(session);
  const [date, setDate] = useState(today);
  const [page, setPage] = useState(1);
  const [orders, setOrders] = useState<OrderCard[]>([]);
  const [totalPages, setTotalPages] = useState(1);
  const [error, setError] = useState("");

  // Tai lai moi khi doi chi nhanh, ngay hoac trang.
  useEffect(() => {
    if (!branchId) return;
    orderService.history(token, branchId, date, page)
      .then((result) => {
        setOrders(result.orders);
        setTotalPages(Math.max(1, result.totalPages));
        setError("");
      })
      .catch((e: Error) => setError(e.message));
  }, [token, branchId, date, page]);

  return (
    <section className="orders-page">
      <header className="orders-header">
        <div>
          <h1>Lịch sử đơn</h1>
          <p>Tất cả đơn của chi nhánh trong ngày đã chọn, mới nhất trước.</p>
        </div>
        <div className="orders-filters">
          <BranchPicker branchId={branchId} branches={branches} onChange={setBranchId} />
          <label className="order-branch-picker">
            Ngày
            <input type="date" value={date} onChange={(e) => { setDate(e.target.value); setPage(1); }} />
          </label>
        </div>
      </header>
      {error && <p className="orders-error" role="alert">{error}</p>}

      <div className="surface orders-history">
        <table>
          <thead>
            <tr><th>Giờ</th><th>Bàn</th><th>Món</th><th>Tổng tiền</th><th>Thanh toán</th></tr>
          </thead>
          <tbody>
            {orders.length === 0 && <tr><td colSpan={5} className="orders-empty">Không có đơn trong ngày này.</td></tr>}
            {orders.map((order) => (
              <tr key={order.orderId}>
                <td>{time(order.createdAt)}</td>
                <td>{order.tableName}</td>
                <td>
                  {order.items.map((item) => (
                    <div key={item._id}>
                      {item.nameSnapshot} × {item.quantity}{" "}
                      <span className={`order-badge status-${item.status}`}>{statusLabels[item.status]}</span>
                    </div>
                  ))}
                </td>
                <td>{money(order.total)}</td>
                <td>{order.isPaid ? "Đã thanh toán" : "Chưa thanh toán"}</td>
              </tr>
            ))}
          </tbody>
        </table>
      </div>

      <div className="orders-pager">
        <button type="button" className="button" disabled={page <= 1} onClick={() => setPage(page - 1)}>Trang trước</button>
        <span>Trang {page} / {totalPages}</span>
        <button type="button" className="button" disabled={page >= totalPages} onClick={() => setPage(page + 1)}>Trang sau</button>
      </div>
    </section>
  );
}
