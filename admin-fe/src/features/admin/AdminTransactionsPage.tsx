import { Banknote, Download, Receipt, Search, TrendingUp } from "lucide-react";
import { useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { apiBase } from "@/shared/auth";
import AdminDialog from "./AdminDialog";
import { Pager } from "./AdminRestaurantsPage";
import { formatDate, formatDateTime, formatMoney, useAdminData } from "./adminApi";
import type { Page } from "./adminApi";

interface Tx {
  code: string; restaurantId: string; restaurantName: string; ownerName: string | null; ownerEmail: string | null;
  planName: string; months: number; amount: number; paidAt: string; expiresAt: string | null; gatewayId: number;
}
interface Summary {
  amount: number; payments: number; average: number;
  byPlan: { name: string; payments: number; amount: number }[];
  topPlan: { name: string; payments: number; amount: number } | null;
}

type Props = { token: string; onExpired: () => void; onNotice: (message: string) => void };

const filterKeys = ["q", "plan", "from", "to"] as const;

/** WF1 - ADMIN: lich su thanh toan goi dich vu cua toan he thong (chi doc). */
export default function AdminTransactionsPage({ token, onExpired, onNotice }: Props) {
  const [params, setParams] = useSearchParams();
  const [q, setQ] = useState(params.get("q") ?? "");
  const [exporting, setExporting] = useState(false);
  const filters = new URLSearchParams();
  for (const key of filterKeys) if (params.get(key)) filters.set(key, params.get(key)!);
  const query = new URLSearchParams(filters);
  query.set("page", params.get("page") ?? "1");
  query.set("limit", "10");
  const list = useAdminData<Page<Tx>>(`/api/admin/transactions?${query}`, token, onExpired);
  const summary = useAdminData<{ data: Summary }>(`/api/admin/transactions/summary?${filters}`, token, onExpired);
  const plans = useAdminData<{ data: { id: string; name: string }[] }>("/api/admin/plans", token, onExpired);
  const [open, setOpen] = useState<Tx | null>(null);
  const s = summary.data?.data;
  const page = list.data?.pagination;
  const invalidRange = Boolean(params.get("from") && params.get("to") && params.get("from")! > params.get("to")!);

  function setParam(key: string, value: string) {
    const next = new URLSearchParams(params);
    if (value) next.set(key, value); else next.delete(key);
    if (key !== "page") next.delete("page");
    setParams(next);
  }

  function preset(days: number) {
    const to = new Date();
    const from = new Date();
    from.setDate(to.getDate() - (days - 1));
    const next = new URLSearchParams(params);
    next.set("from", localDay(from));
    next.set("to", localDay(to));
    next.delete("page");
    setParams(next);
  }

  async function exportCsv() {
    setExporting(true);
    try {
      const response = await fetch(`${apiBase}/api/admin/transactions/export?${filters}`, {
        headers: { Authorization: `Bearer ${token}` },
      });
      if (response.status === 401) { onExpired(); return; }
      if (!response.ok) throw new Error("export failed");
      const url = URL.createObjectURL(await response.blob());
      const link = document.createElement("a");
      link.href = url;
      link.download = "giao-dich-goi.csv";
      link.click();
      URL.revokeObjectURL(url);
      onNotice("Đã xuất file CSV.");
    } catch {
      onNotice("Không xuất được file CSV. Vui lòng thử lại.");
    } finally {
      setExporting(false);
    }
  }

  const cards = [
    { label: "Tổng doanh thu", value: formatMoney(s?.amount), icon: Banknote },
    { label: "Số giao dịch", value: String(s?.payments ?? 0), icon: Receipt },
    { label: "Trung bình / giao dịch", value: formatMoney(s?.average), icon: TrendingUp },
    { label: "Gói bán chạy nhất", value: s?.topPlan ? s.topPlan.name : "—", icon: TrendingUp },
  ];

  return (
    <section className="wf1-page">
      <header className="wf1-header">
        <div><h1>Giao dịch</h1><p>Lịch sử thanh toán gói dịch vụ của toàn bộ nhà hàng.</p></div>
        <button className="button" type="button" onClick={() => void exportCsv()} disabled={exporting || invalidRange}>
          <Download size={15} /> {exporting ? "Đang xuất…" : "Xuất CSV"}</button>
      </header>

      <form className="wf1-toolbar" role="search" onSubmit={(e) => { e.preventDefault(); setParam("q", q.trim()); }}>
        <label className="wf1-search"><Search size={16} aria-hidden="true" />
          <input type="search" placeholder="Mã giao dịch, nhà hàng, chủ nhà hàng" aria-label="Tìm giao dịch" value={q}
            onChange={(e) => setQ(e.target.value)} /></label>
        <select aria-label="Gói" value={params.get("plan") ?? ""} onChange={(e) => setParam("plan", e.target.value)}>
          <option value="">Mọi gói</option>
          {plans.data?.data.map((p) => <option key={p.id} value={p.name}>{p.name}</option>)}
        </select>
        <input type="date" aria-label="Từ ngày" value={params.get("from") ?? ""} onChange={(e) => setParam("from", e.target.value)} />
        <input type="date" aria-label="Đến ngày" value={params.get("to") ?? ""} onChange={(e) => setParam("to", e.target.value)} />
        <button className="button" type="submit">Tìm</button>
      </form>
      <div className="wf1-toolbar" aria-label="Khoảng nhanh">
        <button className="button button-small" type="button" onClick={() => preset(1)}>Hôm nay</button>
        <button className="button button-small" type="button" onClick={() => preset(7)}>7 ngày</button>
        <button className="button button-small" type="button" onClick={() => preset(30)}>30 ngày</button>
        <button className="button button-small" type="button" onClick={() => setParams(new URLSearchParams())}>Xoá bộ lọc</button>
      </div>
      {invalidRange && <p className="login-error" role="alert">Ngày bắt đầu phải trước hoặc bằng ngày kết thúc.</p>}
      {(list.error || summary.error) && <p className="login-error" role="alert">{list.error || summary.error}</p>}

      <div className="card-grid">
        {cards.map(({ label, value, icon: Icon }) => (
          <article className="surface stat-card" key={label}>
            <span className="stat-label">{label}</span>
            <span className="tile-icon"><Icon size={18} /></span>
            <strong>{value}</strong>
          </article>
        ))}
      </div>

      {s && s.byPlan.length > 0 && (
        <article className="surface wf1-panel">
          <h2>Doanh thu theo gói</h2>
          <ul className="wf1-list">
            {s.byPlan.map((p) => <li key={p.name}><span>{p.name} · {p.payments} giao dịch</span><strong>{formatMoney(p.amount)}</strong></li>)}
          </ul>
        </article>
      )}

      <div className="surface wf1-table-wrap">
        <table className="wf1-table">
          <thead><tr><th>Mã giao dịch</th><th>Nhà hàng</th><th>Gói</th><th>Số tiền</th><th>Thanh toán lúc</th><th>Hết hạn mới</th><th /></tr></thead>
          <tbody>
            {list.data?.data.map((t) => (
              <tr key={`${t.restaurantId}-${t.code}`}>
                <td><strong>{t.code}</strong></td>
                <td>{t.restaurantName}<small>{t.ownerName ?? "—"}{t.ownerEmail ? ` · ${t.ownerEmail}` : ""}</small></td>
                <td>{t.planName}<small>{t.months} tháng</small></td>
                <td><strong>{formatMoney(t.amount)}</strong></td>
                <td>{formatDateTime(t.paidAt)}</td>
                <td>{formatDate(t.expiresAt)}</td>
                <td><button className="button button-small" type="button" onClick={() => setOpen(t)}>Chi tiết</button></td>
              </tr>
            ))}
            {list.data && list.data.data.length === 0 && <tr><td colSpan={7} className="wf1-empty">Chưa có giao dịch phù hợp.</td></tr>}
            {list.loading && !list.data && <tr><td colSpan={7} className="wf1-empty">Đang tải…</td></tr>}
          </tbody>
        </table>
      </div>
      {page && page.totalPages > 1 && <Pager page={page.page} totalPages={page.totalPages} total={page.total}
        onPage={(p) => setParam("page", String(p))} />}

      {open && (
        <AdminDialog title={`Giao dịch ${open.code}`} onClose={() => setOpen(null)}>
          <dl className="wf1-facts">
            <dt>Nhà hàng</dt><dd><Link to={`/admin/restaurants?open=${open.restaurantId}`}>{open.restaurantName}</Link></dd>
            <dt>Chủ nhà hàng</dt><dd>{open.ownerName ?? "—"}{open.ownerEmail ? ` · ${open.ownerEmail}` : ""}</dd>
            <dt>Gói</dt><dd>{open.planName} · {open.months} tháng</dd>
            <dt>Số tiền</dt><dd>{formatMoney(open.amount)}</dd>
            <dt>Thanh toán lúc</dt><dd>{formatDateTime(open.paidAt)}</dd>
            <dt>Hết hạn mới</dt><dd>{formatDate(open.expiresAt)}</dd>
            <dt>Mã giao dịch Casso</dt><dd>{open.gatewayId}</dd>
          </dl>
        </AdminDialog>
      )}
    </section>
  );
}

function localDay(d: Date) {
  return `${d.getFullYear()}-${String(d.getMonth() + 1).padStart(2, "0")}-${String(d.getDate()).padStart(2, "0")}`;
}
