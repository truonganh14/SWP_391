import { useState } from "react";
import type { FormEvent } from "react";
import type { AdminProfile } from "../../auth";
import {
  branchStaffErrorMessage,
  canToggleMemberStatus,
  prepareUpdateStaff,
  roleLabel,
} from "../../services/branchStaffService";
import type {
  BranchStaffMember,
  EditStaffDraft,
  UpdateBranchStaffPayload,
} from "../../types/branchStaff";
import BranchDialog, { BusyLabel } from "../BranchDialog";
import BranchStaffSwitch from "./BranchStaffSwitch";

export interface EditBranchUserSubmission {
  profilePayload?: UpdateBranchStaffPayload;
  targetAccountStatus?: "ACTIVE" | "INACTIVE";
}

interface Props {
  member: BranchStaffMember;
  actorRole: AdminProfile["role"];
  currentUserId?: string;
  isOwner: boolean;
  busy: boolean;
  error: unknown;
  onClose: () => void;
  onSubmit: (submission: EditBranchUserSubmission) => Promise<void>;
}

export default function EditBranchUserDialog({
  member,
  actorRole,
  currentUserId,
  isOwner,
  busy,
  error,
  onClose,
  onSubmit,
}: Props) {
  const [draft, setDraft] = useState<EditStaffDraft>({
    fullName: member.fullName,
    phone: member.phone ?? "",
    avatar: member.avatar ?? "",
    role: member.role,
  });
  const [targetActive, setTargetActive] = useState(member.accountStatus === "ACTIVE");
  const [fieldErrors, setFieldErrors] = useState<Partial<Record<keyof EditStaffDraft, string>>>({});

  const isBanned = member.accountStatus === "BANNED";
  const isKds = member.role === "KDS";
  const canSwitchRole = isOwner && (member.role === "STAFF" || member.role === "KDS");
  // MANAGER lock must go through LockBranchUserDialog (multi-branch confirmation flow of WF2-14).
  const isManager = member.role === "MANAGER";
  const allowToggleStatus = !isManager && canToggleMemberStatus(actorRole, currentUserId, member);
  const prepared = prepareUpdateStaff(member, draft, isOwner);
  const initialActive = member.accountStatus === "ACTIVE";
  const statusChanged = allowToggleStatus && targetActive !== initialActive;
  const hasAnyChanges = prepared.hasChanges || statusChanged;

  function updateField<K extends keyof EditStaffDraft>(key: K, value: EditStaffDraft[K]) {
    setDraft((prev) => ({ ...prev, [key]: value }));
    if (fieldErrors[key]) {
      setFieldErrors((prev) => ({ ...prev, [key]: undefined }));
    }
  }

  function handleSubmit(event: FormEvent) {
    event.preventDefault();
    if (busy || isBanned) return;
    const result = prepareUpdateStaff(member, draft, isOwner);
    if (!result.valid) {
      setFieldErrors(result.errors);
      return;
    }
    if (!result.hasChanges && !statusChanged) return;
    setFieldErrors({});
    void onSubmit({
      profilePayload: result.hasChanges ? result.payload : undefined,
      targetAccountStatus: statusChanged ? (targetActive ? "ACTIVE" : "INACTIVE") : undefined,
    });
  }

  return (
    <BranchDialog
      title={isKds ? "Chỉnh sửa màn hình KDS" : "Chỉnh sửa thông tin nhân sự"}
      busy={busy}
      onClose={onClose}
      className="bs-dialog-mobile"
    >
      <form onSubmit={handleSubmit} noValidate>
        <div className="branch-dialog-body bs-form-grid">
          {isBanned && (
            <div className="bs-error-box" role="alert">
              <span>
                Tài khoản này đang bị khóa bởi quản trị hệ thống (BANNED) và không thể chỉnh sửa tại đây.
              </span>
            </div>
          )}

          {Boolean(error) && (
            <div className="bs-error-box" role="alert">
              <span>{branchStaffErrorMessage(error)}</span>
            </div>
          )}

          <p className="bs-field-hint">
            Email đăng nhập là định danh WF1 và chỉ được xem. Theo hợp đồng WF2-14 (<code>PUT .../staff/{"{userId}"}</code>), bạn có thể cập nhật tên, điện thoại và trạng thái tài khoản.
          </p>

          <div className="bs-field">
            <label htmlFor="bs-edit-email">Email đăng nhập (chỉ đọc)</label>
            <input id="bs-edit-email" type="email" value={member.email} disabled readOnly />
            <span className="bs-field-hint">
              Email là định danh WF1 và không hỗ trợ thay đổi qua quản lý nhân sự chi nhánh.
            </span>
          </div>

          <div className="bs-field">
            <label htmlFor="bs-edit-role">Vai trò</label>
            {canSwitchRole ? (
              <select
                id="bs-edit-role"
                value={draft.role}
                disabled={busy || isBanned}
                onChange={(event) => updateField("role", event.target.value as "STAFF" | "KDS")}
              >
                <option value="STAFF">Nhân viên (STAFF)</option>
                <option value="KDS">Màn hình KDS (KDS)</option>
              </select>
            ) : (
              <input
                id="bs-edit-role"
                type="text"
                value={`${roleLabel(member.role)} (${member.role})`}
                disabled
                readOnly
              />
            )}
            <span className="bs-field-hint">
              {canSwitchRole
                ? "Chỉ Chủ nhà hàng mới được chuyển đổi qua lại giữa Nhân viên (STAFF) và Màn hình KDS."
                : member.role === "MANAGER"
                  ? "Không thể thay đổi cấp vai trò Quản lý (MANAGER) tại biểu mẫu này."
                  : "Chỉ Chủ nhà hàng mới có quyền thay đổi vai trò giữa Nhân viên và KDS."}
            </span>
          </div>

          <div className="bs-field">
            <label htmlFor="bs-edit-name">
              {isKds ? "Tên màn hình *" : "Họ tên *"}
            </label>
            <input
              id="bs-edit-name"
              type="text"
              maxLength={100}
              required
              value={draft.fullName}
              disabled={busy || isBanned}
              aria-invalid={Boolean(fieldErrors.fullName)}
              aria-describedby={fieldErrors.fullName ? "bs-edit-name-error" : undefined}
              onChange={(event) => updateField("fullName", event.target.value)}
            />
            {fieldErrors.fullName && (
              <span id="bs-edit-name-error" className="bs-field-error" role="alert">
                {fieldErrors.fullName}
              </span>
            )}
          </div>

          <div className="bs-field">
            <label htmlFor="bs-edit-phone">Điện thoại</label>
            <input
              id="bs-edit-phone"
              type="tel"
              maxLength={20}
              placeholder="Để trống nếu muốn xóa số điện thoại"
              value={draft.phone}
              disabled={busy || isBanned}
              aria-invalid={Boolean(fieldErrors.phone)}
              aria-describedby={fieldErrors.phone ? "bs-edit-phone-error" : undefined}
              onChange={(event) => updateField("phone", event.target.value)}
            />
            {fieldErrors.phone && (
              <span id="bs-edit-phone-error" className="bs-field-error" role="alert">
                {fieldErrors.phone}
              </span>
            )}
          </div>

          <div className="bs-field">
            <label htmlFor="bs-edit-avatar">Ảnh đại diện (URL, tùy chọn)</label>
            <input
              id="bs-edit-avatar"
              type="url"
              maxLength={500}
              placeholder="https://... (để trống nếu muốn xóa)"
              value={draft.avatar}
              disabled={busy || isBanned}
              aria-invalid={Boolean(fieldErrors.avatar)}
              aria-describedby={fieldErrors.avatar ? "bs-edit-avatar-error" : undefined}
              onChange={(event) => updateField("avatar", event.target.value)}
            />
            {fieldErrors.avatar && (
              <span id="bs-edit-avatar-error" className="bs-field-error" role="alert">
                {fieldErrors.avatar}
              </span>
            )}
          </div>

          <div className="bs-edit-status-box">
            <div className="bs-edit-status-head">
              <strong>Trạng thái tài khoản</strong>
              <BranchStaffSwitch
                checked={isBanned ? false : targetActive}
                accountStatus={isBanned ? "BANNED" : targetActive ? "ACTIVE" : "INACTIVE"}
                busy={busy && statusChanged}
                disabled={!allowToggleStatus || busy || isBanned}
                label={`Trạng thái tài khoản ${member.fullName}`}
                activeText="Đang bật"
                inactiveText="Đã tắt"
                onToggle={() => setTargetActive((prev) => !prev)}
              />
            </div>
            <span className="bs-field-hint">
              {isBanned
                ? "Tài khoản bị quản trị hệ thống khóa cứng (BANNED) và không thể kích hoạt lại tại đây."
                : isManager
                  ? "Dùng thao tác Tạm khóa / Kích hoạt lại trong trình đơn để thay đổi trạng thái tài khoản quản lý."
                  : !allowToggleStatus
                  ? "Bạn không thể thay đổi trạng thái tài khoản này."
                  : "Bật hoặc tắt quyền đăng nhập của tài khoản; phân công chi nhánh vẫn được giữ nguyên."}
            </span>
          </div>
        </div>

        <footer className="branch-dialog-footer">
          <button type="button" className="button" disabled={busy} onClick={onClose}>
            Hủy
          </button>
          <button
            type="submit"
            className={isKds ? "button bs-btn-violet" : "button primary"}
            disabled={busy || isBanned || !hasAnyChanges}
          >
            <BusyLabel busy={busy}>Lưu thay đổi</BusyLabel>
          </button>
        </footer>
      </form>
    </BranchDialog>
  );
}
