import { LoaderCircle } from "lucide-react";
import type { StaffAccountStatus } from "../../types/branchStaff";

interface Props {
  checked: boolean;
  accountStatus: StaffAccountStatus;
  busy?: boolean;
  disabled?: boolean;
  label?: string;
  activeText?: string;
  inactiveText?: string;
  onToggle: () => void;
}

export default function BranchStaffSwitch({
  checked,
  accountStatus,
  busy = false,
  disabled = false,
  label = "Trạng thái tài khoản",
  activeText = "Hoạt động",
  inactiveText = "Tạm khóa",
  onToggle,
}: Props) {
  const isBanned = accountStatus === "BANNED";
  const statusText = isBanned ? "Bị khóa hệ thống" : checked ? activeText : inactiveText;

  return (
    <span className="bs-switch-wrap">
      <button
        type="button"
        role="switch"
        className="bs-switch"
        aria-checked={checked}
        aria-label={`${label}: ${statusText}`}
        disabled={disabled || busy || isBanned}
        title={isBanned ? "Tài khoản bị khóa bởi quản trị hệ thống (Super Admin)" : undefined}
        onClick={onToggle}
      >
        <span className="bs-switch-thumb" />
      </button>
      {busy && (
        <LoaderCircle
          className="restaurant-spin bs-switch-spinner"
          size={14}
          aria-hidden="true"
        />
      )}
      <span className={`bs-switch-label${isBanned ? " bs-switch-label-banned" : ""}`}>
        {statusText}
      </span>
    </span>
  );
}
