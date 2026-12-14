import { useState } from "react";
import type { FormEvent } from "react";
import AdminDialog, { ConfirmDialog } from "./AdminDialog";
import { adminAction, formatDateTime, formatMoney, useAdminData } from "./adminApi";
import type { Page } from "./adminApi";
import { Pager } from "./AdminRestaurantsPage";

export interface PlanSnapshot {
  planId: string; name: string; numberOfBranch: number; numberOfMonths: number; price: number | null;
}
export interface PlanRequestRow {
  id: string; restaurantId: string; restaurantName: string; plan: PlanSnapshot;
  status: "PENDING" | "APPROVED" | "REJECTED"; note: string | null; rejectReason: string | null;
  decidedAt: string | null; createdAt: string;
}
export interface PlanActivationRow {
  id: string; restaurantId: string; restaurantName: string; plan: PlanSnapshot;
  source: "MANUAL" | "REQUEST"; previousExpireTime: string | null; newExpireTime: string; createdAt: string;
}

export const requestStatusLabels: Record<string, string> = {
  PENDING: "Chờ duyệt", APPROVED: "Đã duyệt", REJECTED: "Đã từ chối",
};
export const activationSourceLabels: Record<string, string> = {
  MANUAL: "Admin kích hoạt", REQUEST: "Duyệt yêu cầu",
};
export const planSummary = (plan: PlanSnapshot) =>
  `${plan.name} · ${plan.numberOfMonths} tháng${plan.price == null ? "" : ` · ${formatMoney(plan.price)}`}`;

type Props = { token: string; onExpired: () => void; onNotice: (message: string) => void };

/** WF1: ADMIN duyet / tu choi yeu cau mua goi cua OWNER va xem lich su kich hoat goi. */
export default function AdminPlanRequestsPage({ token, onExpired, onNotice }: Props) {
  const [tab, setTab] = useState<"requests" | "history">("requests");
  return (
    <section className="wf1-page">
      <header className="wf1-header">
        <div><h1>Yêu cầu gói</h1><p>Duyệt yêu cầu mua / gia hạn gói của chủ nhà hàng và xem lịch sử kích hoạt.</p></div>
      </header>
      <div className="wf1-toolbar" role="tablist">
        <button type="button" role="tab" aria-selected={tab === "requests"}
          className={`button ${tab === "requests" ? "primary" : ""}`} onClick={() => setTab("requests")}>Yêu cầu</button>
        <button type="button" role="tab" aria-selected={tab === "history"}
          className={`button ${tab === "history" ? "primary" : ""}`} onClick={() => setTab("history")}>Lịch sử kích hoạt</button>
      </div>
      {tab === "requests"
        ? <RequestsTab token={token} onExpired={onExpired} onNotice={onNotice} />
        : <HistoryTab token={token} onExpired={onExpired} />}
    </section>
  );
}

function RequestsTab({ token, onExpired, onNotice }: Props) {
  const [status, setStatus] = useState("PENDING");
  const [page, setPage] = useState(1);
  const query = new URLSearchParams({ page: String(page), limit: "10" });
  if (status) query.set("status", status);
  const list = useAdminData<Page<PlanRequestRow>>(`/api/admin/plan-requests?${query}`, token, onExpired);
  const [approving, setApproving] = useState<PlanRequestRow>();
  const [rejecting, setRejecting] = useState<PlanRequestRow>();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  async function approve() {
    if (!approving) return;
    setBusy(true);
    const problem = await adminAction(token, `/api/admin/plan-requests/${approving.id}/approve`, "POST", {}, onExpired);
    setBusy(false);
    if (problem) { setError(problem); return; }
    setApproving(undefined);
    onNotice("Đã duyệt và kích hoạt gói.");
    list.reload();
  }

  const pagination = list.data?.pagination;
  return (
    <>
      <div className="wf1-toolbar">
        <select aria-label="Trạng thái yêu cầu" value={status} onChange={(e) => { setStatus(e.target.value); setPage(1); }}>
          <option value="PENDING">Chờ duyệt</option><option value="APPROVED">Đã duyệt</option>
          <option value="REJECTED">Đã từ chối</option><option value="">Tất cả</option>
        </select>
      </div>
      {list.error && <p className="login-error" role="alert">{list.error}</p>}
      <div className="surface wf1-table-wrap">
        <table className="wf1-table">
          <thead><tr><th>Nhà hàng</th><th>Gói yêu cầu</th><th>Ghi chú</th><th>Gửi lúc</th><th>Trạng thái</th><th /></tr></thead>
          <tbody>
            {list.data?.data.map((r) => (
              <tr key={r.id}>
                <td><strong>{r.restaurantName}</strong></td>
                <td>{planSummary(r.plan)}</td>
                <td>{r.note ?? "—"}{r.rejectReason && <small>Lý do từ chối: {r.rejectReason}</small>}</td>
                <td>{formatDateTime(r.createdAt)}</td>
                <td><span className={`pill ${r.status === "PENDING" ? "" : r.status === "APPROVED" ? "status-active" : "status-inactive"}`}>
                  {requestStatusLabels[r.status]}</span></td>
                <td>
                  {r.status === "PENDING" && (
                    <div className="wf1-actions">
                      <button className="button button-small primary" type="button"
                        onClick={() => { setError(""); setApproving(r); }}>Duyệt</button>
                      <button className="button button-small danger" type="button"
                        onClick={() => setRejecting(r)}>Từ chối</button>
                    </div>
                  )}
                </td>
              </tr>
            ))}
            {list.data && list.data.data.length === 0 && <tr><td colSpan={6} className="wf1-empty">Không có yêu cầu.</td></tr>}
            {list.loading && !list.data && <tr><td colSpan={6} className="wf1-empty">Đang tải…</td></tr>}
          </tbody>
        </table>
      </div>
      {pagination && pagination.totalPages > 1 && <Pager page={pagination.page} totalPages={pagination.totalPages}
        total={pagination.total} onPage={setPage} />}
      {approving && <ConfirmDialog title="Duyệt yêu cầu"
        message={`Kích hoạt gói "${planSummary(approving.plan)}" cho ${approving.restaurantName}? Hãy chắc chắn đã nhận được tiền.`}
        confirmLabel="Duyệt và kích hoạt" busy={busy} error={error} onConfirm={() => void approve()}
        onClose={() => setApproving(undefined)} />}
      {rejecting && <RejectDialog request={rejecting} token={token} onExpired={onExpired}
        onClose={() => setRejecting(undefined)}
        onDone={() => { setRejecting(undefined); onNotice("Đã từ chối yêu cầu."); list.reload(); }} />}
    </>
  );
}

