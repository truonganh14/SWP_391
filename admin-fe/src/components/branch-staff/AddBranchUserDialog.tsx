import { Eye, EyeOff, Info } from "lucide-react";
import { useState } from "react";
import type { FormEvent } from "react";
import {
  BranchStaffApiError,
  branchStaffErrorMessage,
  prepareCreateStaff,
  roleLabel,
} from "../../services/branchStaffService";
import type { CreateBranchStaffPayload, CreateStaffDraft, OperationalRole } from "../../types/branchStaff";
import BranchDialog, { BusyLabel } from "../BranchDialog";

interface Props {
  role: OperationalRole;
  branchName: string;
  busy: boolean;
  error: unknown;
  onClose: () => void;
  onSubmit: (payload: CreateBranchStaffPayload) => Promise<void>;
}

const initialDraft: CreateStaffDraft = {
  fullName: "",
  email: "",
  password: "",
  phone: "",
};

function dialogTitle(role: OperationalRole) {
  if (role === "MANAGER") return "Tạo tài khoản quản lý chi nhánh";
  if (role === "KDS") return "Thêm màn hình KDS";
  return "Thêm tài khoản nhân viên POS";
}

export default function AddBranchUserDialog({
  role,
  branchName,
  busy,
  error,
  onClose,
  onSubmit,
}: Props) {
  const [draft, setDraft] = useState<CreateStaffDraft>(initialDraft);
  const [showPassword, setShowPassword] = useState(false);
  const [fieldErrors, setFieldErrors] = useState<Partial<Record<keyof CreateStaffDraft, string>>>({});

  const apiCode = error instanceof BranchStaffApiError ? error.code : undefined;
  const emailServerError = apiCode === "DUPLICATE_EMAIL" ? branchStaffErrorMessage(error) : undefined;
  const passwordServerError =
    apiCode === "PASSWORD_REQUIRED" || apiCode === "INVALID_PASSWORD"
      ? branchStaffErrorMessage(error)
      : undefined;
  const bannerError = error && !emailServerError && !passwordServerError ? branchStaffErrorMessage(error) : "";

  function updateField<K extends keyof CreateStaffDraft>(key: K, value: CreateStaffDraft[K]) {
    setDraft((prev) => ({ ...prev, [key]: value }));
    if (fieldErrors[key]) {
      setFieldErrors((prev) => ({ ...prev, [key]: undefined }));
    }
  }

  function handleSubmit(event: FormEvent) {
    event.preventDefault();
    if (busy) return;
    const prepared = prepareCreateStaff(draft, role);
    if (!prepared.valid) {
      setFieldErrors(prepared.errors);
      return;
    }
    setFieldErrors({});
    void onSubmit(prepared.payload);
  }

  const effectiveEmailError = fieldErrors.email || emailServerError;
  const effectivePasswordError = fieldErrors.password || passwordServerError;

  return (
    <BranchDialog
      title={dialogTitle(role)}
      busy={busy}
      onClose={onClose}
      className="bs-dialog-mobile"
    >
      <form onSubmit={handleSubmit} noValidate>
        <div className="branch-dialog-body bs-form-grid">
          <div className="bd-note">
            <Info size={16} aria-hidden="true" />
            <span>
              {role === "KDS" ? (
                <>
                  Tạo tài khoản KDS để màn hình bếp nhận order theo thời gian thực tại chi nhánh{" "}
                  <strong>{branchName}</strong>.
                </>
              ) : (
                <>
                  Tài khoản mới sẽ được tạo với vai trò <strong>{roleLabel(role)}</strong> và phân công trực tiếp vào chi nhánh{" "}
                  <strong>{branchName}</strong>.
                </>
              )}
            </span>
          </div>

          {bannerError && (
            <div className="bs-error-box" role="alert">
              <span>{bannerError}</span>
            </div>
          )}

          <div className="bs-field">
            <label htmlFor="bs-create-name">
              {role === "KDS" ? "Tên màn hình *" : "Họ tên *"}
            </label>
            <input
              id="bs-create-name"
              type="text"
              maxLength={100}
              required
              autoFocus
              placeholder={role === "KDS" ? "Màn hình Bếp Chính" : "VD: Nguyễn Văn A"}
              value={draft.fullName}
              disabled={busy}
              aria-invalid={Boolean(fieldErrors.fullName)}
              aria-describedby={fieldErrors.fullName ? "bs-create-name-error" : undefined}
              onChange={(event) => updateField("fullName", event.target.value)}
            />
            {fieldErrors.fullName && (
              <span id="bs-create-name-error" className="bs-field-error" role="alert">
                {fieldErrors.fullName}
              </span>
            )}
          </div>

          <div className="bs-field">
            <label htmlFor="bs-create-email">Email đăng nhập *</label>
            <input
              id="bs-create-email"
              type="email"
              maxLength={150}
              required
              autoComplete="off"
              placeholder={role === "KDS" ? "kds@restaurant.vn" : "VD: staff@dineaura.vn"}
              value={draft.email}
              disabled={busy}
              aria-invalid={Boolean(effectiveEmailError)}
              aria-describedby={effectiveEmailError ? "bs-create-email-error" : undefined}
              onChange={(event) => updateField("email", event.target.value)}
            />
            {effectiveEmailError && (
              <span id="bs-create-email-error" className="bs-field-error" role="alert">
                {effectiveEmailError}
              </span>
            )}
          </div>

          <div className="bs-field">
            <label htmlFor="bs-create-password">Mật khẩu khởi tạo *</label>
            <div className="bs-password-wrap">
              <input
                id="bs-create-password"
                type={showPassword ? "text" : "password"}
                maxLength={72}
                required
                autoComplete="new-password"
                placeholder="Tối thiểu 6 ký tự"
                value={draft.password}
                disabled={busy}
                aria-invalid={Boolean(effectivePasswordError)}
                aria-describedby={
                  effectivePasswordError ? "bs-create-password-hint bs-create-password-error" : "bs-create-password-hint"
                }
                onChange={(event) => updateField("password", event.target.value)}
              />
              <button
                type="button"
                className="bs-password-toggle"
                aria-label={showPassword ? "Ẩn mật khẩu" : "Hiện mật khẩu"}
                disabled={busy}
                onClick={() => setShowPassword((prev) => !prev)}
              >
                {showPassword ? <EyeOff size={16} aria-hidden="true" /> : <Eye size={16} aria-hidden="true" />}
              </button>
            </div>
            <span id="bs-create-password-hint" className="bs-field-hint">
              Mật khẩu từ 6 đến 72 ký tự (tối đa 72 byte UTF-8). Tài khoản được gắn cờ đăng nhập lần đầu (<code>isFirstLogin</code>); mật khẩu không bao giờ được lưu cục bộ hay hiển thị lại sau khi tạo.
            </span>
            {effectivePasswordError && (
              <span id="bs-create-password-error" className="bs-field-error" role="alert">
                {effectivePasswordError}
              </span>
            )}
          </div>

          <div className="bs-field">
            <label htmlFor="bs-create-phone">Điện thoại (tùy chọn)</label>
            <input
              id="bs-create-phone"
              type="tel"
              maxLength={20}
              placeholder="0901 234 567"
              value={draft.phone}
              disabled={busy}
              aria-invalid={Boolean(fieldErrors.phone)}
              aria-describedby={fieldErrors.phone ? "bs-create-phone-error" : undefined}
              onChange={(event) => updateField("phone", event.target.value)}
            />
            {fieldErrors.phone && (
              <span id="bs-create-phone-error" className="bs-field-error" role="alert">
                {fieldErrors.phone}
              </span>
            )}
          </div>
        </div>

        <footer className="branch-dialog-footer">
          <button type="button" className="button" disabled={busy} onClick={onClose}>
            Hủy
          </button>
          <button
            type="submit"
            className={role === "KDS" ? "button bs-btn-violet" : "button primary"}
            disabled={busy}
          >
            <BusyLabel busy={busy}>Tạo tài khoản</BusyLabel>
          </button>
        </footer>
      </form>
    </BranchDialog>
  );
}
