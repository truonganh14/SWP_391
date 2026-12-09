import type { AdminProfile } from "../../auth";
import {
  canToggleMemberStatus,
  displayUsername,
  memberInitials,
  roleLabel,
} from "../../services/branchStaffService";
import type { BranchStaffMember } from "../../types/branchStaff";
import BranchStaffSwitch from "./BranchStaffSwitch";
import BranchStaffUserMenu from "./BranchStaffUserMenu";

interface Props {
  items: BranchStaffMember[];
  actorRole: AdminProfile["role"];
  currentUserId?: string;
  busyUserId?: string;
  formatDate: (iso: string | null) => string;
  onViewDetail: (member: BranchStaffMember) => void;
  onEdit: (member: BranchStaffMember) => void;
  onRequestLock: (member: BranchStaffMember) => void;
  onRequestUnlock: (member: BranchStaffMember) => void;
  onRequestRemove: (member: BranchStaffMember) => void;
  onRequestReassign?: (member: BranchStaffMember) => void;
}

export default function BranchStaffMobileList({
  items,
  actorRole,
  currentUserId,
  busyUserId,
  formatDate,
  onViewDetail,
  onEdit,
  onRequestLock,
  onRequestUnlock,
  onRequestRemove,
  onRequestReassign,
}: Props) {
  return (
    <ul className="bs-mobile-list" aria-label="Danh sách nhân viên POS (giao diện di động)">
      {items.map((member) => {
        const allowToggle = canToggleMemberStatus(actorRole, currentUserId, member);
        return (
          <li className="bs-mobile-card" key={member.userId}>
            <div className="bs-mobile-card-top">
              <button
                type="button"
                className="bs-user-cell"
                onClick={() => onViewDetail(member)}
              >
                <span className="bs-avatar bs-tone-orange">
                  {memberInitials(member.fullName)}
                  {member.avatar && (
                    <img
                      src={member.avatar}
                      alt=""
                      referrerPolicy="no-referrer"
                      onError={(event) => { event.currentTarget.hidden = true; }}
                    />
                  )}
                </span>
                <div>
                  <strong>{member.fullName}</strong>
                  <div>
                    <span className="bs-badge bs-badge-role-staff">{roleLabel(member.role)}</span>
                    {member.assignmentStatus === "REMOVED" && (
                      <>{" "}<span className="bs-badge bs-badge-removed">Đã gỡ phân công</span></>
                    )}
                  </div>
                </div>
              </button>

              <BranchStaffUserMenu
                member={member}
                actorRole={actorRole}
                currentUserId={currentUserId}
                busy={busyUserId === member.userId}
                onViewDetail={onViewDetail}
                onEdit={onEdit}
                onRequestLock={onRequestLock}
                onRequestUnlock={onRequestUnlock}
                onRequestRemove={onRequestRemove}
                onRequestReassign={onRequestReassign}
              />
            </div>

            <div className="bs-mobile-card-meta">
              <span>Đăng nhập: {displayUsername(member)}</span>
              <span>Điện thoại: {member.phone || "—"}</span>
              <span>Ngày tạo: {formatDate(member.createdAt)}</span>
            </div>

            <div className="bs-mobile-card-foot">
              <BranchStaffSwitch
                checked={member.accountStatus === "ACTIVE"}
                accountStatus={member.accountStatus}
                busy={busyUserId === member.userId}
                disabled={!allowToggle || Boolean(busyUserId && busyUserId !== member.userId)}
                label={`Trạng thái ${member.fullName}`}
                onToggle={() => {
                  if (member.accountStatus === "ACTIVE") onRequestLock(member);
                  else onRequestUnlock(member);
                }}
              />
              <button
                type="button"
                className="button button-small"
                onClick={() => onViewDetail(member)}
              >
                Chi tiết
              </button>
            </div>
          </li>
        );
      })}
    </ul>
  );
}
