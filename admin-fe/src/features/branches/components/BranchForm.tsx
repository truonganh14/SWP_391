import { Landmark, Store, Clock3 } from "lucide-react";
import { useLayoutEffect, useState } from "react";
import type { FormEvent, ReactNode } from "react";
import { days } from "../api/branch";
import type { Branch, BranchChanges } from "../api/branch";
import { branchDraft, prepareBranch } from "../branchForm";
import type { BranchDraft } from "../branchForm";
import { BusyLabel } from "@/shared/BranchDialog";

export interface BranchRecovery {
  id?: string;
  draft: BranchDraft;
  saved?: BranchDraft;
}

export default function BranchForm({ branch, owner, recovery, busy, error, onCancel, onSubmit, onDraftChange }: {
  branch?: Branch;
  owner: boolean;
  recovery?: BranchRecovery;
  busy: boolean;
  error: string;
  onCancel: () => void;
  onSubmit: (changes: BranchChanges, recovery: BranchRecovery) => void;
  onDraftChange: (draft?: BranchRecovery) => void;
}) {
  const [saved] = useState(() => recovery?.saved ?? (branch && branchDraft(branch)));
  const [draft, setDraft] = useState(() => recovery?.draft ?? saved ?? branchDraft());
  const [attempted, setAttempted] = useState(false);
  const { changes, errors, dirty } = prepareBranch(draft, saved);
  const draftId = branch?.id;
  useLayoutEffect(() => {
    onDraftChange(dirty ? { id: draftId, draft, saved } : undefined);
    return () => onDraftChange();
  }, [draft, draftId, dirty, onDraftChange, saved]);

  function field(key: "name" | "address" | "phone" | "bankName" | "accountName" | "accountNumber",
    label: string, type = "text", placeholder?: string) {
    const issue = attempted && errors[key];
    return <label className="branch-field" key={key}>
      <span>{label}</span>
      <input type={type} value={draft[key]} placeholder={placeholder} autoComplete="off"
        aria-invalid={Boolean(issue)} aria-describedby={issue ? `branch-error-${key}` : undefined}
        onChange={(event) => setDraft({ ...draft, [key]: event.target.value })} />
      {issue && <small id={`branch-error-${key}`} className="branch-issue">{issue}</small>}
    </label>;
  }

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setAttempted(true);
    if (busy || !dirty || Object.keys(errors).length) return;
    onSubmit(changes, { id: branch?.id, draft, saved });
  }

  function section(title: string, icon: ReactNode, children: ReactNode) {
    return <section className="branch-form-section"><h3>{icon}{title}</h3>{children}</section>;
  }

  return <form onSubmit={submit} noValidate>
    <div className="branch-dialog-body">
      {!branch && <p>Nhập thông tin chi nhánh. Các trường có dấu * là bắt buộc.</p>}
      <fieldset disabled={busy}>
        {section("Thông tin cơ bản", <Store size={17} />, <div className="branch-fields">
          {field("name", "Tên chi nhánh *")}
          {field("phone", "Số điện thoại *", "tel")}
          {field("address", "Địa chỉ *")}
        </div>)}
        {owner && section("Tài khoản ngân hàng", <Landmark size={17} />, <>
          <label className="branch-check"><input type="checkbox" checked={draft.useBank}
            onChange={(event) => setDraft({ ...draft, useBank: event.target.checked })} />
            {branch ? "Cập nhật tài khoản ngân hàng" : "Thêm tài khoản ngân hàng riêng"}
          </label>
          {draft.useBank && <div className="branch-fields">
            {field("bankName", branch ? "Tên ngân hàng" : "Tên ngân hàng *")}
            {field("accountName", branch ? "Tên chủ tài khoản" : "Tên chủ tài khoản *")}
            {field("accountNumber", branch ? "Số tài khoản" : "Số tài khoản *", "text", branch ? "Để trống để giữ nguyên" : undefined)}
          </div>}
        </>)}
        {section("Giờ mở cửa", <Clock3 size={17} />, <>
          <p>Chọn ngày hoạt động và thiết lập khung giờ cho từng ngày.</p>
          <div className="branch-hours">
            {draft.hours.map((hour, index) => {
              const label = days[index][1];
              function update(change: Partial<typeof hour>) {
                setDraft({ ...draft, hours: draft.hours.map((row, i) => i === index ? { ...row, ...change } : row) });
              }
              return <div className="branch-hour" key={hour.dayOfWeek}>
                <label className="branch-check"><input type="checkbox" checked={hour.enabled}
                  onChange={(event) => update({ enabled: event.target.checked })} />{label}</label>
                <input aria-label={`Giờ mở cửa ${label}`} type="time" value={hour.openTime}
                  disabled={!hour.enabled} onChange={(event) => update({ openTime: event.target.value })} />
                <input aria-label={`Giờ đóng cửa ${label}`} type="time" value={hour.closeTime}
                  disabled={!hour.enabled} onChange={(event) => update({ closeTime: event.target.value })} />
              </div>;
            })}
          </div>
          {attempted && errors.hours && <p className="branch-issue" role="alert">{errors.hours}</p>}
        </>)}
      </fieldset>
      {error && <p className="branch-issue" role="alert">{error}</p>}
    </div>
    <footer className="branch-dialog-footer">
      {branch && dirty && <small className="branch-dirty">Có thay đổi chưa lưu</small>}
      <button className="button" type="button" disabled={busy} onClick={onCancel}>Hủy</button>
      <button className="button primary" type="submit" disabled={busy || (Boolean(branch) && !dirty)}>
        <BusyLabel busy={busy}>{branch ? "Lưu" : "Tạo chi nhánh"}</BusyLabel>
      </button>
    </footer>
  </form>;
}
