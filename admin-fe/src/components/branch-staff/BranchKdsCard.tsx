import { Monitor } from "lucide-react";
import type { AdminProfile } from "../../auth";
import {
  canToggleMemberStatus,
  displayUsername,
} from "../../services/branchStaffService";
import type { BranchStaffMember } from "../../types/branchStaff";
import BranchStaffSwitch from "./BranchStaffSwitch";
import BranchStaffUserMenu from "./BranchStaffUserMenu";

interface Props {
  member: BranchStaffMember;
  index: number;
  actorRole: AdminProfile["role"];
  currentUserId?: string;
  busy?: boolean;
  formatDate: (iso: string | null) => string;
  onViewDetail: (member: BranchStaffMember) => void;
  onEdit: (member: BranchStaffMember) => void;
  onRequestLock: (member: BranchStaffMember) => void;
  onRequestUnlock: (member: BranchStaffMember) => void;
  onRequestRemove: (member: BranchStaffMember) => void;
  onRequestReassign?: (member: BranchStaffMember) => void;
}

const bandIcons = ["bs-tone-orange", "bs-tone-violet", "bs-tone-blue"] as const;

export default function BranchKdsCard({
  member,
  index,
  actorRole,
  currentUserId,
  busy = false,
  formatDate,
  onViewDetail,
  onEdit,
  onRequestLock,
  onRequestUnlock,
  onRequestRemove,
  onRequestReassign,
}: Props) {
  const bandIndex = index % 3;
  const allowToggle = canToggleMemberStatus(actorRole, currentUserId, member);

  return (
    <li className="bs-kds-card">
      <div className={`bs-kds-head bs-kds-band-${bandIndex}`}>
        <div className="bs-kds-head-left">
          <span className={`bs-stat-icon ${bandIcons[bandIndex]}`} aria-hidden="true">
            <Monitor size={18} />
          </span>
          <span>Màn hình KDS</span>
          {member.assignmentStatus === "REMOVED" && (
            <span className="bs-badge bs-badge-removed">Đã gỡ</span>
          )}
        </div>

        <div className="bs-kds-head-actions">
          <button
            type="button"
            className="button button-small"
            onClick={() => onViewDetail(member)}
          >
            Chi tiết
          </button>
          <BranchStaffUserMenu
            member={member}
            actorRole={actorRole}
            currentUserId={currentUserId}
            busy={busy}
            onViewDetail={onViewDetail}
            onEdit={onEdit}
            onRequestLock={onRequestLock}
            onRequestUnlock={onRequestUnlock}
            onRequestRemove={onRequestRemove}
            onRequestReassign={onRequestReassign}
          />
        </div>
      </div>

      <div className="bs-kds-body">
        <h4 className="bs-kds-name">{member.fullName}</h4>
        <div className="bs-kds-meta">
          <span>{displayUsername(member)}</span>
          {member.phone && <span>SĐT: {member.phone}</span>}
          <span>Ngày tạo: {formatDate(member.createdAt)}</span>
        </div>

        <div className="bs-kds-foot">
          <BranchStaffSwitch
            checked={member.accountStatus === "ACTIVE"}
            accountStatus={member.accountStatus}
            busy={busy}
            disabled={!allowToggle}
            label={`Trạng thái ${member.fullName}`}
            activeText="Đang bật"
            inactiveText="Đã tắt"
            onToggle={() => {
              if (member.accountStatus === "ACTIVE") onRequestLock(member);
              else onRequestUnlock(member);
            }}
          />
        </div>
      </div>
    </li>
  );
}