function RejectDialog({ request, token, onExpired, onClose, onDone }: {
  request: PlanRequestRow; token: string; onExpired: () => void; onClose: () => void; onDone: () => void;
}) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const reason = String(new FormData(event.currentTarget).get("reason")).trim();
    if (!reason) { setError("Vui lòng nhập lý do từ chối."); return; }
    setBusy(true);
    const problem = await adminAction(token, `/api/admin/plan-requests/${request.id}/reject`, "POST", { reason }, onExpired);
    setBusy(false);
    if (problem) { setError(problem); return; }
    onDone();
  }

  return (
    <AdminDialog title="Từ chối yêu cầu" onClose={onClose}>
      <form className="wf1-form" onSubmit={(e) => void submit(e)}>
        <p>{request.restaurantName}: {planSummary(request.plan)}</p>
        <label>Lý do từ chối<textarea name="reason" maxLength={500} rows={3} required /></label>
        {error && <p className="login-error" role="alert">{error}</p>}
        <div className="wf1-actions">
          <button type="button" className="button" onClick={onClose} disabled={busy}>Huỷ</button>
          <button type="submit" className="button danger" disabled={busy}>{busy ? "Đang xử lý…" : "Từ chối"}</button>
        </div>
      </form>
    </AdminDialog>
  );
}

function HistoryTab({ token, onExpired }: Pick<Props, "token" | "onExpired">) {
  const [page, setPage] = useState(1);
  const list = useAdminData<Page<PlanActivationRow>>(`/api/admin/plan-history?page=${page}&limit=10`, token, onExpired);
  const pagination = list.data?.pagination;
  return (
    <>
      {list.error && <p className="login-error" role="alert">{list.error}</p>}
      <div className="surface wf1-table-wrap">
        <table className="wf1-table">
          <thead><tr><th>Thời điểm</th><th>Nhà hàng</th><th>Gói</th><th>Nguồn</th><th>Hạn cũ</th><th>Hạn mới</th></tr></thead>
          <tbody>
            {list.data?.data.map((a) => (
              <tr key={a.id}>
                <td>{formatDateTime(a.createdAt)}</td>
                <td><strong>{a.restaurantName}</strong></td>
                <td>{planSummary(a.plan)}</td>
                <td>{activationSourceLabels[a.source] ?? a.source}</td>
                <td>{formatDateTime(a.previousExpireTime)}</td>
                <td>{formatDateTime(a.newExpireTime)}</td>
              </tr>
            ))}
            {list.data && list.data.data.length === 0 && <tr><td colSpan={6} className="wf1-empty">Chưa có lần kích hoạt nào.</td></tr>}
            {list.loading && !list.data && <tr><td colSpan={6} className="wf1-empty">Đang tải…</td></tr>}
          </tbody>
        </table>
      </div>
      {pagination && pagination.totalPages > 1 && <Pager page={pagination.page} totalPages={pagination.totalPages}
        total={pagination.total} onPage={setPage} />}
    </>
  );
}
