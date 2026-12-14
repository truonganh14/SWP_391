import { useState } from "react";
import type { FormEvent } from "react";
import AdminDialog from "@/features/admin/AdminDialog";
import type { Plan } from "@/features/admin/AdminPlansPage";
import { rightNames } from "@/features/admin/AdminPlansPage";
import {
  activationSourceLabels, planSummary, requestStatusLabels,
} from "@/features/admin/AdminPlanRequestsPage";
import type { PlanActivationRow, PlanRequestRow } from "@/features/admin/AdminPlanRequestsPage";
import { adminAction, formatDate, formatDateTime, formatMoney, useAdminData } from "@/features/admin/adminApi";
import type { RestaurantProfile } from "@/features/restaurant/restaurant";

type OwnerPlan = Omit<Plan, "restaurantCount"> & { isCurrent: boolean };
type History = { requests: PlanRequestRow[]; activations: PlanActivationRow[] };
type Props = { token: string; restaurant: RestaurantProfile; onExpired: () => void; onNotice: (message: string) => void };

/** WF1: OWNER xem goi, gui yeu cau mua / gia han (ADMIN duyet) va xem lich su. Khong thanh toan online (spec 2.2). */
export default function SubscriptionPage({ token, restaurant, onExpired, onNotice }: Props) {
  const plans = useAdminData<{ data: OwnerPlan[] }>("/api/plans", token, onExpired);
  const history = useAdminData<{ data: History }>("/api/owner/plan-requests", token, onExpired);
  const [choosing, setChoosing] = useState<OwnerPlan>();
  const list = plans.data?.data ?? [];
  const current = list.find((p) => p.isCurrent);
  const requests = history.data?.data.requests ?? [];
  const activations = history.data?.data.activations ?? [];
  const pending = requests.find((r) => r.status === "PENDING");
  const expire = restaurant.subscriptionExpireTime;
  const expired = !!expire && new Date(expire).getTime() < Date.now();

  return (
    <section className="wf1-page">
      <header className="wf1-header">
        <div><h1>Gói dịch vụ</h1><p>Gói của nhà hàng {restaurant.name} và các gói đang bán.</p></div>
      </header>
      <article className="surface wf1-plan">
        <header>
          <h2>Gói hiện tại</h2>
          {restaurant.subscriptionId && (
            <span className={`pill ${expired ? "status-inactive" : "status-active"}`}>{expired ? "Hết hạn" : "Còn hạn"}</span>
          )}
        </header>
        {restaurant.subscriptionId
          ? <p><strong>{current?.name ?? "Gói đã ngừng cung cấp"}</strong> · hết hạn {formatDate(expire)}</p>
          : <p className="panel-note">Nhà hàng chưa có gói dịch vụ.</p>}
        {pending
          ? <p className="panel-note" role="status">Đang chờ quản trị viên duyệt: {planSummary(pending.plan)}.</p>
          : <p className="panel-note">Chọn gói bên dưới để gửi yêu cầu mua hoặc gia hạn. Sau khi chuyển khoản, quản trị viên sẽ duyệt và kích hoạt.</p>}
      </article>
      {plans.error && <p className="login-error" role="alert">{plans.error}</p>}
      {plans.loading && !plans.data && <p className="panel-note">Đang tải…</p>}
      {plans.data && list.length === 0 && <p className="panel-note">Hiện chưa có gói nào đang bán.</p>}
      <div className="wf1-plan-grid">
        {list.map((p) => (
          <article key={p.id} className={`surface wf1-plan ${p.isActive ? "" : "inactive"}`}>
            <header>
              <h2>{p.name}</h2>
              {p.isCurrent && <span className="pill status-active">Đang dùng</span>}
              {!p.isActive && <span className="pill status-inactive">Ngừng bán</span>}
            </header>
            {p.description && <p className="panel-note">{p.description}</p>}
            <p><strong>{p.numberOfBranch}</strong> chi nhánh</p>
            <ul className="wf1-list">
              {p.price.map((price) => (
                <li key={price.numberOfMonths}><span>{price.numberOfMonths} tháng</span><strong>{formatMoney(price.price)}</strong></li>
              ))}
            </ul>
            <div className="wf1-tags">
              {p.allowedRightKeys.map((key) => <span key={key} className="pill">{rightNames[key] ?? key}</span>)}
            </div>
            {p.isActive && (
              <div className="wf1-actions">
                <button className="button button-small primary" type="button" disabled={!!pending}
                  title={pending ? "Đang có yêu cầu chờ duyệt" : undefined} onClick={() => setChoosing(p)}>
                  {p.isCurrent ? "Gia hạn" : "Yêu cầu mua"}
                </button>
              </div>
            )}
          </article>
        ))}
      </div>

      <h2>Lịch sử yêu cầu</h2>
      <div className="surface wf1-table-wrap">
        <table className="wf1-table">
          <thead><tr><th>Gửi lúc</th><th>Gói</th><th>Trạng thái</th><th>Ghi chú</th></tr></thead>
          <tbody>
            {requests.map((r) => (
              <tr key={r.id}>
                <td>{formatDateTime(r.createdAt)}</td>
                <td>{planSummary(r.plan)}</td>
                <td>{requestStatusLabels[r.status]}</td>
                <td>{r.status === "REJECTED" ? `Lý do từ chối: ${r.rejectReason ?? "—"}` : r.note ?? "—"}</td>
              </tr>
            ))}
            {history.data && requests.length === 0 && <tr><td colSpan={4} className="wf1-empty">Chưa có yêu cầu nào.</td></tr>}
          </tbody>
        </table>
      </div>

      <h2>Lịch sử kích hoạt gói</h2>
      <div className="surface wf1-table-wrap">
        <table className="wf1-table">
          <thead><tr><th>Thời điểm</th><th>Gói</th><th>Nguồn</th><th>Hạn mới</th></tr></thead>
          <tbody>
            {activations.map((a) => (
              <tr key={a.id}>
                <td>{formatDateTime(a.createdAt)}</td>
                <td>{planSummary(a.plan)}</td>
                <td>{activationSourceLabels[a.source] ?? a.source}</td>
                <td>{formatDateTime(a.newExpireTime)}</td>
              </tr>
            ))}
            {history.data && activations.length === 0 && <tr><td colSpan={4} className="wf1-empty">Chưa có lần kích hoạt nào.</td></tr>}
          </tbody>
        </table>
      </div>
      {history.error && <p className="login-error" role="alert">{history.error}</p>}

      {choosing && <RequestDialog plan={choosing} token={token} onExpired={onExpired} onClose={() => setChoosing(undefined)}
        onSent={() => { setChoosing(undefined); onNotice("Đã gửi yêu cầu. Vui lòng chờ quản trị viên duyệt."); history.reload(); }} />}
    </section>
  );
}

