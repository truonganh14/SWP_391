import { Lock, LockOpen, Search, TimerReset } from "lucide-react";
import { useState } from "react";
import { useSearchParams } from "react-router-dom";
import { roleLabels } from "../../../shared/api/auth";
import { ConfirmDialog } from "../components/AdminDialog";
import { adminAction, formatDateTime, useAdminData, userStatusLabels } from "../api/adminApi";
import type { Page } from "../api/adminApi";
import { Pager } from "./AdminRestaurantsPage";

interface UserRow {
  id: string; name: string; email: string; phone: string | null; role: keyof typeof roleLabels;
  status: string; isVerified: boolean; locked: boolean; lockedUntil: string | null;
  restaurantName: string | null; lastLoginAt: string | null; createdAt: string;
}

type Pending = { user: UserRow; action: "ban" | "unban" | "unlock" };
type Props = { token: string; currentUserId: string; onExpired: () => void; onNotice: (message: string) => void };

const actionText = {
  ban: { title: "Khoá tài khoản", label: "Khoá", message: (u: UserRow) => `Khoá ${u.email}? Tài khoản sẽ bị đăng xuất khỏi mọi thiết bị và không đăng nhập được nữa.` },
  unban: { title: "Mở khoá tài khoản", label: "Mở khoá", message: (u: UserRow) => `Mở khoá ${u.email}? Tài khoản sẽ đăng nhập lại được.` },
  unlock: { title: "Mở khoá tạm", label: "Mở khoá tạm", message: (u: UserRow) => `${u.email} đang bị khoá tạm do nhập sai mật khẩu nhiều lần. Mở khoá ngay?` },
};

export default function AdminUsersPage({ token, currentUserId, onExpired, onNotice }: Props) {
  const [params, setParams] = useSearchParams();
  const [q, setQ] = useState(params.get("q") ?? "");
  const [pending, setPending] = useState<Pending>();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const query = new URLSearchParams({ page: params.get("page") ?? "1", limit: "10" });
  for (const key of ["q", "role", "status"]) if (params.get(key)) query.set(key, params.get(key)!);
  const list = useAdminData<Page<UserRow>>(`/api/admin/users?${query}`, token, onExpired);

  function setParam(key: string, value: string) {
    const next = new URLSearchParams(params);
    if (value) next.set(key, value); else next.delete(key);
    if (key !== "page") next.delete("page");
    setParams(next);
  }

  async function confirm() {
    if (!pending) return;
    const { user, action } = pending;
    setBusy(true);
    const problem = action === "unlock"
      ? await adminAction(token, `/api/admin/users/${user.id}/unlock`, "POST", undefined, onExpired)
      : await adminAction(token, `/api/admin/users/${user.id}/status`, "PATCH",
        { status: action === "ban" ? "banned" : "active" }, onExpired);
    setBusy(false);
    if (problem) { setError(problem); return; }
    setPending(undefined);
    onNotice(action === "ban" ? "Đã khoá tài khoản." : "Đã mở khoá tài khoản.");
    list.reload();
  }

  const page = list.data?.pagination;
  return (
    <section className="wf1-page">
      <header className="wf1-header"><div><h1>Tài khoản</h1><p>Mọi tài khoản trên hệ thống: chủ nhà hàng, quản lý, nhân viên, bếp.</p></div></header>
      <form className="wf1-toolbar" role="search" onSubmit={(e) => { e.preventDefault(); setParam("q", q.trim()); }}>
        <label className="wf1-search"><Search size={16} aria-hidden="true" />
          <input type="search" placeholder="Tìm theo tên hoặc email" aria-label="Tìm tài khoản" value={q}
            onChange={(e) => setQ(e.target.value)} /></label>
        <select aria-label="Vai trò" value={params.get("role") ?? ""} onChange={(e) => setParam("role", e.target.value)}>
          <option value="">Mọi vai trò</option>
          {Object.entries(roleLabels).map(([role, label]) => <option key={role} value={role}>{label}</option>)}
        </select>
        <select aria-label="Trạng thái" value={params.get("status") ?? ""} onChange={(e) => setParam("status", e.target.value)}>
          <option value="">Mọi trạng thái</option>
          {Object.entries(userStatusLabels).map(([status, label]) => <option key={status} value={status}>{label}</option>)}
        </select>
        <button className="button" type="submit">Tìm</button>
      </form>
      {list.error && <p className="login-error" role="alert">{list.error}</p>}
      <div className="surface wf1-table-wrap">
        <table className="wf1-table">
          <thead><tr><th>Tài khoản</th><th>Vai trò</th><th>Nhà hàng</th><th>Trạng thái</th><th>Đăng nhập gần nhất</th><th /></tr></thead>
          <tbody>
            {list.data?.data.map((u) => {
              const protectedAccount = u.role === "ADMIN" || u.id === currentUserId;
              return (
                <tr key={u.id}>
                  <td><strong>{u.name}</strong><small>{u.email}</small></td>
                  <td>{roleLabels[u.role] ?? u.role}</td>
                  <td>{u.restaurantName ?? "—"}</td>
                  <td>
                    <span className={`pill status-${u.status}`}>{userStatusLabels[u.status] ?? u.status}</span>
                    {!u.isVerified && <small className="pill plan-none">Chưa xác thực</small>}
                    {u.locked && <small className="pill plan-expired">Khoá tạm</small>}
                  </td>
                  <td>{formatDateTime(u.lastLoginAt)}</td>
                  <td className="wf1-row-actions">
                    {!protectedAccount && u.locked && <button className="button button-small" type="button"
                      onClick={() => { setError(""); setPending({ user: u, action: "unlock" }); }}><TimerReset size={14} /> Mở khoá tạm</button>}
                    {!protectedAccount && (u.status === "banned"
                      ? <button className="button button-small" type="button"
                          onClick={() => { setError(""); setPending({ user: u, action: "unban" }); }}><LockOpen size={14} /> Mở khoá</button>
                      : <button className="button button-small danger" type="button"
                          onClick={() => { setError(""); setPending({ user: u, action: "ban" }); }}><Lock size={14} /> Khoá</button>)}
                  </td>
                </tr>
              );
            })}
            {list.data && list.data.data.length === 0 && <tr><td colSpan={6} className="wf1-empty">Không có tài khoản phù hợp.</td></tr>}
            {list.loading && !list.data && <tr><td colSpan={6} className="wf1-empty">Đang tải…</td></tr>}
          </tbody>
        </table>
      </div>
      {page && page.totalPages > 1 && <Pager page={page.page} totalPages={page.totalPages} total={page.total}
        onPage={(p) => setParam("page", String(p))} />}
      {pending && <ConfirmDialog title={actionText[pending.action].title} message={actionText[pending.action].message(pending.user)}
        confirmLabel={actionText[pending.action].label} danger={pending.action === "ban"} busy={busy} error={error}
        onConfirm={() => void confirm()} onClose={() => setPending(undefined)} />}
    </section>
  );
}
