import { ChevronLeft, ChevronRight, Lock, LockOpen, Search } from "lucide-react";
import { useState } from "react";
import type { FormEvent } from "react";
import { useSearchParams } from "react-router-dom";
import AdminDialog, { ConfirmDialog } from "../components/AdminDialog";
import { adminAction, formatDate, formatMoney, planStateLabels, useAdminData } from "../api/adminApi";
import type { Page } from "../api/adminApi";
import type { Plan } from "./AdminPlansPage";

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

type Props = { token: string; onExpired: () => void; onNotice: (message: string) => void };

export default function AdminRestaurantsPage({ token, onExpired, onNotice }: Props) {
  const [params, setParams] = useSearchParams();
  const [q, setQ] = useState(params.get("q") ?? "");
  const query = new URLSearchParams({ page: params.get("page") ?? "1", limit: "10" });
  for (const key of ["q", "status", "planState"]) if (params.get(key)) query.set(key, params.get(key)!);
  const list = useAdminData<Page<RestaurantRow>>(`/api/admin/restaurants?${query}`, token, onExpired);
  const openId = params.get("open");

  function setParam(key: string, value: string) {
    const next = new URLSearchParams(params);
    if (value) next.set(key, value); else next.delete(key);
    if (key !== "page" && key !== "open") next.delete("page");
    setParams(next);
  }

  const page = list.data?.pagination;
  return (
    <section className="wf1-page">
      <header className="wf1-header"><div><h1>Nhà hàng</h1><p>Khoá / mở nhà hàng, kích hoạt và gia hạn gói dịch vụ.</p></div></header>
      <form className="wf1-toolbar" role="search" onSubmit={(e) => { e.preventDefault(); setParam("q", q.trim()); }}>
        <label className="wf1-search"><Search size={16} aria-hidden="true" />
          <input type="search" placeholder="Tìm theo tên hoặc slug" aria-label="Tìm nhà hàng" value={q}
            onChange={(e) => setQ(e.target.value)} /></label>
        <select aria-label="Trạng thái" value={params.get("status") ?? ""} onChange={(e) => setParam("status", e.target.value)}>
          <option value="">Mọi trạng thái</option><option value="active">Đang hoạt động</option><option value="inactive">Bị khoá</option>
        </select>
        <select aria-label="Tình trạng gói" value={params.get("planState") ?? ""} onChange={(e) => setParam("planState", e.target.value)}>
          <option value="">Mọi tình trạng gói</option><option value="active">Còn hạn</option>
          <option value="expired">Hết hạn</option><option value="none">Chưa có gói</option>
        </select>
        <button className="button" type="submit">Tìm</button>
      </form>
      {list.error && <p className="login-error" role="alert">{list.error}</p>}
      <div className="surface wf1-table-wrap">
        <table className="wf1-table">
          <thead><tr><th>Nhà hàng</th><th>Chủ nhà hàng</th><th>Gói</th><th>Hết hạn</th><th>Chi nhánh</th><th>Trạng thái</th><th /></tr></thead>
          <tbody>
            {list.data?.data.map((r) => (
              <tr key={r.id}>
                <td><strong>{r.name}</strong><small>/{r.slug}</small></td>
                <td>{r.owner ? <>{r.owner.name}<small>{r.owner.email}</small></> : "—"}</td>
                <td>{r.plan?.name ?? "—"}<small className={`pill plan-${r.planState}`}>{planStateLabels[r.planState]}</small></td>
                <td>{formatDate(r.subscriptionExpireTime)}</td>
                <td>{r.branchCount}</td>
                <td><span className={`pill status-${r.status}`}>{r.status === "active" ? "Hoạt động" : "Bị khoá"}</span></td>
                <td><button className="button button-small" type="button" onClick={() => setParam("open", r.id)}>Chi tiết</button></td>
              </tr>
            ))}
            {list.data && list.data.data.length === 0 && <tr><td colSpan={7} className="wf1-empty">Không có nhà hàng phù hợp.</td></tr>}
            {list.loading && !list.data && <tr><td colSpan={7} className="wf1-empty">Đang tải…</td></tr>}
          </tbody>
        </table>
      </div>
      {page && page.totalPages > 1 && <Pager page={page.page} totalPages={page.totalPages} total={page.total}
        onPage={(p) => setParam("page", String(p))} />}
      {openId && <RestaurantDialog id={openId} token={token} onExpired={onExpired}
        onClose={() => setParam("open", "")}
        onChanged={(message) => { onNotice(message); list.reload(); }} />}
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
  const plans = useAdminData<{ data: Plan[] }>("/api/admin/plans", token, onExpired);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [planId, setPlanId] = useState("");
  const [confirmLock, setConfirmLock] = useState(false);
  const r = detail.data?.data;
  const selectedPlan = plans.data?.data.find((p) => p.id === (planId || r?.plan?.id));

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

  function activate(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const values = new FormData(event.currentTarget);
    void run(`/api/admin/restaurants/${id}/plan`, "POST",
      { planId: String(values.get("planId")), numberOfMonths: Number(values.get("months")) }, "Đã kích hoạt / gia hạn gói.");
  }

  return (
    <AdminDialog title={r ? r.name : "Chi tiết nhà hàng"} onClose={onClose} wide>
      {detail.error && <p className="login-error" role="alert">{detail.error}</p>}
      {!r && !detail.error && <p className="panel-note">Đang tải…</p>}
      {r && <>
        <dl className="wf1-facts">
          <dt>Chủ nhà hàng</dt><dd>{r.owner ? `${r.owner.name} · ${r.owner.email}${r.owner.phone ? ` · ${r.owner.phone}` : ""}` : "—"}</dd>
          <dt>Trạng thái</dt><dd><span className={`pill status-${r.status}`}>{r.status === "active" ? "Hoạt động" : "Bị khoá"}</span></dd>
          <dt>Gói hiện tại</dt><dd>{r.plan?.name ?? "Chưa có"} <span className={`pill plan-${r.planState}`}>{planStateLabels[r.planState]}</span></dd>
          <dt>Kích hoạt / hết hạn</dt><dd>{formatDate(r.subscriptionPurchasedDate)} → {formatDate(r.subscriptionExpireTime)}</dd>
          <dt>Chi nhánh</dt><dd>{r.branches.length ? r.branches.map((b) => b.name).join(", ") : "Chưa có"}</dd>
          <dt>Nhân sự</dt><dd>{r.staffCount} tài khoản</dd>
          <dt>Ngày tạo</dt><dd>{formatDate(r.createdAt)}</dd>
        </dl>

        <h3>Kích hoạt / gia hạn gói</h3>
        <p className="panel-note">Cùng gói và còn hạn: cộng thêm vào ngày hết hạn. Đổi gói hoặc đã hết hạn: tính từ hôm nay.</p>
        <form className="wf1-inline-form" onSubmit={activate}>
          <select name="planId" aria-label="Gói" required value={planId || r.plan?.id || ""} onChange={(e) => setPlanId(e.target.value)}>
            <option value="" disabled>Chọn gói</option>
            {plans.data?.data.filter((p) => p.isActive || p.id === r.plan?.id).map((p) => (
              <option key={p.id} value={p.id}>{p.name} ({p.numberOfBranch} chi nhánh)</option>
            ))}
          </select>
          <select name="months" aria-label="Số tháng" defaultValue="1" key={selectedPlan?.id}>
            {(selectedPlan?.price.length ? selectedPlan.price : [{ numberOfMonths: 1, price: 0 }]).map((p) => (
              <option key={p.numberOfMonths} value={p.numberOfMonths}>{p.numberOfMonths} tháng · {formatMoney(p.price)}</option>
            ))}
          </select>
          <button className="button primary" type="submit" disabled={busy}>Kích hoạt</button>
        </form>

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
    </AdminDialog>
  );
}
