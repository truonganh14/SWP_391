import { Pause, Pencil, Play, Plus, Trash2, X } from "lucide-react";
import { useState } from "react";
import type { FormEvent } from "react";
import AdminDialog, { ConfirmDialog } from "./AdminDialog";
import { adminAction, formatMoney, useAdminData } from "./adminApi";

export interface Plan {
  id: string; name: string; description: string | null; order: number;
  allowedRightKeys: string[]; numberOfBranch: number;
  price: { numberOfMonths: number; price: number }[];
  isActive: boolean; restaurantCount: number;
}

type Props = { token: string; onExpired: () => void; onNotice: (message: string) => void };

/** Ten co dau cho cac quyen; quyen moi chua co o day thi dung ten server tra ve. */
const rightNames: Record<string, string> = {
  manage_branch: "Quản lý chi nhánh", manage_room: "Quản lý phòng", manage_table: "Quản lý bàn, mã QR",
  manage_menu: "Quản lý thực đơn", manage_order: "Gọi món, màn hình bếp", manage_payment: "Thanh toán VietQR",
  view_report: "Báo cáo doanh thu",
};

export default function AdminPlansPage({ token, onExpired, onNotice }: Props) {
  const plans = useAdminData<{ data: Plan[] }>("/api/admin/plans", token, onExpired);
  const rights = useAdminData<{ data: Record<string, string> }>("/api/admin/plans/rights", token, onExpired);
  const [editing, setEditing] = useState<Plan | "new">();
  const [deleting, setDeleting] = useState<Plan>();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const rightLabels = Object.fromEntries(Object.entries(rights.data?.data ?? {})
    .map(([key, label]) => [key, rightNames[key] ?? label]));

  /** Bat / tat trang thai ban cua goi ngay tren the (PUT toan bo goi, chi doi isActive). */
  async function toggleSale(plan: Plan) {
    setBusy(true);
    const { id, restaurantCount: _used, ...fields } = plan;
    const problem = await adminAction(token, `/api/admin/plans/${id}`, "PUT", { ...fields, isActive: !plan.isActive }, onExpired);
    setBusy(false);
    if (problem) { onNotice(problem); return; }
    onNotice(plan.isActive ? "Đã chuyển gói sang ngừng bán." : "Đã mở bán lại gói.");
    plans.reload();
  }

  async function remove() {
    if (!deleting) return;
    setBusy(true);
    const problem = await adminAction(token, `/api/admin/plans/${deleting.id}`, "DELETE", undefined, onExpired);
    setBusy(false);
    if (problem) { setError(problem); return; }
    setDeleting(undefined);
    onNotice("Đã xoá gói dịch vụ.");
    plans.reload();
  }

  return (
    <section className="wf1-page">
      <header className="wf1-header">
        <div><h1>Gói dịch vụ</h1><p>Tạo gói, chỉnh sửa giá theo thời hạn, tính năng và trạng thái bán của từng gói.</p></div>
        <button className="button primary" type="button" onClick={() => setEditing("new")}><Plus size={16} /> Thêm gói</button>
      </header>
      {plans.error && <p className="login-error" role="alert">{plans.error}</p>}
      {plans.loading && !plans.data && <p className="panel-note">Đang tải…</p>}
      <div className="wf1-plan-grid">
        {plans.data?.data.map((p) => (
          <article key={p.id} className={`surface wf1-plan ${p.isActive ? "" : "inactive"}`}>
            <header>
              <h2>{p.name}</h2>
              <span className={`pill ${p.isActive ? "status-active" : "status-inactive"}`}>{p.isActive ? "Đang bán" : "Ngừng bán"}</span>
            </header>
            {p.description && <p className="panel-note">{p.description}</p>}
            <p><strong>{p.numberOfBranch}</strong> chi nhánh · <strong>{p.restaurantCount}</strong> nhà hàng đang dùng</p>
            <p className="panel-note">Giá theo thời hạn</p>
            <ul className="wf1-list">
              {p.price.map((price) => <li key={price.numberOfMonths}><span>Thời hạn {price.numberOfMonths} tháng</span><strong>{formatMoney(price.price)}</strong></li>)}
            </ul>
            <div className="wf1-tags">
              {p.allowedRightKeys.map((key) => <span key={key} className="pill">{rightLabels[key] ?? key}</span>)}
            </div>
            <div className="wf1-actions">
              <button className="button button-small" type="button" onClick={() => setEditing(p)}><Pencil size={14} /> Sửa</button>
              <button className="button button-small" type="button" disabled={busy} onClick={() => void toggleSale(p)}>
                {p.isActive ? <><Pause size={14} /> Ngừng bán</> : <><Play size={14} /> Mở bán</>}</button>
              <button className="button button-small danger" type="button" disabled={p.restaurantCount > 0}
                title={p.restaurantCount > 0 ? "Gói đang có nhà hàng dùng: hãy chuyển sang ngừng bán" : undefined}
                onClick={() => { setError(""); setDeleting(p); }}><Trash2 size={14} /> Xoá</button>
            </div>
          </article>
        ))}
      </div>
      {editing && <PlanForm plan={editing === "new" ? undefined : editing} rights={rightLabels} token={token}
        onExpired={onExpired} onClose={() => setEditing(undefined)}
        onSaved={(message) => { setEditing(undefined); onNotice(message); plans.reload(); }} />}
      {deleting && <ConfirmDialog title="Xoá gói dịch vụ" message={`Xoá gói "${deleting.name}"? Không thể hoàn tác.`}
        confirmLabel="Xoá" danger busy={busy} error={error} onConfirm={() => void remove()} onClose={() => setDeleting(undefined)} />}
    </section>
  );
}

