import { AlarmClock, Ban, Banknote, Building2, CircleCheck, CircleX, RefreshCw, ScrollText, Store, UserCheck, UserX, UsersRound } from "lucide-react";
import { Link } from "react-router-dom";
import { roleLabels } from "@/shared/auth";
import { formatDate, formatMoney, useAdminData } from "./adminApi";

interface Summary {
  restaurants: { total: number; active: number; locked: number; newLast30Days: number };
  plans: { active: number; expiringIn7Days: number; expired: number; none: number;
    byPlan: { id: string; name: string; restaurants: number; expired: number }[] };
  revenue: Record<"today" | "last7Days" | "last30Days", { amount: number; payments: number }>;
  users: { total: number; active: number; banned: number; inactive: number; byRole: Record<string, number> };
  expiringSoon: { id: string; name: string; subscriptionExpireTime: string }[];
}

export default function AdminDashboardPage({ token, onExpired }: { token: string; onExpired: () => void }) {
  const { data, error, loading, reload } = useAdminData<{ data: Summary }>("/api/admin/dashboard", token, onExpired);
  const s = data?.data;
  const cards = s ? [
    { label: "Tổng nhà hàng", value: s.restaurants.total, icon: Store },
    { label: "Nhà hàng hoạt động", value: s.restaurants.active, icon: CircleCheck },
    { label: "Nhà hàng bị khoá", value: s.restaurants.locked, icon: Ban },
    { label: "Mới trong 30 ngày", value: s.restaurants.newLast30Days, icon: Building2 },
    { label: "Gói còn hạn", value: s.plans.active, icon: ScrollText },
    { label: "Sắp hết hạn (7 ngày)", value: s.plans.expiringIn7Days, icon: AlarmClock },
    { label: "Gói đã hết hạn", value: s.plans.expired, icon: CircleX },
    { label: "Tổng tài khoản", value: s.users.total, icon: UsersRound },
    { label: "Tài khoản hoạt động", value: s.users.active, icon: UserCheck },
    { label: "Tài khoản bị khoá", value: s.users.banned, icon: UserX },
  ] : [];

  const revenueCards = s ? [
    { label: "Doanh thu hôm nay", value: s.revenue.today },
    { label: "Doanh thu 7 ngày", value: s.revenue.last7Days },
    { label: "Doanh thu 30 ngày", value: s.revenue.last30Days },
  ] : [];

  return (
    <section className="wf1-page">
      <header className="wf1-header">
        <div><h1>Tổng quan hệ thống</h1><p>Số liệu toàn bộ nhà hàng trên DineAura.</p></div>
        <button className="button" type="button" onClick={reload} disabled={loading}><RefreshCw size={15} /> Làm mới</button>
      </header>
      {error && <p className="login-error" role="alert">{error}</p>}
      {loading && !s && <p className="panel-note" role="status">Đang tải số liệu…</p>}
      {s && <>
        <div className="card-grid">
          {revenueCards.map(({ label, value }) => (
            <article className="surface stat-card" key={label}>
              <span className="stat-label">{label}</span>
              <span className="tile-icon"><Banknote size={18} /></span>
              <strong>{formatMoney(value.amount)}</strong>
              <span className="stat-label">{value.payments} giao dịch</span>
            </article>
          ))}
        </div>
        <div className="card-grid">
          {cards.map(({ label, value, icon: Icon }) => (
            <article className="surface stat-card" key={label}>
              <span className="stat-label">{label}</span>
              <span className="tile-icon"><Icon size={18} /></span>
              <strong>{value}</strong>
            </article>
          ))}
        </div>
        <div className="wf1-columns">
          <article className="surface wf1-panel">
            <h2>Sắp hết hạn trong 7 ngày</h2>
            {s.expiringSoon.length === 0 ? <p className="panel-note">Không có nhà hàng nào.</p> : (
              <ul className="wf1-list">
                {s.expiringSoon.map((r) => (
                  <li key={r.id}><Link to={`/admin/restaurants?open=${r.id}`}>{r.name}</Link>
                    <span>{formatDate(r.subscriptionExpireTime)}</span></li>
                ))}
              </ul>
            )}
          </article>
          <article className="surface wf1-panel">
            <h2>Số nhà hàng đang dùng từng gói</h2>
            <ul className="wf1-list">
              {s.plans.byPlan.map((p) => <li key={p.id}><span>{p.name}{p.expired > 0 ? ` (${p.expired} đã hết hạn)` : ""}</span><strong>{p.restaurants}</strong></li>)}
              <li><span>Chưa có gói</span><strong>{s.plans.none}</strong></li>
            </ul>
          </article>
          <article className="surface wf1-panel">
            <h2>Tài khoản theo vai trò</h2>
            <ul className="wf1-list">
              {Object.entries(s.users.byRole).map(([role, count]) => (
                <li key={role}><span>{roleLabels[role as keyof typeof roleLabels] ?? role}</span><strong>{count}</strong></li>
              ))}
              <li><span>Bị khoá</span><strong>{s.users.banned}</strong></li>
            </ul>
          </article>
        </div>
      </>}
    </section>
  );
}
