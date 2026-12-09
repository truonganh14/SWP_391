import { AlertTriangle } from "lucide-react";
import {
  BranchStaffApiError,
  branchStaffErrorMessage,
} from "../../services/branchStaffService";
import type { BranchStaffMember } from "../../types/branchStaff";
import BranchDialog, { BusyLabel } from "../BranchDialog";

interface Props {
  member: BranchStaffMember;
  branchName: string;
  busy: boolean;
  error: unknown;
  canRemoveAssignment: boolean;
  onClose: () => void;
  onConfirm: (confirmMultiBranch: boolean) => Promise<void>;
  onSwitchToRemoveAssignment: () => void;
}

export default function LockBranchUserDialog({
  member,
  branchName,
  busy,
  error,
  canRemoveAssignment,
  onClose,
  onConfirm,
  onSwitchToRemoveAssignment,
}: Props) {
  const requiresMultiBranchConfirm =
    error instanceof BranchStaffApiError
    && error.code === "MULTI_BRANCH_MANAGER_LOCK_REQUIRES_CONFIRMATION";

  return (
    <BranchDialog
      title={
        requiresMultiBranchConfirm
          ? "Xác nhận khóa quản lý nhiều chi nhánh"
          : "Tạm khóa tài khoản?"
      }
      busy={busy}
      onClose={onClose}
      className="bs-dialog-mobile"
    >
      <div className="branch-dialog-body bs-form-grid">
        {!requiresMultiBranchConfirm ? (
          <>
            <p>
              Tài khoản <strong>{member.fullName}</strong> ({member.email}) sẽ không thể đăng nhập. Chỉ có thể khóa hoặc mở lại theo quyền quản lý tài khoản.
            </p>
            <p className="bs-muted">
              Phân công tại chi nhánh <strong>{branchName}</strong> vẫn được giữ nguyên để có thể khôi phục hoạt động ngay khi mở khóa.
            </p>
            {Boolean(error) && (
              <div className="bs-error-box" role="alert">
                <span>{branchStaffErrorMessage(error)}</span>
              </div>
            )}
          </>
        ) : (
          <div className="bs-warning-box" role="alert">
            <div style={{ display: "flex", gap: "8px", alignItems: "flex-start" }}>
              <AlertTriangle size={18} aria-hidden="true" style={{ marginTop: "2px", flex: "none" }} />
              <div>
                <strong>{member.fullName} đang quản lý nhiều chi nhánh trong nhà hàng.</strong>
                <p style={{ margin: "6px 0 0" }}>
                  Khóa tài khoản sẽ chặn đăng nhập trên toàn bộ các chi nhánh mà quản lý này đang phụ trách. Nếu bạn chỉ muốn thu hồi quyền tại <strong>{branchName}</strong>, hãy chọn Gỡ phân công.
                </p>
              </div>
            </div>
          </div>
        )}
      </div>

      <footer className="branch-dialog-footer">
        <button type="button" className="button" disabled={busy} onClick={onClose}>
          Hủy
        </button>

        {requiresMultiBranchConfirm && canRemoveAssignment && (
          <button
            type="button"
            className="button"
            disabled={busy}
            onClick={onSwitchToRemoveAssignment}
          >
            Chỉ gỡ phân công chi nhánh này
          </button>
        )}

        <button
          type="button"
          className="button primary"
          disabled={busy}
          onClick={() => void onConfirm(requiresMultiBranchConfirm)}
        >
          <BusyLabel busy={busy}>
            {requiresMultiBranchConfirm ? "Xác nhận khóa toàn nhà hàng" : "Tạm khóa"}
          </BusyLabel>
        </button>
      </footer>
    </BranchDialog>
  );
}
