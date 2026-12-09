import { Shield, UserPlus, Users } from "lucide-react";
import type { AdminProfile } from "../../auth";
import {
  accountStatusLabel,
  memberInitials,
} from "../../services/branchStaffService";
import type { BranchStaffMember } from "../../types/branchStaff";
import BranchStaffUserMenu from "./BranchStaffUserMenu";

interface Props {
  managers: BranchStaffMember[];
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
}

function statusBadgeClass(status: BranchStaffMember["accountStatus"]) {
  if (status === "ACTIVE") return "bs-badge bs-badge-active";
  if (status === "BANNED") return "bs-badge bs-badge-banned";
  return "bs-badge bs-badge-inactive";
}

export default function BranchManagerCard({
  managers,
  isOwner,
  actorRole,
  currentUserId,
  busyUserId,
  onAssignManager,
  onChangeManager,
  onCreateManager,
  onViewDetail,
  onEdit,
  onRequestLock,
  onRequestUnlock,
  onRequestRemove,
}: Props) {
  const hasManager = managers.length > 0;

  return (
    <section className="surface bs-card" aria-labelledby="bs-manager-heading">
      <div className="bs-card-head">
        <div className="bs-card-title-wrap">
          <span className="bs-stat-icon bs-tone-amber" aria-hidden="true">
            <Shield size={20} />
          </span>
          <div>
            <h3 id="bs-manager-heading">Quản lý chi nhánh</h3>
            <p>
              {hasManager
                ? managers.length === 1
                  ? `Đang phụ trách: ${managers[0].fullName}`
                  : `Hiện có ${managers.length} quản lý đang phụ trách chi nhánh này.`
                : "Chưa cấp tài khoản quản lý cho chi nhánh này."}
            </p>
          </div>
        </div>

        {isOwner && (
          <div className="bs-card-actions">
            {hasManager ? (
              <>
                <button
                  type="button"
                  className="button"
                  onClick={() => onChangeManager(managers[0])}
                >
                  <Users size={16} aria-hidden="true" /> Đổi quản lý
                </button>
                <button
                  type="button"
                  className="button"
                  onClick={onCreateManager}
                >
                  <UserPlus size={16} aria-hidden="true" /> Tạo tài khoản quản lý
                </button>
              </>
            ) : (
              <>
                <button
                  type="button"
                  className="button"
                  onClick={onAssignManager}
                >
                  <Users size={16} aria-hidden="true" /> Gán quản lý có sẵn
                </button>
                <button
                  type="button"
                  className="button primary"
                  onClick={onCreateManager}
                >
                  <UserPlus size={16} aria-hidden="true" /> Tạo tài khoản quản lý
                </button>
              </>
            )}
          </div>
        )}
      </div>

      {hasManager && (
        <ul className="bs-manager-list">
          {managers.map((manager) => (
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
                  </div>
                  <div className="bs-manager-meta">
                    <span>{manager.email}</span>
                    {manager.phone && <span>{manager.phone}</span>}
                    <span className="bs-mono">ID: {manager.userId}</span>
                  </div>
                </div>
              </div>

              <div className="bs-manager-item-actions">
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
                    busy={busyUserId === manager.userId}
                    onViewDetail={onViewDetail}
                    onEdit={onEdit}
                    onRequestLock={onRequestLock}
                    onRequestUnlock={onRequestUnlock}
                    onRequestRemove={onRequestRemove}
                  />
                )}
              </div>
            </li>
          ))}
        </ul>
      )}
    </section>
  );
}