function RequestDialog({ plan, token, onExpired, onClose, onSent }: {
  plan: OwnerPlan; token: string; onExpired: () => void; onClose: () => void; onSent: () => void;
}) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const values = new FormData(event.currentTarget);
    setBusy(true);
    const problem = await adminAction(token, "/api/owner/plan-requests", "POST", {
      planId: plan.id, numberOfMonths: Number(values.get("months")), note: String(values.get("note")).trim() || undefined,
    }, onExpired);
    setBusy(false);
    if (problem) { setError(problem); return; }
    onSent();
  }

  return (
    <AdminDialog title={`${plan.isCurrent ? "Gia hạn" : "Mua"} gói ${plan.name}`} onClose={onClose}>
      <form className="wf1-form" onSubmit={(e) => void submit(e)}>
        <label>Thời hạn
          <select name="months" defaultValue={plan.price[0]?.numberOfMonths}>
            {plan.price.map((p) => <option key={p.numberOfMonths} value={p.numberOfMonths}>
              {p.numberOfMonths} tháng — {formatMoney(p.price)}</option>)}
          </select>
        </label>
        <label>Ghi chú cho quản trị viên (không bắt buộc)<textarea name="note" maxLength={500} rows={3} /></label>
        <p className="panel-note">Hệ thống không thu tiền online. Sau khi gửi, hãy chuyển khoản theo hướng dẫn của quản trị viên; gói được kích hoạt khi yêu cầu được duyệt.</p>
        {error && <p className="login-error" role="alert">{error}</p>}
        <div className="wf1-actions">
          <button type="button" className="button" onClick={onClose} disabled={busy}>Huỷ</button>
          <button type="submit" className="button primary" disabled={busy}>{busy ? "Đang gửi…" : "Gửi yêu cầu"}</button>
        </div>
      </form>
    </AdminDialog>
  );
}
