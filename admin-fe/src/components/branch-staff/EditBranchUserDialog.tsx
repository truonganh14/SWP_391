import { Info } from "lucide-react";
import { useState } from "react";
import type { FormEvent } from "react";
import {
  accountStatusLabel,
  branchStaffErrorMessage,
  prepareUpdateStaff,
  roleLabel,
} from "../../services/branchStaffService";
import type {
  BranchStaffMember,
  EditStaffDraft,
  UpdateBranchStaffPayload,
} from "../../types/branchStaff";
import BranchDialog, { BusyLabel } from "../BranchDialog";

interface Props {
  member: BranchStaffMember;
  isOwner: boolean;
  busy: boolean;
  error: unknown;
  onClose: () => void;
  onSubmit: (payload: UpdateBranchStaffPayload) => Promise<void>;
}

export default function EditBranchUserDialog({
  member,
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
  const [fieldErrors, setFieldErrors] = useState<Partial<Record<keyof EditStaffDraft, string>>>({});

  const isBanned = member.accountStatus === "BANNED";
  const canSwitchRole = isOwner && (member.role === "STAFF" || member.role === "KDS");
  const prepared = prepareUpdateStaff(member, draft, isOwner);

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
    if (!result.hasChanges) return;
    setFieldErrors({});
    void onSubmit(result.payload);
  }

  return (
    <BranchDialog
      title="Chỉnh sửa thông tin nhân sự"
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

          <div className="bs-field">
            <label htmlFor="bs-edit-email">Email đăng nhập (chỉ đọc)</label>
            <input id="bs-edit-email" type="email" value={member.email} readOnly />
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
              <input id="bs-edit-role" type="text" value={`${roleLabel(member.role)} (MANAGER)`} readOnly />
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
              {member.role === "KDS" ? "Tên màn hình KDS *" : "Họ tên *"}
            </label>
            <input
              id="bs-edit-name"
              type="text"
              maxLength={100}
              required
              value={draft.fullName}
              disabled={busy || isBanned}
              aria-invalid={Boolean(fieldErrors.fullName)}
              onChange={(event) => updateField("fullName", event.target.value)}
            />
            {fieldErrors.fullName && <span className="bs-field-error">{fieldErrors.fullName}</span>}
          </div>

          <div className="bs-field">
            <label htmlFor="bs-edit-phone">Số điện thoại</label>
            <input
              id="bs-edit-phone"
              type="tel"
              maxLength={20}
              placeholder="Để trống nếu muốn xóa số điện thoại"
              value={draft.phone}
              disabled={busy || isBanned}
              aria-invalid={Boolean(fieldErrors.phone)}
              onChange={(event) => updateField("phone", event.target.value)}
            />
            {fieldErrors.phone && <span className="bs-field-error">{fieldErrors.phone}</span>}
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
              onChange={(event) => updateField("avatar", event.target.value)}
            />
            {fieldErrors.avatar && <span className="bs-field-error">{fieldErrors.avatar}</span>}
          </div>

          <div className="bd-note">
            <Info size={16} aria-hidden="true" />
            <span>
              Trạng thái tài khoản hiện tại: <strong>{accountStatusLabel(member.accountStatus)}</strong>. Để tạm khóa hoặc kích hoạt lại tài khoản, hãy dùng công tắc trạng thái hoặc trình đơn thao tác.
            </span>
          </div>
        </div>

        <footer className="branch-dialog-footer">
          <button type="button" className="button" disabled={busy} onClick={onClose}>
            Hủy
          </button>
          <button
            type="submit"
            className="button primary"
            disabled={busy || isBanned || !prepared.hasChanges}
          >
            <BusyLabel busy={busy}>Lưu thay đổi</BusyLabel>
          </button>
        </footer>
      </form>
    </BranchDialog>
  );
}
