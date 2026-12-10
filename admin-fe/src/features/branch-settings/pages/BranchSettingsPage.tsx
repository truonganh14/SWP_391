import {
  Clock3, Info, Landmark, Lock, LockOpen, RotateCcw, Save, ShieldAlert, Store, Trash2,
} from "lucide-react";
import { useEffect, useEffectEvent, useLayoutEffect, useRef, useState } from "react";
import type { FormEvent } from "react";
import { useNavigate } from "react-router-dom";
import { BranchApiError, branchErrorMessage, branchService, days } from "../../branches/api/branch";
import {
  branchBankAccountDraft, branchBankAccountService, prepareBranchBankAccount,
} from "../../../app/routes/branchDetail";
import type {
  BranchBankAccountConfig, BranchBankAccountDraft, MaskedBankAccountSummary,
} from "../../../app/routes/branchDetail";
import { branchDraft, prepareBranch } from "../../branches/branchForm";
import type { BranchDraft } from "../../branches/branchForm";
import BranchDialog, { BusyLabel } from "../../branches/components/BranchDialog";
import { useBranchDetail } from "../../../app/layouts/BranchDetailLayout";

type ConfirmModal = "status" | "delete" | "clearBank";

function BankSummaryDetails({ account, emptyText }: { account: MaskedBankAccountSummary | null; emptyText: string }) {
  if (!account) return <p className="restaurant-muted">{emptyText}</p>;
  return (
    <dl className="bd-bank-dl">
      <div><dt>Ngân hàng</dt><dd>{account.bankName || "—"}</dd></div>
      <div><dt>Chủ tài khoản</dt><dd>{account.accountName || "—"}</dd></div>
      <div><dt>Số tài khoản</dt><dd>{account.maskedAccountNumber || "—"}</dd></div>
      <div><dt>Mã BIN VietQR</dt><dd>{account.bankPin || "Chưa cấu hình"}</dd></div>
      <div><dt>Token Casso</dt><dd>{account.cassoConfigured ? "Đã cấu hình (được mã hóa)" : "Chưa cấu hình"}</dd></div>
    </dl>
  );
}

