// WF4 - Man "Lich su don" cua chi nhanh (menu trai: Lich Su Don).
// Chon ngay / ban / thanh toan / ten khach -> orderService.history
//   -> GET /api/branches/{branchId}/orders?date=yyyy-MM-dd&tableId=&paid=&guest=&page=..   (BR4-20)
// Bam 1 dong -> orderService.detail -> GET /api/branches/{branchId}/orders/{orderId}
// O loc ban lay tu orderService.tables -> GET /api/tables/?branchId= (API cua WF2)
import { useEffect, useState } from "react";
import type { AdminSession } from "@/shared/auth";
import { BranchPicker, useWorkingBranch } from "./components/BranchPicker";
import { money, orderService, statusLabels } from "./orderService";
import type { HistoryFilter, OrderCard, OrderDetail, TableOption } from "./orderService";
import "./orders.css";

const timeZone = "Asia/Ho_Chi_Minh";
// Lấy ngày hiện tại theo múi giờ Việt Nam định dạng yyyy-MM-dd
const today = () => new Date().toLocaleDateString("sv-SE", { timeZone });
// Định dạng thời gian ISO sang giờ phút theo múi giờ Việt Nam
const time = (iso: string) => new Date(iso).toLocaleTimeString("vi-VN", {
  timeZone, hour: "2-digit", minute: "2-digit",
});

