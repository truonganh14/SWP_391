import { Landmark, Store, Clock3 } from "lucide-react";
import { useEffect, useLayoutEffect, useState } from "react";
import type { FormEvent, ReactNode } from "react";
import { days } from "../branch";
import type { Branch, BranchChanges } from "../branch";
import { listProvinceWards, listVietnamBanks, listVietnamProvinces } from "../branchCatalog";
import type { AdminWard, VietnamBank } from "../branchCatalog";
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
  const [provinces, setProvinces] = useState<{ code: number; name: string }[]>([]);
  const [wards, setWards] = useState<AdminWard[]>([]);
  const [banks, setBanks] = useState<VietnamBank[]>([]);
  const [provinceLoading, setProvinceLoading] = useState(true);
  const [wardLoading, setWardLoading] = useState(false);
  const [bankLoading, setBankLoading] = useState(false);
  const [catalogError, setCatalogError] = useState("");
  const { changes, errors, dirty } = prepareBranch(draft, saved);
  const draftId = branch?.id;
  useLayoutEffect(() => {
    onDraftChange(dirty ? { id: draftId, draft, saved } : undefined);
    return () => onDraftChange();
  }, [draft, draftId, dirty, onDraftChange, saved]);

  useEffect(() => {
    let active = true;
    setProvinceLoading(true);
    setCatalogError("");
    void listVietnamProvinces()
      .then((result) => { if (active) setProvinces(result); })
      .catch(() => { if (active) setCatalogError("Không tải được danh sách tỉnh/thành phố. Vui lòng thử tải lại biểu mẫu."); })
      .finally(() => { if (active) setProvinceLoading(false); });
    if (owner) {
      setBankLoading(true);
      void listVietnamBanks()
        .then((result) => { if (active) setBanks(result); })
        .catch(() => { if (active) setCatalogError("Không tải được danh sách ngân hàng. Vui lòng thử tải lại biểu mẫu."); })
        .finally(() => { if (active) setBankLoading(false); });
    }
    return () => { active = false; };
  }, [owner]);

  useEffect(() => {
    let active = true;
    if (!draft.provinceCode) {
      setWards([]);
      setWardLoading(false);
      return () => { active = false; };
    }
    setWardLoading(true);
    void listProvinceWards(Number(draft.provinceCode))
      .then((result) => { if (active) setWards(result); })
      .catch(() => { if (active) setCatalogError("Không tải được danh sách xã/phường. Vui lòng chọn lại tỉnh/thành phố."); })
      .finally(() => { if (active) setWardLoading(false); });
    return () => { active = false; };
  }, [draft.provinceCode]);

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
          {branch ? field("address", "Địa chỉ *") : <>
            <label className="branch-field">
              <span>Tỉnh/thành phố *</span>
              <select value={draft.provinceCode} disabled={provinceLoading || !provinces.length}
                aria-invalid={Boolean(attempted && errors.provinceCode)}
                onChange={(event) => {
                  const selected = provinces.find((province) => String(province.code) === event.target.value);
                  setDraft({ ...draft, provinceCode: selected ? String(selected.code) : "", provinceName: selected?.name ?? "", wardCode: "", wardName: "" });
                }}>
                <option value="">{provinceLoading ? "Đang tải tỉnh/thành phố..." : "Chọn tỉnh/thành phố"}</option>
                {provinces.map((province) => <option value={province.code} key={province.code}>{province.name}</option>)}
              </select>
              {attempted && errors.provinceCode && <small className="branch-issue">{errors.provinceCode}</small>}
            </label>
            <label className="branch-field">
              <span>Xã/phường *</span>
              <select value={draft.wardCode} disabled={!draft.provinceCode || wardLoading || !wards.length}
                aria-invalid={Boolean(attempted && errors.wardCode)}
                onChange={(event) => {
                  const selected = wards.find((ward) => String(ward.code) === event.target.value);
                  setDraft({ ...draft, wardCode: selected ? String(selected.code) : "", wardName: selected?.name ?? "" });
                }}>
                <option value="">{wardLoading ? "Đang tải xã/phường..." : "Chọn xã/phường"}</option>
                {wards.map((ward) => <option value={ward.code} key={ward.code}>{ward.name}</option>)}
              </select>
              {attempted && errors.wardCode && <small className="branch-issue">{errors.wardCode}</small>}
            </label>
            <label className="branch-field branch-address-detail">
              <span>Địa chỉ chi tiết *</span>
              <input type="text" value={draft.addressDetail} placeholder="Số nhà, tên đường, tòa nhà..."
                aria-invalid={Boolean(attempted && errors.addressDetail)}
                onChange={(event) => setDraft({ ...draft, addressDetail: event.target.value })} />
              {attempted && errors.addressDetail && <small className="branch-issue">{errors.addressDetail}</small>}
            </label>
          </>}
        </div>)}
        {owner && section("Tài khoản ngân hàng", <Landmark size={17} />, <>
          <label className="branch-check"><input type="checkbox" checked={draft.useBank}
            onChange={(event) => setDraft({ ...draft, useBank: event.target.checked })} />
            {branch ? "Cập nhật tài khoản ngân hàng" : "Thêm tài khoản ngân hàng riêng"}
          </label>
          {draft.useBank && <div className="branch-fields">
            <label className="branch-field">
              <span>{branch ? "Tên ngân hàng" : "Tên ngân hàng *"}</span>
              <select value={draft.bankName} disabled={bankLoading || !banks.length}
                aria-invalid={Boolean(attempted && errors.bankName)}
                onChange={(event) => setDraft({ ...draft, bankName: event.target.value })}>
                <option value="">{bankLoading ? "Đang tải ngân hàng..." : "Chọn ngân hàng"}</option>
                {draft.bankName && !banks.some((bank) => bank.name === draft.bankName) && <option value={draft.bankName}>{draft.bankName}</option>}
                {banks.map((bank) => <option value={bank.name} key={`${bank.name}-${bank.shortName ?? ""}`}>{bank.shortName || bank.name}</option>)}
              </select>
              {attempted && errors.bankName && <small className="branch-issue">{errors.bankName}</small>}
            </label>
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
      {catalogError && <p className="branch-issue" role="alert">{catalogError}</p>}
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