function PlanForm({ plan, rights, token, onExpired, onClose, onSaved }: {
  plan?: Plan; rights: Record<string, string>; token: string; onExpired: () => void;
  onClose: () => void; onSaved: (message: string) => void;
}) {
  const [prices, setPrices] = useState(plan?.price.length ? plan.price : [{ numberOfMonths: 1, price: 0 }]);
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const values = new FormData(event.currentTarget);
    const body = {
      name: String(values.get("name")).trim(),
      description: String(values.get("description")).trim() || null,
      order: Number(values.get("order") || 0),
      numberOfBranch: Number(values.get("numberOfBranch")),
      allowedRightKeys: values.getAll("rights").map(String),
      price: prices,
      isActive: values.get("isActive") === "on",
    };
    setBusy(true);
    setError("");
    const problem = await adminAction(token, plan ? `/api/admin/plans/${plan.id}` : "/api/admin/plans",
      plan ? "PUT" : "POST", body, onExpired);
    setBusy(false);
    if (problem) { setError(problem); return; }
    onSaved(plan ? "Đã cập nhật gói dịch vụ." : "Đã tạo gói dịch vụ.");
  }

  const updatePrice = (index: number, field: "numberOfMonths" | "price", value: number) =>
    setPrices((list) => list.map((item, i) => (i === index ? { ...item, [field]: value } : item)));

  return (
    <AdminDialog title={plan ? `Sửa gói "${plan.name}"` : "Thêm gói dịch vụ"} onClose={onClose} wide>
      <form className="wf1-form plain" onSubmit={submit}>
        <label>Tên gói (tiếng Anh)<input name="name" required maxLength={100} defaultValue={plan?.name} /></label>
        <label>Mô tả (tiếng Việt có dấu)<input name="description" maxLength={500} defaultValue={plan?.description ?? ""} /></label>
        <div className="wf1-two">
          <label>Số chi nhánh tối đa<input name="numberOfBranch" type="number" min={1} max={1000} required defaultValue={plan?.numberOfBranch ?? 1} /></label>
          <label>Thứ tự hiển thị<input name="order" type="number" min={0} max={1000} defaultValue={plan?.order ?? 0} /></label>
        </div>
        <fieldset>
          <legend>Tính năng</legend>
          <div className="wf1-checks">
            {Object.entries(rights).map(([key, label]) => (
              <label key={key} className="wf1-check"><input type="checkbox" name="rights" value={key}
                defaultChecked={plan ? plan.allowedRightKeys.includes(key) : true} /> {label}</label>
            ))}
          </div>
        </fieldset>
        <fieldset>
          <legend>Bảng giá theo thời hạn</legend>
          {prices.map((item, index) => (
            <div className="wf1-price-row" key={index}>
              <label>Thời hạn (tháng)<input type="number" min={1} max={36} required value={item.numberOfMonths}
                onChange={(e) => updatePrice(index, "numberOfMonths", Number(e.target.value))} /></label>
              <label>Giá (₫)<input type="number" min={0} step={1000} required value={item.price}
                onChange={(e) => updatePrice(index, "price", Number(e.target.value))} /></label>
              <button type="button" className="icon-button" aria-label="Xoá mức giá" disabled={prices.length === 1}
                onClick={() => setPrices((list) => list.filter((_, i) => i !== index))}><X size={16} /></button>
            </div>
          ))}
          <button type="button" className="button button-small"
            onClick={() => setPrices((list) => [...list, { numberOfMonths: Math.min(36, (list.at(-1)?.numberOfMonths ?? 0) + 1), price: 0 }])}>
            <Plus size={14} /> Thêm mức giá</button>
        </fieldset>
        <label className="wf1-check"><input type="checkbox" name="isActive" defaultChecked={plan?.isActive ?? true} /> Đang bán (bỏ chọn = ngừng bán, nhà hàng đang dùng vẫn giữ)</label>
        {error && <p className="login-error" role="alert">{error}</p>}
        <div className="wf1-actions">
          <button type="button" className="button" onClick={onClose} disabled={busy}>Huỷ</button>
          <button type="submit" className="button primary" disabled={busy}>{busy ? "Đang lưu…" : "Lưu"}</button>
        </div>
      </form>
    </AdminDialog>
  );
}
