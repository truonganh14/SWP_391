import { CheckCircle2, Search, XCircle } from "lucide-react";
import { useEffect, useState } from "react";
import type { FormEvent } from "react";
import { apiJson, AuthError } from "@/shared/auth";
import { ConfirmDialog } from "./AdminDialog";
import { adminAction, formatDateTime, formatMoney, useAdminData } from "./adminApi";

interface BillingConfig {
  bankBin: string; accountNumber: string; accountName: string; configured: boolean;
  source: "database" | "environment" | "none"; cassoWebhookConfigured: boolean;
}
interface PendingRow {
  code: string; restaurantId: string; restaurantName: string; ownerEmail: string | null;
  planName: string; months: number; amount: number; createdAt: string;
}

type Props = { token: string; onExpired: () => void; onNotice: (message: string) => void };

const BANKS: [string, string][] = [
  ["970436", "Vietcombank"], ["970415", "VietinBank"], ["970418", "BIDV"], ["970405", "Agribank"],
  ["970422", "MB Bank"], ["970407", "Techcombank"], ["970416", "ACB"], ["970432", "VPBank"],
  ["970423", "TPBank"], ["970403", "Sacombank"], ["970441", "VIB"], ["970448", "OCB"],
];

export default function AdminBillingPage({ token, onExpired, onNotice }: Props) {
  const config = useAdminData<{ data: BillingConfig }>("/api/admin/billing/config", token, onExpired);
  const pending = useAdminData<{ data: PendingRow[] }>("/api/admin/billing/pending", token, onExpired);
  const [form, setForm] = useState({ bankBin: "", accountNumber: "", accountName: "" });
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [lookupMsg, setLookupMsg] = useState("");
  const [action, setAction] = useState<{ row: PendingRow; kind: "confirm" | "cancel" } | null>(null);
  const [actionError, setActionError] = useState("");
  const c = config.data?.data;

  useEffect(() => {
    if (c) setForm({ bankBin: c.bankBin, accountNumber: c.accountNumber, accountName: c.accountName });
  }, [c?.bankBin, c?.accountNumber, c?.accountName]); // eslint-disable-line react-hooks/exhaustive-deps

  async function save(e: FormEvent) {
    e.preventDefault();
    setBusy(true); setError("");
    const problem = await adminAction(token, "/api/admin/billing/config", "PUT", form, onExpired);
    setBusy(false);
    if (problem) { setError(problem); return; }
    onNotice("Đã lưu cấu hình thanh toán.");
    config.reload();
  }

  async function lookup() {
    setLookupMsg("Đang tra cứu…");
    try {
      const res = await apiJson<{ data: { accountName: string } }>("/api/admin/billing/lookup", token,
        { method: "POST", body: { bankPin: form.bankBin, accountNumber: form.accountNumber } });
      setForm((f) => ({ ...f, accountName: res.data.accountName }));
      setLookupMsg("Đã điền tên chủ tài khoản.");
    } catch (failure) {
      setLookupMsg(failure instanceof AuthError ? failure.message : "Không tra cứu được, hãy nhập tay.");
    }
  }

  async function runAction() {
    if (!action) return;
    setBusy(true); setActionError("");
    const confirm = action.kind === "confirm";
    const problem = await adminAction(token, confirm
      ? `/api/admin/billing/pending/${action.row.code}/confirm` : `/api/admin/billing/pending/${action.row.code}`,
      confirm ? "POST" : "DELETE", undefined, onExpired);
    setBusy(false);
    if (problem) { setActionError(problem); return; }
    onNotice(confirm ? "Đã xác nhận thanh toán, gói đã được kích hoạt." : "Đã huỷ yêu cầu chuyển khoản.");
    setAction(null);
    pending.reload();
  }

  const qr = form.bankBin.length === 6 && form.accountNumber.length >= 6
    ? `https://img.vietqr.io/image/${form.bankBin}-${form.accountNumber}-compact2.svg?amount=10000&addInfo=SUBTEST&accountName=${encodeURIComponent(form.accountName)}`
    : "";
  const rows = pending.data?.data ?? [];

  return (
    <section className="wf1-page">
      <header className="wf1-header"><div><h1>Cấu hình thanh toán</h1>
        <p>Tài khoản nhận tiền khi chủ nhà hàng mua gói, và xác nhận thủ công các khoản đã chuyển.</p></div></header>

      <div className="surface wf1-panel">
        <h2>Tài khoản nhận tiền mua gói</h2>
        {c && <p className={c.configured ? "panel-note" : "login-error"} role="status">
          {c.configured
            ? `Đang dùng cấu hình từ ${c.source === "database" ? "trang này" : "biến môi trường (PLATFORM_BILLING_*)"}.`
            : "Chưa cấu hình: chủ nhà hàng bấm mua gói sẽ chưa ra mã QR."}</p>}
        <form className="wf1-bill-form" onSubmit={(e) => void save(e)}>
          <label>Ngân hàng
            <select value={form.bankBin} onChange={(e) => setForm({ ...form, bankBin: e.target.value })} required>
              <option value="">Chọn ngân hàng</option>
              {BANKS.map(([bin, name]) => <option key={bin} value={bin}>{name} ({bin})</option>)}
              {form.bankBin && !BANKS.some(([b]) => b === form.bankBin) && <option value={form.bankBin}>BIN {form.bankBin}</option>}
            </select></label>
          <label>Số tài khoản
            <input value={form.accountNumber} inputMode="numeric" pattern="[0-9]{6,20}" required
              onChange={(e) => setForm({ ...form, accountNumber: e.target.value.replace(/\D/g, "") })} /></label>
          <label>Tên chủ tài khoản
            <span className="wf1-inline">
              <input value={form.accountName} required minLength={2} maxLength={120}
                onChange={(e) => setForm({ ...form, accountName: e.target.value })} />
              <button type="button" className="button button-small" onClick={() => void lookup()}
                disabled={form.bankBin.length !== 6 || form.accountNumber.length < 6}><Search size={13} /> Tra cứu</button>
            </span>
            {lookupMsg && <small>{lookupMsg}</small>}</label>
          {error && <p className="login-error" role="alert">{error}</p>}
          <div className="wf1-actions"><button className="button primary" type="submit" disabled={busy}>Lưu cấu hình</button></div>
        </form>
        {qr && <figure className="wf1-qr"><img src={qr} alt="QR thử" width={180} /><figcaption>QR thử (10.000 ₫)</figcaption></figure>}
        {c && <small>Xác nhận tự động qua Casso: {c.cassoWebhookConfigured
          ? "đã cấu hình webhook." : "chưa cấu hình (PLATFORM_BILLING_CASSO_SECRET). Dùng xác nhận thủ công bên dưới."}</small>}
      </div>

      <div className="surface wf1-panel">
        <h2>Yêu cầu chuyển khoản đang chờ ({rows.length})</h2>
        {pending.error && <p className="login-error" role="alert">{pending.error}</p>}
        <div className="wf1-table-wrap">
          <table className="wf1-table">
            <thead><tr><th>Nhà hàng</th><th>Gói</th><th>Số tiền</th><th>Nội dung CK</th><th>Tạo lúc</th><th /></tr></thead>
            <tbody>
              {rows.map((r) => (
                <tr key={r.code}>
                  <td><strong>{r.restaurantName}</strong><small>{r.ownerEmail ?? ""}</small></td>
                  <td>{r.planName}<small>{r.months} tháng</small></td>
                  <td>{formatMoney(r.amount)}</td><td><code>{r.code}</code></td><td>{formatDateTime(r.createdAt)}</td>
                  <td className="wf1-row-actions">
                    <button className="button button-small primary" type="button" onClick={() => { setActionError(""); setAction({ row: r, kind: "confirm" }); }}>
                      <CheckCircle2 size={13} /> Đã nhận tiền</button>
                    <button className="button button-small danger" type="button" onClick={() => { setActionError(""); setAction({ row: r, kind: "cancel" }); }}>
                      <XCircle size={13} /> Huỷ</button>
                  </td>
                </tr>
              ))}
              {pending.data && rows.length === 0 && <tr><td colSpan={6} className="wf1-empty">Không có yêu cầu nào đang chờ.</td></tr>}
            </tbody>
          </table>
        </div>
        <small>Chỉ bấm "Đã nhận tiền" sau khi kiểm tra tài khoản ngân hàng đã nhận đúng số tiền và nội dung chuyển khoản.</small>
      </div>

      {action && <ConfirmDialog busy={busy} error={actionError} danger={action.kind === "cancel"}
        title={action.kind === "confirm" ? "Xác nhận đã nhận tiền" : "Huỷ yêu cầu chuyển khoản"}
        confirmLabel={action.kind === "confirm" ? "Xác nhận & kích hoạt gói" : "Huỷ yêu cầu"}
        message={action.kind === "confirm"
          ? `Xác nhận đã nhận ${formatMoney(action.row.amount)} (${action.row.code}) từ "${action.row.restaurantName}"? Gói ${action.row.planName} ${action.row.months} tháng sẽ được kích hoạt ngay.`
          : `Huỷ yêu cầu ${action.row.code} của "${action.row.restaurantName}"? Chủ nhà hàng có thể tạo yêu cầu mới.`}
        onClose={() => setAction(null)} onConfirm={() => void runAction()} />}
    </section>
  );
}