// Trang xem và lọc lịch sử đơn hàng theo ngày, bàn, trạng thái thanh toán và tên khách
export default function OrderHistoryPage({ session }: { session: AdminSession }) {
  const token = session.accessToken;
  const { branchId, setBranchId, branches } = useWorkingBranch(session);
  const [date, setDate] = useState(today);
  const [filter, setFilter] = useState<HistoryFilter>({});
  const [guestInput, setGuestInput] = useState("");
  const [guest, setGuest] = useState("");
  const [page, setPage] = useState(1);
  const [orders, setOrders] = useState<OrderCard[]>([]);
  const [totalPages, setTotalPages] = useState(1);
  const [tables, setTables] = useState<TableOption[]>([]);
  const [detail, setDetail] = useState<OrderDetail | null>(null);
  const [loading, setLoading] = useState(true);
  const [tableError, setTableError] = useState("");
  const [selectedId, setSelectedId] = useState("");
  const [error, setError] = useState("");

  // Cập nhật bộ lọc lịch sử đơn và đưa trang hiện tại về trang 1
  const changeFilter = (next: HistoryFilter) => { setFilter(next); setPage(1); };

  // Danh sach ban cho o loc; doi chi nhanh thi bo loc ban cu.
  useEffect(() => {
    if (!branchId) return;
    let active = true;
    setTables([]);
    setTableError("");
    orderService.tables(token, branchId)
      .then(list => { if (active) setTables(list); })
      .catch(() => { if (active) setTableError("Không tải được danh sách bàn. Vẫn có thể lọc theo tên và thanh toán."); });
    return () => { active = false; };
  }, [token, branchId]);

  // Go ten khach xong 400ms moi tim, tranh goi API moi lan go phim.
  useEffect(() => {
    if (guestInput === guest) return;
    const timer = window.setTimeout(() => { setGuest(guestInput); setPage(1); }, 400);
    return () => window.clearTimeout(timer);
  }, [guestInput, guest]);

  // Tai lai moi khi doi chi nhanh, ngay, bo loc hoac trang.
  useEffect(() => {
    setSelectedId("");
    setDetail(null);
    setOrders([]);
    setTotalPages(1);
    setError("");
    setLoading(Boolean(branchId && date));
    if (!branchId || !date) return;
    let active = true;
    orderService.history(token, branchId, date, page, { ...filter, guest })
      .then((result) => {
        if (!active) return;
        const last = Math.max(1, result.totalPages);
        if (page > last) {
          setPage(last);
          return;
        }
        setOrders(result.orders);
        setTotalPages(last);
        setLoading(false);
      })
      .catch((e: Error) => {
        if (!active) return;
        setError(e.message);
        setLoading(false);
      });
    return () => { active = false; };
  }, [token, branchId, date, page, filter, guest]);

  useEffect(() => {
    if (!selectedId) return;
    let active = true;
    setError("");
    orderService.detail(token, branchId, selectedId)
      .then(result => { if (active) setDetail(result); })
      .catch((e: Error) => {
        if (!active) return;
        setSelectedId("");
        setError(e.message);
      });
    return () => { active = false; };
  }, [token, branchId, selectedId]);

  // Đổi chi nhánh đang xem lịch sử đơn và xóa chi tiết cùng bộ lọc bàn cũ
  function changeBranch(id: string) {
    setSelectedId("");
    setDetail(null);
    changeFilter({ ...filter, tableId: "" });
    setBranchId(id);
  }

  const hasFilter = Boolean(filter.tableId || filter.paid || guestInput.trim());

  return (
    <section className="orders-page">
      <header className="orders-header">
        <div>
          <h1>Lịch sử đơn</h1>
          <p>Tất cả đơn của chi nhánh trong ngày đã chọn, mới nhất trước. Bấm một dòng để xem chi tiết.</p>
        </div>
        <div className="orders-filters">
          <BranchPicker branchId={branchId} branches={branches} onChange={changeBranch} />
          <label className="order-branch-picker">
            Ngày
            <input type="date" value={date} onChange={(e) => { setDate(e.target.value); setPage(1); }} />
          </label>
          <label className="order-branch-picker">
            Bàn
            <select value={filter.tableId ?? ""} onChange={(e) => changeFilter({ ...filter, tableId: e.target.value })}>
              <option value="">Tất cả bàn</option>
              {tables.map((table) => <option key={table.id} value={table.id}>{table.name}</option>)}
            </select>
          </label>
          <label className="order-branch-picker">
            Thanh toán
            <select value={filter.paid ?? ""}
              onChange={(e) => changeFilter({ ...filter, paid: e.target.value as HistoryFilter["paid"] })}>
              <option value="">Tất cả</option>
              <option value="false">Chưa thanh toán</option>
              <option value="true">Đã thanh toán</option>
            </select>
          </label>
          <label className="order-branch-picker">
            Tên khách
            <input type="search" placeholder="Tìm theo tên người đặt" value={guestInput}
              onChange={(e) => setGuestInput(e.target.value)} />
          </label>
          {hasFilter && (
            <button type="button" className="button orders-clear"
              onClick={() => { setGuestInput(""); setGuest(""); changeFilter({}); }}>Xoá lọc</button>
          )}
        </div>
      </header>
      {tableError && <p className="orders-error" role="alert">{tableError}</p>}
      {selectedId && !detail && <p role="status">Đang tải chi tiết đơn…</p>}
      {error && <p className="orders-error" role="alert">{error}</p>}

      <div className="surface orders-history">
        <table>
          <thead>
            <tr><th>Giờ</th><th>Bàn</th><th>Món</th><th>Tổng tiền</th><th>Thanh toán</th></tr>
          </thead>
          <tbody>
            {orders.length === 0 && (
              <tr><td colSpan={5} className="orders-empty">
                {!branchId ? "Chưa có chi nhánh để xem." : !date ? "Hãy chọn ngày xem đơn." :
                  loading ? "Đang tải đơn…" : error ? "Không tải được danh sách đơn." :
                  hasFilter ? "Không có đơn khớp bộ lọc." : "Không có đơn trong ngày này."}
              </td></tr>
            )}
            {orders.map((order) => (
              <tr key={order.orderId} className="orders-history-row" tabIndex={0}
                onClick={() => setSelectedId(order.orderId)}
                onKeyDown={(e) => { if (e.key === "Enter") setSelectedId(order.orderId); }}>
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

      {!loading && orders.length > 0 && <div className="orders-pager">
        <button type="button" className="button" disabled={page <= 1} onClick={() => setPage(page - 1)}>Trang trước</button>
        <span>Trang {page} / {totalPages}</span>
        <button type="button" className="button" disabled={page >= totalPages} onClick={() => setPage(page + 1)}>Trang sau</button>
      </div>}

      {detail && <OrderDetailDialog detail={detail} onClose={() => { setDetail(null); setSelectedId(""); }} />}
    </section>
  );
}

// Định dạng mốc thời gian thành giờ phút hoặc dấu gạch ngang nếu rỗng
const clock = (iso?: string | null) => iso ? time(iso) : "–";

// Hộp thoại hiển thị chi tiết từng món, người đặt, người sửa và tổng tiền của một đơn
/** Hop thoai chi tiet don: tung mon, ai dat, ai sua, khach da nhan chua, tien truoc thue / thue / tong. */
function OrderDetailDialog({ detail, onClose }: { detail: OrderDetail; onClose: () => void }) {
  useEffect(() => {
    const close = (e: KeyboardEvent) => { if (e.key === "Escape") onClose(); };
    window.addEventListener("keydown", close);
    return () => window.removeEventListener("keydown", close);
  }, [onClose]);

  return (
    <div className="orders-dialog-backdrop" onClick={onClose}>
      <div className="surface orders-dialog" role="dialog" aria-modal="true" aria-labelledby="order-detail-title"
        onClick={(e) => e.stopPropagation()}>
        <header className="orders-dialog-head">
          <div>
            <h2 id="order-detail-title">Đơn bàn {detail.tableName ?? "?"} lúc {time(detail.createdAt)}</h2>
            <p>
              {detail.isPaid ? "Đã thanh toán" : "Chưa thanh toán"}
              {detail.guests.length > 0 && <> · Khách: {detail.guests.join(", ")}</>}
            </p>
          </div>
          <button type="button" className="button button-small" onClick={onClose} aria-label="Đóng">✕</button>
        </header>
        {detail.note && <p className="kitchen-ticket-note">Ghi chú đơn: {detail.note}</p>}
        <div className="orders-history">
          <table>
            <thead>
              <tr><th>Món</th><th>SL</th><th>Đơn giá</th><th>Trạng thái</th><th>Người đặt</th><th>Sửa gần nhất</th><th>Khách nhận</th></tr>
            </thead>
            <tbody>
              {detail.items.map((item) => (
                <tr key={item._id}>
                  <td>{item.nameSnapshot}{item.note && <small className="orders-muted"> · {item.note}</small>}</td>
                  <td>{item.quantity}</td>
                  <td>{money(item.priceSnapshot)}</td>
                  <td><span className={`order-badge status-${item.status}`}>{statusLabels[item.status]}</span></td>
                  <td>{item.createdBy ?? "–"} <small className="orders-muted">{clock(item.createdAt)}</small></td>
                  <td>{item.updatedBy ?? "–"} <small className="orders-muted">{clock(item.updatedAt)}</small></td>
                  <td>{item.receivedAt ? `Đã nhận ${clock(item.receivedAt)}` : "–"}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
        <dl className="orders-dialog-total">
          <dt>Tiền món</dt><dd>{money(detail.subtotal)}</dd>
          <dt>Thuế</dt><dd>{money(detail.taxAmount)}</dd>
          <dt>Tổng</dt><dd><strong>{money(detail.total)}</strong></dd>
        </dl>
      </div>
    </div>
  );
}
