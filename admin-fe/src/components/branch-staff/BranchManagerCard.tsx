import { RotateCcw, Shield } from "lucide-react";
import type { AdminProfile } from "../../auth";
import {
  accountStatusLabel,
  canToggleMemberStatus,
  memberInitials,
} from "../../services/branchStaffService";
import type {
  BranchStaffMember,
  StaffAccountStatusFilter,
  StaffAssignmentFilter,
} from "../../types/branchStaff";
import BranchStaffSwitch from "./BranchStaffSwitch";
import BranchStaffUserMenu from "./BranchStaffUserMenu";

interface Props {
  managers: BranchStaffMember[];
  removedManagers?: BranchStaffMember[];
  statusFilter?: StaffAccountStatusFilter;
  assignmentFilter?: StaffAssignmentFilter;
  isOwner: boolean;
  actorRole: AdminProfile["role"];
  currentUserId?: string;
  busyUserId?: string;
  onAssignManager: () => void;
  onChangeManager: (existing: BranchStaffMember) => void;
  onCreateManager: () => void;
  onViewDetail: (member: BranchStaffMember) => void;
  onEdit: (member: BranchStaffMember) => void;
  onRequestLock: (member: BranchStaffMember) => void;
  onRequestUnlock: (member: BranchStaffMember) => void;
  onRequestRemove: (member: BranchStaffMember) => void;
  onRequestReassign?: (member: BranchStaffMember) => void;
}

function statusBadgeClass(status: BranchStaffMember["accountStatus"]) {
  if (status === "ACTIVE") return "bs-badge bs-badge-active";
  if (status === "BANNED") return "bs-badge bs-badge-banned";
  return "bs-badge bs-badge-inactive";
}

export default function BranchManagerCard({
  managers,
  removedManagers = [],
  statusFilter = "ALL",
  assignmentFilter = "ACTIVE",
  isOwner,
  actorRole,
  currentUserId,
  busyUserId,
  onAssignManager,
  onCreateManager,
  onViewDetail,
  onEdit,
  onRequestLock,
  onRequestUnlock,
  onRequestRemove,
  onRequestReassign,
}: Props) {
  const viewingRemoved = assignmentFilter === "REMOVED";
  const displayedManagers = viewingRemoved
    ? removedManagers
    : statusFilter === "ACTIVE"
      ? managers.filter((item) => item.accountStatus === "ACTIVE")
      : statusFilter === "INACTIVE"
        ? managers.filter((item) => item.accountStatus === "INACTIVE")
        : managers;
  const hasManager = managers.length > 0;

  return (
    <section className="bs-card bs-card-compact" aria-labelledby="bs-manager-heading">
      <div className="bs-card-head bs-card-head-center">
        <div className="bs-manager-head-left">
          <span className="bs-manager-shield" aria-hidden="true">
            <Shield size={18} />
          </span>
          <div>
            <h3 id="bs-manager-heading">Quản lý chi nhánh</h3>
            <p>
              {viewingRemoved
                ? displayedManagers.length > 0
                  ? `Có ${displayedManagers.length} quản lý đã gỡ phân công khỏi chi nhánh này.`
                  : "Không có quản lý nào đã gỡ phân công."
                : statusFilter === "ACTIVE"
                  ? displayedManagers.length > 0
                    ? `Có ${displayedManagers.length} quản lý đang hoạt động tại chi nhánh này.`
                    : "Không có quản lý nào đang hoạt động."
                  : statusFilter === "INACTIVE"
                    ? displayedManagers.length > 0
                      ? `Có ${displayedManagers.length} quản lý đang tạm khóa tại chi nhánh này.`
                      : "Không có quản lý nào đang tạm khóa."
                    : hasManager
                      ? managers.length === 1
                        ? `Đang phụ trách: ${managers[0].fullName}`
                        : `Hiện có ${managers.length} quản lý đang phụ trách chi nhánh này.`
                      : "Chưa cấp tài khoản quản lý cho chi nhánh này."}
            </p>
          </div>
        </div>

        {isOwner && (
          <div className="bs-card-actions">
            <button
              type="button"
              className="button bs-btn-soft"
              onClick={onAssignManager}
            >
              Gán manager có sẵn
            </button>
            <button
              type="button"
              className="button primary"
              onClick={onCreateManager}
            >
              Tạo tài khoản manager
            </button>
          </div>
        )}
      </div>

      {displayedManagers.length > 0 && (
        <ul className="bs-manager-list">
          {displayedManagers.map((manager) => {
            const allowToggle = canToggleMemberStatus(actorRole, currentUserId, manager);
            const isBusy = busyUserId === manager.userId;
            return (
              <li className="bs-manager-item" key={manager.userId}>
                <div className="bs-manager-main">
                  <span className="bs-avatar bs-tone-amber">
                    {memberInitials(manager.fullName)}
                    {manager.avatar && (
                      <img
                        src={manager.avatar}
                        alt=""
                        referrerPolicy="no-referrer"
                        onError={(event) => { event.currentTarget.hidden = true; }}
                      />
                    )}
                  </span>
                  <div className="bs-manager-text">
                    <div className="bs-manager-name-row">
                      <button
                        type="button"
                        className="bs-manager-name-btn"
                        onClick={() => onViewDetail(manager)}
                      >
                        {manager.fullName}
                      </button>
                      <span className={statusBadgeClass(manager.accountStatus)}>
                        {accountStatusLabel(manager.accountStatus)}
                      </span>
                      {manager.assignmentStatus === "REMOVED" && (
                        <span className="bs-badge bs-badge-removed">Đã gỡ</span>
                      )}
                    </div>
                    <div className="bs-manager-meta">
                      <span>{manager.email}</span>
                      {manager.phone && <span>{manager.phone}</span>}
                    </div>
                  </div>
                </div>

                <div className="bs-manager-item-actions">
                  {isOwner && manager.assignmentStatus === "ACTIVE" && (
                    <BranchStaffSwitch
                      checked={manager.accountStatus === "ACTIVE"}
                      accountStatus={manager.accountStatus}
                      busy={isBusy}
                      disabled={!allowToggle || Boolean(busyUserId && !isBusy)}
                      label={`Trạng thái ${manager.fullName}`}
                      onToggle={() => {
                        if (manager.accountStatus === "ACTIVE") onRequestLock(manager);
                        else onRequestUnlock(manager);
                      }}
                    />
                  )}
                  {isOwner && manager.assignmentStatus === "REMOVED" && manager.accountStatus === "ACTIVE" && onRequestReassign && (
                    <button
                      type="button"
                      className="button button-small bs-btn-assign-pos"
                      disabled={Boolean(busyUserId)}
                      onClick={() => onRequestReassign(manager)}
                    >
                      <RotateCcw size={13} aria-hidden="true" /> Gán lại
                    </button>
                  )}
                  <button
                    type="button"
                    className="button button-small"
                    onClick={() => onViewDetail(manager)}
                  >
                    Chi tiết
                  </button>
                  {isOwner && (
                    <BranchStaffUserMenu
                      member={manager}
                      actorRole={actorRole}
                      currentUserId={currentUserId}
                      busy={isBusy}
                      onViewDetail={onViewDetail}
                      onEdit={onEdit}
                      onRequestLock={onRequestLock}
                      onRequestUnlock={onRequestUnlock}
                      onRequestRemove={onRequestRemove}
                      onRequestReassign={onRequestReassign}
                    />
                  )}
                </div>
              </li>
            );
          })}
        </ul>
      )}
    </section>
  );
}
