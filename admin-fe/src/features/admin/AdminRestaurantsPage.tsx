import { ChevronLeft, ChevronRight, Copy, ExternalLink, Lock, LockOpen, Search } from "lucide-react";
import { useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import AdminDialog, { ConfirmDialog } from "./AdminDialog";
import { adminAction, formatDate, formatDateTime, formatMoney, planStateLabels, useAdminData } from "./adminApi";
import type { Page } from "./adminApi";

interface RestaurantRow {
  id: string; name: string; slug: string; status: "active" | "inactive";
  owner: { id: string; name: string; email: string; phone: string } | null;
  plan: { id: string; name: string; numberOfBranch: number } | null;
  subscriptionExpireTime: string | null; planState: "active" | "expired" | "none";
  branchCount: number; createdAt: string;
}

interface RestaurantDetail extends RestaurantRow {
  branches: { id: string; name: string; address: string | null; isActive: boolean }[];
  staffCount: number; subscriptionPurchasedDate: string | null;
}

interface DashboardStats {
  restaurants: { total: number; active: number; locked: number };
  plans: { active: number; expiringIn7Days: number; expired: number; none: number };
}

interface Tx { code: string; planName: string; months: number; amount: number; paidAt: string; expiresAt: string | null }

type Props = { token: string; onExpired: () => void; onNotice: (message: string) => void };

const DAY = 86_400_000;
const daysLeft = (iso: string | null) => (iso ? Math.ceil((new Date(iso).getTime() - Date.now()) / DAY) : null);

/** Chip loc nhanh: moi chip la mot bo loc status/planState. */
const CHIPS: { key: string; label: string; status?: string; planState?: string; count: (s: DashboardStats) => number }[] = [
  { key: "all", label: "Tất cả", count: (s) => s.restaurants.total },
  { key: "active", label: "Hoạt động", status: "active", count: (s) => s.restaurants.active },
  { key: "locked", label: "Bị khoá", status: "inactive", count: (s) => s.restaurants.locked },
  { key: "none", label: "Chưa có gói", planState: "none", count: (s) => s.plans.none },
  { key: "expired", label: "Hết hạn", planState: "expired", count: (s) => s.plans.expired },
  { key: "expiring", label: "Sắp hết hạn", planState: "expiring", count: (s) => s.plans.expiringIn7Days },
];

export default function AdminRestaurantsPage({ token, onExpired, onNotice }: Props) {
  const [params, setParams] = useSearchParams();
  const [q, setQ] = useState(params.get("q") ?? "");
  const [toggle, setToggle] = useState<RestaurantRow | null>(null);
  const [busy, setBusy] = useState(false);
  const [toggleError, setToggleError] = useState("");
  const query = new URLSearchParams({ page: params.get("page") ?? "1", limit: "10" });
  for (const key of ["q", "status", "planState", "planId"]) if (params.get(key)) query.set(key, params.get(key)!);
  const list = useAdminData<Page<RestaurantRow>>(`/api/admin/restaurants?${query}`, token, onExpired);
  const stats = useAdminData<{ data: DashboardStats }>("/api/admin/dashboard", token, onExpired);
  const plans = useAdminData<{ data: { id: string; name: string }[] }>("/api/admin/plans", token, onExpired);
  const openId = params.get("open");

  function setParam(key: string, value: string) {
    const next = new URLSearchParams(params);
    if (value) next.set(key, value); else next.delete(key);
    if (key !== "page" && key !== "open") next.delete("page");
    setParams(next);
  }

  function applyChip(chip: (typeof CHIPS)[number]) {
    const next = new URLSearchParams(params);
    next.delete("page");
    if (chip.status) next.set("status", chip.status); else next.delete("status");
    if (chip.planState) next.set("planState", chip.planState); else next.delete("planState");
    setParams(next);
  }

  const status = params.get("status") ?? "";
  const planState = params.get("planState") ?? "";
  const activeChip = CHIPS.find((c) => (c.status ?? "") === status && (c.planState ?? "") === planState)?.key;

  async function confirmToggle() {
    if (!toggle) return;
    const lock = toggle.status === "active";
    setBusy(true);
    setToggleError("");
    const problem = await adminAction(token, `/api/admin/restaurants/${toggle.id}/status`, "PATCH",
      { status: lock ? "inactive" : "active" }, onExpired);
    setBusy(false);
    if (problem) { setToggleError(problem); return; }
    onNotice(lock ? "Đã khoá nhà hàng." : "Đã mở khoá nhà hàng.");
    setToggle(null);
    list.reload();
    stats.reload();
  }

  const page = list.data?.pagination;
  return (
    <section className="wf1-page">
      <header className="wf1-header"><div><h1>Nhà hàng</h1><p>Theo dõi gói dịch vụ, khoá/mở khoá và xem chi tiết từng nhà hàng.</p></div></header>

      <div className="wf1-chips" role="group" aria-label="Lọc nhanh">
        {CHIPS.map((c) => (
          <button key={c.key} type="button" className={`wf1-chip ${activeChip === c.key ? "on" : ""}`}
            aria-pressed={activeChip === c.key} onClick={() => applyChip(c)}>
            {c.label}<b>{stats.data ? c.count(stats.data.data) : "…"}</b>
          </button>
        ))}
      </div>

      <form className="wf1-toolbar" role="search" onSubmit={(e) => { e.preventDefault(); setParam("q", q.trim()); }}>
        <label className="wf1-search"><Search size={16} aria-hidden="true" />
          <input type="search" placeholder="Tìm theo tên hoặc slug" aria-label="Tìm nhà hàng" value={q}
            onChange={(e) => setQ(e.target.value)} /></label>
        <select aria-label="Gói dịch vụ" value={params.get("planId") ?? ""} onChange={(e) => setParam("planId", e.target.value)}>
          <option value="">Mọi gói</option>
          {plans.data?.data.map((p) => <option key={p.id} value={p.id}>{p.name}</option>)}
        </select>
        <button className="button" type="submit">Tìm</button>
        {(params.get("q") || status || planState || params.get("planId")) &&
          <button className="button" type="button" onClick={() => { setQ(""); setParams(new URLSearchParams()); }}>Xoá lọc</button>}
      </form>
      {list.error && <p className="login-error" role="alert">{list.error}</p>}
      <div className="surface wf1-table-wrap">
        <table className="wf1-table wf1-clickable">
          <thead><tr><th>Nhà hàng</th><th>Chủ nhà hàng</th><th>Gói</th><th>Chi nhánh</th><th>Trạng thái</th><th /></tr></thead>
          <tbody>
            {list.data?.data.map((r) => {
              const left = daysLeft(r.subscriptionExpireTime);
              return (
                <tr key={r.id} onClick={() => setParam("open", r.id)}>
                  <td><div className="wf1-rest"><span className="wf1-avatar" aria-hidden="true">{r.name.charAt(0).toUpperCase()}</span>
                    <div><strong>{r.name}</strong><small>/{r.slug}</small></div></div></td>
                  <td>{r.owner ? <>{r.owner.name}<small>{r.owner.email}</small></> : "—"}</td>
                  <td>{r.plan?.name ?? "—"}
                    <small className={`pill plan-${r.planState}`}>{planStateLabels[r.planState]}</small>
                    {r.planState === "active" && left !== null && <small>còn {left} ngày · đến {formatDate(r.subscriptionExpireTime)}</small>}
                    {r.planState === "expired" && <small>hết hạn {formatDate(r.subscriptionExpireTime)}</small>}</td>
                  <td>{r.branchCount}{r.plan ? ` / ${r.plan.numberOfBranch}` : ""}</td>
                  <td><span className={`pill status-${r.status}`}>{r.status === "active" ? "Hoạt động" : "Bị khoá"}</span></td>
                  <td className="wf1-row-actions" onClick={(e) => e.stopPropagation()}>
                    <button className={`button button-small ${r.status === "active" ? "danger" : "primary"}`} type="button"
                      onClick={() => { setToggleError(""); setToggle(r); }}>
                      {r.status === "active" ? <><Lock size={13} /> Khoá</> : <><LockOpen size={13} /> Mở khoá</>}</button>
                    <button className="button button-small" type="button" onClick={() => setParam("open", r.id)}>Chi tiết</button>
                  </td>
                </tr>
              );
            })}
            {list.data && list.data.data.length === 0 && <tr><td colSpan={6} className="wf1-empty">Không có nhà hàng phù hợp.</td></tr>}
            {list.loading && !list.data && <tr><td colSpan={6} className="wf1-empty">Đang tải…</td></tr>}
          </tbody>
        </table>
      </div>
      {page && page.totalPages > 1 && <Pager page={page.page} totalPages={page.totalPages} total={page.total}
        onPage={(p) => setParam("page", String(p))} />}
      {toggle && <ConfirmDialog busy={busy} error={toggleError} danger={toggle.status === "active"}
        title={toggle.status === "active" ? "Khoá nhà hàng" : "Mở khoá nhà hàng"}
        confirmLabel={toggle.status === "active" ? "Khoá" : "Mở khoá"}
        message={toggle.status === "active"
          ? `Khoá "${toggle.name}"? Chủ nhà hàng và nhân viên sẽ không dùng được các chức năng quản lý, khách không gọi món được cho tới khi mở khoá.`
          : `Mở khoá "${toggle.name}" để hoạt động trở lại?`}
        onClose={() => setToggle(null)} onConfirm={() => void confirmToggle()} />}
      {openId && <RestaurantDialog id={openId} token={token} onExpired={onExpired}
        onClose={() => setParam("open", "")}
        onChanged={(message) => { onNotice(message); list.reload(); stats.reload(); }} />}
    </section>
  );
}

export function Pager({ page, totalPages, total, onPage }: { page: number; totalPages: number; total: number; onPage: (page: number) => void }) {
  return (
    <nav className="wf1-pager" aria-label="Phân trang">
      <span>{total} kết quả</span>
      <button className="button button-small" type="button" disabled={page <= 1} onClick={() => onPage(page - 1)} aria-label="Trang trước"><ChevronLeft size={15} /></button>
      <span>Trang {page}/{totalPages}</span>
      <button className="button button-small" type="button" disabled={page >= totalPages} onClick={() => onPage(page + 1)} aria-label="Trang sau"><ChevronRight size={15} /></button>
    </nav>
  );
}

function RestaurantDialog({ id, token, onExpired, onClose, onChanged }: {
  id: string; token: string; onExpired: () => void; onClose: () => void; onChanged: (message: string) => void;
}) {
  const detail = useAdminData<{ data: RestaurantDetail }>(`/api/admin/restaurants/${id}`, token, onExpired);
  const [tab, setTab] = useState<"overview" | "payments">("overview");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [confirmLock, setConfirmLock] = useState(false);
  const [copied, setCopied] = useState(false);
  const r = detail.data?.data;

  async function run(path: string, method: string, body: unknown, message: string) {
    setBusy(true);
    setError("");
    const problem = await adminAction(token, path, method, body, onExpired);
    setBusy(false);
    setConfirmLock(false);
    if (problem) { setError(problem); return; }
    detail.reload();
    onChanged(message);
  }

  async function copyEmail(email: string) {
    try { await navigator.clipboard.writeText(email); setCopied(true); setTimeout(() => setCopied(false), 1500); } catch { /* khong co quyen clipboard */ }
  }

  const left = r ? daysLeft(r.subscriptionExpireTime) : null;
  let progress = 0;
  if (r?.subscriptionPurchasedDate && r.subscriptionExpireTime) {
    const start = new Date(r.subscriptionPurchasedDate).getTime();
    const end = new Date(r.subscriptionExpireTime).getTime();
    progress = end > start ? Math.min(100, Math.max(0, ((Date.now() - start) / (end - start)) * 100)) : 100;
  }

  return (
    <AdminDialog title={r ? r.name : "Chi tiết nhà hàng"} onClose={onClose} wide>
      {detail.error && <p className="login-error" role="alert">{detail.error}</p>}
      {!r && !detail.error && <p className="panel-note">Đang tải…</p>}
      {r && <>
        <div className="wf1-tabs" role="tablist">
          <button type="button" role="tab" aria-selected={tab === "overview"} className={tab === "overview" ? "on" : ""} onClick={() => setTab("overview")}>Tổng quan</button>
          <button type="button" role="tab" aria-selected={tab === "payments"} className={tab === "payments" ? "on" : ""} onClick={() => setTab("payments")}>Thanh toán</button>
        </div>

        {tab === "overview" && <>
          <div className="wf1-plan-box">
            <div><strong>{r.plan?.name ?? "Chưa có gói"}</strong>{" "}
              <span className={`pill plan-${r.planState}`}>{planStateLabels[r.planState]}</span>
              <span className={`pill status-${r.status}`}>{r.status === "active" ? "Hoạt động" : "Bị khoá"}</span></div>
            {r.planState !== "none" && <>
              <div className="wf1-bar" aria-hidden="true"><i style={{ width: `${progress}%` }} /></div>
              <small>{formatDate(r.subscriptionPurchasedDate)} → {formatDate(r.subscriptionExpireTime)}
                {left !== null && (left >= 0 ? ` · còn ${left} ngày` : ` · quá hạn ${-left} ngày`)}</small>
            </>}
          </div>

          <dl className="wf1-facts">
            <dt>Chủ nhà hàng</dt>
            <dd>{r.owner ? <>{r.owner.name}{r.owner.phone ? ` · ${r.owner.phone}` : ""}<br />{r.owner.email}{" "}
              <button type="button" className="button button-small" onClick={() => void copyEmail(r.owner!.email)}>
                <Copy size={12} /> {copied ? "Đã chép" : "Chép email"}</button></> : "—"}</dd>
            <dt>Nhân sự</dt><dd>{r.staffCount} tài khoản</dd>
            <dt>Ngày tạo</dt><dd>{formatDate(r.createdAt)}</dd>
            <dt>Chi nhánh</dt>
            <dd>{r.branches.length === 0 ? "Chưa có" : <ul className="wf1-list">
              {r.branches.map((b) => <li key={b.id}><strong>{b.name}</strong>{b.address ? ` · ${b.address}` : ""}{" "}
                <span className={`pill status-${b.isActive ? "active" : "inactive"}`}>{b.isActive ? "Mở" : "Đóng"}</span></li>)}</ul>}
              {r.plan && <small>Dùng {r.branches.length}/{r.plan.numberOfBranch} chi nhánh theo gói</small>}</dd>
          </dl>

          <div className="wf1-links">
            {r.owner && <Link className="button button-small" to={`/admin/users?q=${encodeURIComponent(r.owner.email)}`}>
              <ExternalLink size={12} /> Xem tài khoản chủ</Link>}
            <button type="button" className="button button-small" onClick={() => setTab("payments")}>Xem lịch sử thanh toán</button>
          </div>

          {error && <p className="login-error" role="alert">{error}</p>}
          <div className="wf1-actions">
            {r.status === "active"
              ? <button type="button" className="button danger" disabled={busy} onClick={() => setConfirmLock(true)}>
                  <Lock size={15} /> Khoá nhà hàng</button>
              : <button type="button" className="button primary" disabled={busy}
                  onClick={() => void run(`/api/admin/restaurants/${id}/status`, "PATCH", { status: "active" }, "Đã mở khoá nhà hàng.")}>
                  <LockOpen size={15} /> Mở khoá nhà hàng</button>}
          </div>
          {confirmLock && <ConfirmDialog title="Khoá nhà hàng" danger busy={busy} confirmLabel="Khoá"
            message={`Khoá "${r.name}"? Chủ nhà hàng và nhân viên sẽ không dùng được các chức năng quản lý cho tới khi mở khoá.`}
            onClose={() => setConfirmLock(false)}
            onConfirm={() => void run(`/api/admin/restaurants/${id}/status`, "PATCH", { status: "inactive" }, "Đã khoá nhà hàng.")} />}
        </>}

        {tab === "payments" && <PaymentsTab restaurantId={id} token={token} onExpired={onExpired} />}
      </>}
    </AdminDialog>
  );
}

function PaymentsTab({ restaurantId, token, onExpired }: { restaurantId: string; token: string; onExpired: () => void }) {
  const tx = useAdminData<Page<Tx>>(`/api/admin/transactions?restaurantId=${restaurantId}&page=1&limit=20`, token, onExpired);
  if (tx.error) return <p className="login-error" role="alert">{tx.error}</p>;
  if (!tx.data) return <p className="panel-note">Đang tải…</p>;
  if (tx.data.data.length === 0) return <p className="panel-note">Nhà hàng này chưa có giao dịch mua gói.</p>;
  return (
    <div className="wf1-table-wrap">
      <table className="wf1-table">
        <thead><tr><th>Mã</th><th>Gói</th><th>Số tiền</th><th>Thanh toán</th><th>Hết hạn</th></tr></thead>
        <tbody>
          {tx.data.data.map((t) => (
            <tr key={t.code}><td>{t.code}</td><td>{t.planName}<small>{t.months} tháng</small></td>
              <td>{formatMoney(t.amount)}</td><td>{formatDateTime(t.paidAt)}</td><td>{formatDate(t.expiresAt)}</td></tr>
          ))}
        </tbody>
      </table>
      {tx.data.pagination.total > 20 && <small>Hiển thị 20/{tx.data.pagination.total} giao dịch mới nhất — xem đủ ở trang Giao dịch.</small>}
    </div>
  );
}
