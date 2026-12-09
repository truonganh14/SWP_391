import type { AdminProfile } from "../../auth";
import {
  canToggleMemberStatus,
  displayUsername,
  memberInitials,
  roleLabel,
} from "../../services/branchStaffService";
import type { BranchStaffMember } from "../../types/branchStaff";
import BranchStaffMobileList from "./BranchStaffMobileList";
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

export default function BranchStaffTable({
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
    <>
      <div className="bs-table-scroll">
        <table className="bs-table">
          <thead>
            <tr>
              <th>Nhân viên</th>
              <th>Vai trò</th>
              <th>Tên đăng nhập</th>
              <th>Điện thoại</th>
              <th>Ngày tạo</th>
              <th>Trạng thái</th>
              <th className="bs-action-cell">Thao tác</th>
            </tr>
          </thead>
          <tbody>
            {items.map((member) => {
              const allowToggle = canToggleMemberStatus(actorRole, currentUserId, member);
              return (
                <tr key={member.userId}>
                  <td>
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
                      <strong>{member.fullName}</strong>
                    </button>
                  </td>
                  <td>
                    <span className="bs-badge bs-badge-role-staff">{roleLabel(member.role)}</span>
                    {member.assignmentStatus === "REMOVED" && (
                      <>{" "}<span className="bs-badge bs-badge-removed">Đã gỡ</span></>
                    )}
                  </td>
                  <td className="bs-muted">{displayUsername(member)}</td>
                  <td className="bs-muted">{member.phone || "—"}</td>
                  <td className="bs-muted">{formatDate(member.createdAt)}</td>
                  <td>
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
                  </td>
                  <td className="bs-action-cell">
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
                  </td>
                </tr>
              );
            })}
          </tbody>
        </table>
      </div>

      <BranchStaffMobileList
        items={items}
        actorRole={actorRole}
        currentUserId={currentUserId}
        busyUserId={busyUserId}
        formatDate={formatDate}
        onViewDetail={onViewDetail}
        onEdit={onEdit}
        onRequestLock={onRequestLock}
        onRequestUnlock={onRequestUnlock}
        onRequestRemove={onRequestRemove}
        onRequestReassign={onRequestReassign}
      />
    </>
  );
}