export default function BranchSettingsPage() {
  const {
    branch, token, isOwner, branchesPath, settingsDraft, setSettingsDraft,
    refreshBranch, updateBranchState, onExpired, onNotice,
  } = useBranchDetail();
  const navigate = useNavigate();

  // Section 1: Operational info & opening hours (ID 6 PUT /api/branches/{id})
  const [saved, setSaved] = useState<BranchDraft>(() =>
    settingsDraft?.id === branch.id && settingsDraft.saved ? settingsDraft.saved : branchDraft(branch));
  const [draft, setDraft] = useState<BranchDraft>(() =>
    settingsDraft?.id === branch.id ? settingsDraft.draft : branchDraft(branch));
  const [attempted, setAttempted] = useState(false);
  const [savingInfo, setSavingInfo] = useState(false);
  const [infoError, setInfoError] = useState("");
  const infoRequest = useRef<AbortController>(null);

  // Sync saved snapshot when branch refreshes from server (only if not dirty)
  const savedBranchKey = `${branch.id}:${branch.updatedAt ?? ""}:${branch.name}:${branch.address ?? ""}:${branch.phone ?? ""}`;
  const lastBranchKey = useRef(savedBranchKey);
  const { changes, errors, dirty } = prepareBranch({ ...draft, useBank: false }, { ...saved, useBank: false });

  useEffect(() => {
    if (lastBranchKey.current === savedBranchKey) return;
    lastBranchKey.current = savedBranchKey;
    if (!dirty) {
      const next = branchDraft(branch);
      setSaved(next);
      setDraft(next);
    }
  }, [savedBranchKey, branch, dirty]);

  useLayoutEffect(() => {
    setSettingsDraft(dirty ? { id: branch.id, draft, saved } : undefined);
  }, [branch.id, draft, saved, dirty, setSettingsDraft]);

  useEffect(() => () => infoRequest.current?.abort(), []);

  // Section 2: Branch custom bank account (ID 14 GET / PUT / DELETE /api/branches/{branchId}/bank-account)
  const [bankConfig, setBankConfig] = useState<BranchBankAccountConfig>();
  const [bankLoadError, setBankLoadError] = useState("");
  const [bankAttempt, setBankAttempt] = useState(0);
  const [editingBank, setEditingBank] = useState(false);
  const [bankDraft, setBankDraft] = useState<BranchBankAccountDraft>(() => branchBankAccountDraft());
  const [bankAttempted, setBankAttempted] = useState(false);
  const [savingBank, setSavingBank] = useState(false);
  const [bankActionError, setBankActionError] = useState("");
  const bankRequest = useRef<AbortController>(null);

  // Section 3: Status & delete dialogs (ID 6)
  const [confirmModal, setConfirmModal] = useState<ConfirmModal>();
  const [modalBusy, setModalBusy] = useState(false);
  const [modalError, setModalError] = useState("");
  const modalRequest = useRef<AbortController>(null);

  const expire = useEffectEvent(() => onExpired(dirty ? { id: branch.id, draft, saved } : undefined));

  useEffect(() => {
    const controller = new AbortController();
    const { signal } = controller;
    setBankConfig(undefined);
    setBankLoadError("");
    void branchBankAccountService.get(token, signal, branch.id).then((result) => {
      if (signal.aborted) return;
      setBankConfig(result);
    }).catch((failure: unknown) => {
      if (signal.aborted) return;
      if (failure instanceof BranchApiError && failure.status === 401) {
        expire();
        return;
      }
      setBankLoadError(branchErrorMessage(failure));
    });
    return () => controller.abort();
  }, [token, branch.id, bankAttempt]);

  useEffect(() => () => {
    bankRequest.current?.abort();
    modalRequest.current?.abort();
  }, []);

  async function saveInfo(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setAttempted(true);
    if (savingInfo || !dirty || Object.keys(errors).length || infoRequest.current) return;
    const controller = new AbortController();
    infoRequest.current = controller;
    setSavingInfo(true);
    setInfoError("");
    try {
      const updated = await branchService.update(token, controller.signal, branch.id, changes);
      if (controller.signal.aborted) return;
      const next = branchDraft(updated);
      setSaved(next);
      setDraft(next);
      setAttempted(false);
      setSettingsDraft(undefined);
      updateBranchState(updated);
      onNotice("Đã lưu thông tin chi nhánh.");
    } catch (failure) {
      if (controller.signal.aborted) return;
      if (failure instanceof BranchApiError && failure.status === 401) {
        onExpired({ id: branch.id, draft, saved });
      } else {
        setInfoError(branchErrorMessage(failure));
      }
    } finally {
      infoRequest.current = null;
      if (!controller.signal.aborted) setSavingInfo(false);
    }
  }

  function resetInfo() {
    setDraft(saved);
    setAttempted(false);
    setInfoError("");
    setSettingsDraft(undefined);
  }

  function openBankEditor() {
    setBankDraft(branchBankAccountDraft(bankConfig?.customAccount));
    setBankAttempted(false);
    setBankActionError("");
    setEditingBank(true);
  }

  const bankPrepared = prepareBranchBankAccount(bankDraft);

  async function saveBankAccount(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setBankAttempted(true);
    if (!isOwner || savingBank || !bankPrepared.valid || bankRequest.current) return;
    const controller = new AbortController();
    bankRequest.current = controller;
    setSavingBank(true);
    setBankActionError("");
    try {
      const updated = await branchBankAccountService.update(token, controller.signal, branch.id, bankPrepared.payload);
      if (controller.signal.aborted) return;
      setBankConfig(updated);
      setEditingBank(false);
      setBankDraft(branchBankAccountDraft(updated.customAccount));
      setBankAttempted(false);
      onNotice("Đã lưu tài khoản ngân hàng riêng của chi nhánh.");
    } catch (failure) {
      if (controller.signal.aborted) return;
      if (failure instanceof BranchApiError && failure.status === 401) {
        expire();
      } else {
        setBankActionError(branchErrorMessage(failure));
      }
    } finally {
      bankRequest.current = null;
      if (!controller.signal.aborted) setSavingBank(false);
    }
  }

  async function runConfirmModal() {
    if (!confirmModal || modalBusy || modalRequest.current) return;
    const controller = new AbortController();
    modalRequest.current = controller;
    setModalBusy(true);
    setModalError("");
    try {
      if (confirmModal === "status") {
        const nextActive = branch.isActive !== true;
        await branchService.status(token, controller.signal, branch.id, nextActive);
        if (controller.signal.aborted) return;
        setConfirmModal(undefined);
        refreshBranch();
        onNotice(nextActive ? "Đã mở khóa chi nhánh." : "Đã khóa chi nhánh.");
      } else if (confirmModal === "delete") {
        await branchService.remove(token, controller.signal, branch.id);
        if (controller.signal.aborted) return;
        setConfirmModal(undefined);
        setSettingsDraft(undefined);
        onNotice("Đã xóa chi nhánh.");
        navigate(branchesPath, { replace: true });
      } else if (confirmModal === "clearBank") {
        const updated = await branchBankAccountService.clear(token, controller.signal, branch.id);
        if (controller.signal.aborted) return;
        setBankConfig(updated);
        setEditingBank(false);
        setConfirmModal(undefined);
        onNotice("Đã gỡ tài khoản ngân hàng riêng của chi nhánh.");
      }
    } catch (failure) {
      if (controller.signal.aborted) return;
      if (failure instanceof BranchApiError && failure.status === 401) {
        expire();
      } else {
        setModalError(branchErrorMessage(failure));
      }
    } finally {
      modalRequest.current = null;
      if (!controller.signal.aborted) setModalBusy(false);
    }
  }

  function closeModal() {
    if (modalRequest.current) return;
    setConfirmModal(undefined);
    setModalError("");
  }

  function textField(key: "name" | "phone" | "address", label: string, type = "text") {
    const issue = attempted && errors[key];
    return (
      <label className="branch-field" key={key}>
        <span>{label}</span>
        <input
          type={type}
          value={draft[key]}
          autoComplete="off"
          aria-invalid={Boolean(issue)}
          aria-describedby={issue ? `bd-settings-err-${key}` : undefined}
          onChange={(event) => setDraft({ ...draft, [key]: event.target.value })}
        />
        {issue && <small id={`bd-settings-err-${key}`} className="branch-issue">{issue}</small>}
      </label>
    );
  }

  function bankField(
    key: keyof BranchBankAccountDraft, label: string, type = "text", placeholder?: string,
  ) {
    const issue = bankAttempted && bankPrepared.errors[key];
    return (
      <label className="branch-field" key={key}>
        <span>{label}</span>
        <input
          type={type}
          value={bankDraft[key]}
          placeholder={placeholder}
          autoComplete="off"
          aria-invalid={Boolean(issue)}
          aria-describedby={issue ? `bd-bank-err-${key}` : undefined}
          onChange={(event) => setBankDraft({ ...bankDraft, [key]: event.target.value })}
        />
        {issue && <small id={`bd-bank-err-${key}`} className="branch-issue">{issue}</small>}
      </label>
    );
  }

  const bankSourceLabel = bankConfig?.source === "CUSTOM"
    ? "Đang dùng tài khoản riêng"
    : bankConfig?.source === "INHERITED"
      ? "Đang kế thừa tài khoản nhà hàng"
      : "Chưa cấu hình";
  const bankSourceTone = bankConfig?.source === "CUSTOM"
    ? "bd-tag-success"
    : bankConfig?.source === "INHERITED"
      ? ""
      : "bd-tag-muted";

  const statusActionLabel = branch.isActive === true ? "Khóa chi nhánh" : "Mở khóa chi nhánh";

  return (
    <div className="bd-settings-grid">
      {/* Section 1: Branch Basic Info & Opening Hours (ID 6) */}
      <form className="surface bd-module-card" onSubmit={saveInfo} noValidate aria-busy={savingInfo}>
        <div className="bd-module-head">
          <div className="bd-module-title">
            <span className="branch-symbol"><Store size={20} aria-hidden="true" /></span>
            <div>
              <h2>Thông tin chi nhánh &amp; giờ mở cửa</h2>
              <p>Cập nhật tên, địa chỉ, số điện thoại và khung giờ phục vụ riêng của chi nhánh này.</p>
            </div>
          </div>
          <span className={`branch-badge ${branch.isActive === true ? "branch-active" : ""}`}>
            {branch.isActive === true ? "Hoạt động" : "Vô hiệu hóa"}
          </span>
        </div>

        <fieldset disabled={savingInfo} style={{ border: 0, margin: 0, padding: 0, minWidth: 0 }}>
          <div className="branch-fields">
            {textField("name", "Tên chi nhánh *")}
            {textField("phone", "Số điện thoại *", "tel")}
            {textField("address", "Địa chỉ *")}
          </div>

          <section className="branch-form-section">
            <h3><Clock3 size={17} aria-hidden="true" /> Giờ mở cửa</h3>
            <p>Chọn ngày hoạt động và khung giờ mở/đóng cửa cho từng ngày trong tuần.</p>
            <div className="branch-hours">
              {draft.hours.map((hour, index) => {
                const label = days[index][1];
                function update(change: Partial<typeof hour>) {
                  setDraft({
                    ...draft,
                    hours: draft.hours.map((row, i) => (i === index ? { ...row, ...change } : row)),
                  });
                }
                return (
                  <div className="branch-hour" key={hour.dayOfWeek}>
                    <label className="branch-check">
                      <input
                        type="checkbox"
                        checked={hour.enabled}
                        onChange={(event) => update({ enabled: event.target.checked })}
                      />
                      {label}
                    </label>
                    <input
                      aria-label={`Giờ mở cửa ${label}`}
                      type="time"
                      value={hour.openTime}
                      disabled={!hour.enabled}
                      onChange={(event) => update({ openTime: event.target.value })}
                    />
                    <input
                      aria-label={`Giờ đóng cửa ${label}`}
                      type="time"
                      value={hour.closeTime}
                      disabled={!hour.enabled}
                      onChange={(event) => update({ closeTime: event.target.value })}
                    />
                  </div>
                );
              })}
            </div>
            {attempted && errors.hours && <p className="branch-issue" role="alert">{errors.hours}</p>}
          </section>
        </fieldset>

        {infoError && <p className="branch-issue" role="alert">{infoError}</p>}

        <div className="bd-settings-actions">
          <span className={`bd-save-state${dirty ? " bd-unsaved" : ""}`} aria-live="polite">
            {dirty ? "Có thay đổi chưa lưu" : "Đã lưu"}
          </span>
          <button type="button" className="button" disabled={!dirty || savingInfo} onClick={resetInfo}>
            <RotateCcw size={16} aria-hidden="true" /> Hoàn tác
          </button>
          <button type="submit" className="button primary" disabled={!dirty || savingInfo}>
            <BusyLabel busy={savingInfo}><Save size={16} aria-hidden="true" /> Lưu thay đổi</BusyLabel>
          </button>
        </div>
      </form>

      {/* Section 2: Branch Custom Bank Account (ID 14) */}
      <section className="surface bd-module-card" aria-labelledby="bd-bank-title">
        <div className="bd-module-head">
          <div className="bd-module-title">
            <span className="branch-symbol"><Landmark size={20} aria-hidden="true" /></span>
            <div>
              <h2 id="bd-bank-title">Tài khoản ngân hàng chi nhánh</h2>
              <p>
                Quản lý tài khoản nhận tiền riêng cho chi nhánh. Nếu không cấu hình riêng, chi nhánh tự động
                kế thừa tài khoản mặc định của nhà hàng.
              </p>
            </div>
          </div>
          {bankConfig && <span className={`bd-tag ${bankSourceTone}`}>{bankSourceLabel}</span>}
        </div>

        {bankLoadError ? (
          <div className="branch-empty">
            <p role="alert">{bankLoadError}</p>
            <button type="button" className="button" onClick={() => setBankAttempt((value) => value + 1)}>
              Thử lại
            </button>
          </div>
        ) : !bankConfig ? (
          <div className="branch-skeleton bd-skeleton-header" role="status" aria-label="Đang tải cấu hình ngân hàng chi nhánh" />
        ) : (
          <>
            <div className="bd-bank-cards">
              <div className="bd-bank-box">
                <h3>Tài khoản hiệu lực của chi nhánh</h3>
                <BankSummaryDetails
                  account={bankConfig.effectiveAccount}
                  emptyText="Chi nhánh và nhà hàng đều chưa cấu hình tài khoản ngân hàng."
                />
              </div>
              <div className="bd-bank-box">
                <h3>Tài khoản mặc định cấp nhà hàng (chỉ đọc)</h3>
                <BankSummaryDetails
                  account={bankConfig.defaultAccount}
                  emptyText="Nhà hàng chưa cấu hình tài khoản ngân hàng mặc định."
                />
              </div>
            </div>

            {isOwner ? (
              editingBank ? (
                <form className="bd-bank-form" onSubmit={saveBankAccount} noValidate aria-busy={savingBank}>
                  <h3>{bankConfig.hasCustomBankAccount ? "Cập nhật tài khoản riêng" : "Thiết lập tài khoản riêng"}</h3>
                  <fieldset disabled={savingBank} style={{ border: 0, margin: 0, padding: 0, minWidth: 0 }}>
                    <div className="branch-fields">
                      {bankField("bankName", "Tên ngân hàng *")}
                      {bankField("accountName", "Tên chủ tài khoản *")}
                      {bankField("accountNumber", "Số tài khoản (6–20 chữ số) *", "text", "Nhập lại đầy đủ số tài khoản")}
                      {bankField("bankPin", "Mã BIN VietQR (6 chữ số, tùy chọn)", "text", "Để trống để giữ nguyên")}
                      {bankField("cassoSecretToken", "Token Casso chi nhánh (tùy chọn)", "password", "Để trống để giữ nguyên")}
                    </div>
                  </fieldset>
                  {bankActionError && <p className="branch-issue" role="alert">{bankActionError}</p>}
                  <div className="bd-settings-actions">
                    <span className="bd-save-state">
                      Số tài khoản và Token Casso chỉ ghi; không hiển thị dạng rõ sau khi lưu.
                    </span>
                    <button
                      type="button"
                      className="button"
                      disabled={savingBank}
                      onClick={() => { setEditingBank(false); setBankActionError(""); }}
                    >
                      Hủy
                    </button>
                    <button type="submit" className="button primary" disabled={savingBank}>
                      <BusyLabel busy={savingBank}>Lưu tài khoản ngân hàng</BusyLabel>
                    </button>
                  </div>
                </form>
              ) : (
                <div className="bd-settings-actions">
                  <span className="bd-save-state">
                    Thay đổi ở đây không ảnh hưởng tài khoản mặc định của nhà hàng.
                  </span>
                  {bankConfig.hasCustomBankAccount && (
                    <button
                      type="button"
                      className="button bd-danger-button"
                      onClick={() => { setModalError(""); setConfirmModal("clearBank"); }}
                    >
                      Gỡ tài khoản riêng
                    </button>
                  )}
                  <button type="button" className="button primary" onClick={openBankEditor}>
                    {bankConfig.hasCustomBankAccount ? "Cập nhật tài khoản riêng" : "Thiết lập tài khoản riêng"}
                  </button>
                </div>
              )
            ) : (
              <div className="bd-note">
                <Info size={17} aria-hidden="true" />
                <span>
                  Chỉ chủ nhà hàng (Owner) mới có quyền cấu hình hoặc gỡ tài khoản ngân hàng riêng của chi nhánh.
                </span>
              </div>
            )}
          </>
        )}

        <div className="bd-note">
          <Info size={17} aria-hidden="true" />
          <span>
            Cấu hình cấp nhà hàng (tài khoản ngân hàng mặc định, gói dịch vụ, thuế VAT, múi giờ và quyền sở hữu)
            không chỉnh sửa tại đây. Các tùy chọn BM08 mở rộng (nếu bổ sung sau) sẽ được kết nối khi Backend hỗ trợ.
          </span>
        </div>
      </section>

      {/* Section 3: Branch Activity Status & Lifecycle (ID 6, Owner only) */}
      <section className="surface bd-module-card" aria-labelledby="bd-lifecycle-title">
        <div className="bd-module-head">
          <div className="bd-module-title">
            <span className="branch-symbol"><ShieldAlert size={20} aria-hidden="true" /></span>
            <div>
              <h2 id="bd-lifecycle-title">Trạng thái hoạt động chi nhánh</h2>
              <p>Quản lý trạng thái vận hành và vòng đời riêng của chi nhánh {branch.name}.</p>
            </div>
          </div>
          <span className={`branch-badge ${branch.isActive === true ? "branch-active" : ""}`}>
            {branch.isActive === true ? "Hoạt động" : "Vô hiệu hóa"}
          </span>
        </div>

        {isOwner ? (
          <>
            <div className="bd-danger-row">
              <div>
                <h3>{statusActionLabel}</h3>
                <p>
                  {branch.isActive === true
                    ? "Tạm ngừng vận hành chi nhánh. Chi nhánh bị khóa vẫn hiển thị trong danh sách và giữ nguyên dữ liệu khu vực/bàn."
                    : "Kích hoạt lại chi nhánh để tiếp tục vận hành nếu hạn mức gói dịch vụ cho phép."}
                </p>
              </div>
              <button
                type="button"
                className="button"
                onClick={() => { setModalError(""); setConfirmModal("status"); }}
              >
                {branch.isActive === true ? <Lock size={16} aria-hidden="true" /> : <LockOpen size={16} aria-hidden="true" />}
                {statusActionLabel}
              </button>
            </div>

            <div className="bd-danger-row">
              <div>
                <h3>Xóa chi nhánh</h3>
                <p>
                  Xóa mềm chi nhánh khỏi danh sách quản lý. Backend sẽ từ chối nếu chi nhánh vẫn còn phòng,
                  bàn, nhân sự hoặc dữ liệu vận hành liên quan.
                </p>
              </div>
              <button
                type="button"
                className="button bd-danger-button"
                onClick={() => { setModalError(""); setConfirmModal("delete"); }}
              >
                <Trash2 size={16} aria-hidden="true" /> Xóa chi nhánh
              </button>
            </div>
          </>
        ) : (
          <div className="bd-note">
            <Info size={17} aria-hidden="true" />
            <span>
              Chỉ chủ nhà hàng (Owner) mới có quyền khóa, mở khóa hoặc xóa chi nhánh.
            </span>
          </div>
        )}
      </section>

      {confirmModal && (
        <BranchDialog
          title={
            confirmModal === "delete"
              ? "Xóa chi nhánh"
              : confirmModal === "clearBank"
                ? "Gỡ tài khoản ngân hàng riêng"
                : statusActionLabel
          }
          busy={modalBusy}
          onClose={closeModal}
        >
          <div className="branch-dialog-body">
            <p><strong>{branch.name}</strong></p>
            <p>
              {confirmModal === "delete"
                ? "Chi nhánh sẽ được xóa mềm và biến mất khỏi danh sách. Backend sẽ kiểm tra dữ liệu liên quan trước khi xóa."
                : confirmModal === "clearBank"
                  ? "Tài khoản ngân hàng riêng của chi nhánh sẽ bị gỡ. Chi nhánh sẽ quay về kế thừa tài khoản mặc định của nhà hàng (nếu có) mà không làm thay đổi tài khoản mặc định."
                  : branch.isActive === true
                    ? "Chi nhánh sẽ chuyển sang trạng thái vô hiệu hóa."
                    : "Chi nhánh sẽ trở lại trạng thái hoạt động nếu gói dịch vụ cho phép."}
            </p>
            {modalError && <p className="branch-issue" role="alert">{modalError}</p>}
          </div>
          <footer className="branch-dialog-footer">
            <button type="button" className="button" disabled={modalBusy} onClick={closeModal}>
              Hủy
            </button>
            <button type="button" className="button primary" disabled={modalBusy} onClick={() => void runConfirmModal()}>
              <BusyLabel busy={modalBusy}>
                {confirmModal === "delete"
                  ? "Xác nhận xóa"
                  : confirmModal === "clearBank"
                    ? "Xác nhận gỡ"
                    : statusActionLabel}
              </BusyLabel>
            </button>
          </footer>
        </BranchDialog>
      )}
    </div>
  );
}
