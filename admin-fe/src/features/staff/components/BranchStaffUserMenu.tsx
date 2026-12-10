import { Ellipsis, Eye, Lock, Pencil, RotateCcw, Unlock, UserMinus } from "lucide-react";
import type { AdminProfile } from "../../../shared/api/auth";
import {
  canEditMember,
  canManageMember,
  canRemoveMemberAssignment,
  canToggleMemberStatus,
} from "../api/branchStaffService";
import type { BranchStaffMember } from "../types";
import Dropdown from "../../../shared/components/Dropdown";

interface Props {
  member: BranchStaffMember;
  actorRole: AdminProfile["role"];
  currentUserId?: string;
  busy?: boolean;
  onViewDetail: (member: BranchStaffMember) => void;
  onEdit: (member: BranchStaffMember) => void;
  onRequestLock: (member: BranchStaffMember) => void;
  onRequestUnlock: (member: BranchStaffMember) => void;
  onRequestRemove: (member: BranchStaffMember) => void;
  onRequestReassign?: (member: BranchStaffMember) => void;
}

export default function BranchStaffUserMenu({
  member,
  actorRole,
  currentUserId,
  busy = false,
  onViewDetail,
  onEdit,
  onRequestLock,
  onRequestUnlock,
  onRequestRemove,
  onRequestReassign,
}: Props) {
  const allowEdit = canEditMember(actorRole, member);
  const allowStatus = canToggleMemberStatus(actorRole, currentUserId, member);
  const allowRemove = canRemoveMemberAssignment(actorRole, currentUserId, member);
  const allowReassign = Boolean(
    onRequestReassign
      && member.assignmentStatus === "REMOVED"
      && member.accountStatus === "ACTIVE"
      && canManageMember(actorRole, member.role),
  );

  return (
    <Dropdown
      label={`Thao tác với ${member.fullName}`}
      variant="bs-menu-dropdown"
      menu
      portal
      trigger={<Ellipsis size={18} aria-hidden="true" />}
    >
      {(close) => (
        <>
          <button
            type="button"
            role="menuitem"
            className="bs-menu-item"
            onClick={() => {
              close();
              onViewDetail(member);
            }}
          >
            <Eye size={15} aria-hidden="true" /> Xem chi tiết
          </button>

          {allowEdit && (
            <button
              type="button"
              role="menuitem"
              className="bs-menu-item"
              disabled={busy}
              onClick={() => {
                close();
                onEdit(member);
              }}
            >
              <Pencil size={15} aria-hidden="true" /> Chỉnh sửa
            </button>
          )}

          {allowStatus && member.accountStatus === "ACTIVE" && (
            <button
              type="button"
              role="menuitem"
              className="bs-menu-item bs-menu-danger"
              disabled={busy}
              onClick={() => {
                close();
                onRequestLock(member);
              }}
            >
              <Lock size={15} aria-hidden="true" /> Tạm khóa tài khoản
            </button>
          )}

          {allowStatus && member.accountStatus === "INACTIVE" && (
            <button
              type="button"
              role="menuitem"
              className="bs-menu-item"
              disabled={busy}
              onClick={() => {
                close();
                onRequestUnlock(member);
              }}
            >
              <Unlock size={15} aria-hidden="true" /> Kích hoạt lại
            </button>
          )}

          {allowRemove && (
            <button
              type="button"
              role="menuitem"
              className="bs-menu-item bs-menu-danger"
              disabled={busy}
              onClick={() => {
                close();
                onRequestRemove(member);
              }}
            >
              <UserMinus size={15} aria-hidden="true" /> Gỡ phân công
            </button>
          )}

          {allowReassign && onRequestReassign && (
            <button
              type="button"
              role="menuitem"
              className="bs-menu-item"
              disabled={busy}
              onClick={() => {
                close();
                onRequestReassign(member);
              }}
            >
              <RotateCcw size={15} aria-hidden="true" /> Gán lại chi nhánh
            </button>
          )}
        </>
      )}
    </Dropdown>
  );
}
