import { branchStaffErrorMessage } from "../../services/branchStaffService";
import type { BranchStaffMember } from "../../types/branchStaff";
import BranchDialog, { BusyLabel } from "../BranchDialog";

interface Props {
  member: BranchStaffMember;
  branchName: string;
  busy: boolean;
  error: unknown;
  onClose: () => void;
  onConfirm: () => Promise<void>;
}

export default function RemoveAssignmentDialog({
  member,
  branchName,
  busy,
  error,
  onClose,
  onConfirm,
}: Props) {
  return (
    <BranchDialog
      title="Gỡ phân công khỏi chi nhánh?"
      busy={busy}
      onClose={onClose}
      className="bs-dialog-mobile"
    >
      <div className="branch-dialog-body bs-form-grid">
        <p>
          Bạn có chắc chắn muốn gỡ phân công của <strong>{member.fullName}</strong> ({member.email}) khỏi chi nhánh{" "}
          <strong>{branchName}</strong>?
        </p>
        <p className="bs-muted">
          Thao tác này chỉ thu hồi liên kết với chi nhánh hiện tại (<code>assignmentStatus = REMOVED</code>). Tài khoản người dùng không bị xóa và không bị khóa.
        </p>
        {Boolean(error) && (
          <div className="bs-error-box" role="alert">
            <span>{branchStaffErrorMessage(error)}</span>
          </div>
        )}
      </div>

      <footer className="branch-dialog-footer">
        <button type="button" className="button" disabled={busy} onClick={onClose}>
          Hủy
        </button>
        <button
          type="button"
          className="button bd-danger-button"
          disabled={busy}
          onClick={() => void onConfirm()}
        >
          <BusyLabel busy={busy}>Gỡ phân công</BusyLabel>
        </button>
      </footer>
    </BranchDialog>
  );
}
