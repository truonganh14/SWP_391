import { Lock, Pencil, Unlock, UserMinus, X } from "lucide-react";
import { useEffect, useState } from "react";
import type { AdminProfile } from "../../auth";
import {
  accountStatusLabel,
  assignmentStatusLabel,
  BranchStaffApiError,
  branchStaffErrorMessage,
  branchStaffService,
  canEditMember,
  canRemoveMemberAssignment,
  canToggleMemberStatus,
  displayUsername,
  memberInitials,
  roleLabel,
} from "../../services/branchStaffService";
import type { BranchStaffMember } from "../../types/branchStaff";
import BranchStaffSwitch from "./BranchStaffSwitch";

interface Props {
  token: string;
  branchId: string;
  branchName: string;
  initialMember: BranchStaffMember;
  actorRole: AdminProfile["role"];
  currentUserId?: string;
  busyUserId?: string;
  formatDateTime: (iso: string | null) => string;
  onExpired: () => void;
  onClose: () => void;
  onEdit: (member: BranchStaffMember) => void;
  onRequestLock: (member: BranchStaffMember) => void;
  onRequestUnlock: (member: BranchStaffMember) => void;
  onRequestRemove: (member: BranchStaffMember) => void;
}

function roleTone(role: BranchStaffMember["role"]) {
  if (role === "MANAGER") return { avatar: "bs-tone-amber", badge: "bs-badge bs-badge-role-manager" };
  if (role === "KDS") return { avatar: "bs-tone-violet", badge: "bs-badge bs-badge-role-kds" };
  return { avatar: "bs-tone-orange", badge: "bs-badge bs-badge-role-staff" };
}

function accountBadgeClass(status: BranchStaffMember["accountStatus"]) {
  if (status === "ACTIVE") return "bs-badge bs-badge-active";
  if (status === "BANNED") return "bs-badge bs-badge-banned";
  return "bs-badge bs-badge-inactive";
}

export default function BranchUserDetailSheet({
  token,
  branchId,
  branchName,
  initialMember,
  actorRole,
  currentUserId,
  busyUserId,
  formatDateTime,
  onExpired,
  onClose,
  onEdit,
  onRequestLock,
  onRequestUnlock,
  onRequestRemove,
}: Props) {
  const [member, setMember] = useState<BranchStaffMember>(initialMember);
  const [loading, setLoading] = useState(initialMember.assignmentStatus === "ACTIVE");
  const [detailError, setDetailError] = useState("");

  useEffect(() => {
    setMember(initialMember);
  }, [initialMember]);

  useEffect(() => {
    if (initialMember.assignmentStatus !== "ACTIVE") {
      setLoading(false);
      return;
    }
    const controller = new AbortController();
    setLoading(true);
    setDetailError("");
    void branchStaffService
      .getStaffDetail(token, controller.signal, branchId, initialMember.userId)
      .then((fresh) => {
        if (controller.signal.aborted) return;
        setMember(fresh);
        setLoading(false);
      })
      .catch((failure: unknown) => {
        if (controller.signal.aborted) return;
        if (failure instanceof BranchStaffApiError && failure.status === 401) {
          onExpired();
          return;
        }
        setDetailError(branchStaffErrorMessage(failure));
        setLoading(false);
      });
    return () => controller.abort();
  }, [token, branchId, initialMember.userId, initialMember.assignmentStatus, onExpired]);

  useEffect(() => {
    const onKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") {
        event.preventDefault();
        onClose();
      }
    };
    window.addEventListener("keydown", onKeyDown);
    return () => window.removeEventListener("keydown", onKeyDown);
  }, [onClose]);

  const tone = roleTone(member.role);
  const allowToggle = canToggleMemberStatus(actorRole, currentUserId, member);
  const allowEdit = canEditMember(actorRole, member);
  const allowRemove = canRemoveMemberAssignment(actorRole, currentUserId, member);
  const isBusy = busyUserId === member.userId;

  return (
    <div
      className="bs-sheet-backdrop"
      role="presentation"
      onClick={(event) => {
        if (event.target === event.currentTarget) onClose();
      }}
    >
      <aside
        className="bs-sheet"
        role="dialog"
        aria-modal="true"
        aria-label={`Chi tiết tài khoản ${member.fullName}`}
      >
        <header className="bs-sheet-head">
          <div className="bs-sheet-profile">
            <span className={`bs-avatar bs-avatar-lg ${tone.avatar}`}>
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
              <h2>{member.fullName}</h2>
              <div className="bs-sheet-badges">
                <span className={tone.badge}>{roleLabel(member.role)}</span>
                <span className={accountBadgeClass(member.accountStatus)}>
                  {accountStatusLabel(member.accountStatus)}
                </span>
              </div>
            </div>
          </div>

          <button
            type="button"
            className="branch-icon-button"
            aria-label="Đóng chi tiết tài khoản"
            onClick={onClose}
          >
            <X size={20} aria-hidden="true" />
          </button>
        </header>

        <div className="bs-sheet-body">
          {detailError && (
            <div className="bs-error-box" role="alert">
              <span>{detailError}</span>
            </div>
          )}

          {loading && (
            <div className="branch-skeleton bs-skel-row" role="status" aria-label="Đang đồng bộ chi tiết nhân sự" />
          )}

          <section className="bs-sheet-section" aria-label="Thông tin tài khoản">
            <h3>Thông tin tài khoản</h3>
            <dl className="bs-info-grid">
              <div className="bs-info-card">
                <dt>Tên đăng nhập</dt>
                <dd>{displayUsername(member)}</dd>
              </div>
              <div className="bs-info-card">
                <dt>Email</dt>
                <dd>{member.email}</dd>
              </div>
              <div className="bs-info-card">
                <dt>Điện thoại</dt>
                <dd>{member.phone || "—"}</dd>
              </div>
              <div className="bs-info-card">
                <dt>Mã người dùng</dt>
                <dd className="bs-mono">{member.userId}</dd>
              </div>
              <div className="bs-info-card">
                <dt>Ngày tạo</dt>
                <dd>{formatDateTime(member.createdAt)}</dd>
              </div>
              <div className="bs-info-card">
                <dt>Trạng thái khởi tạo mật khẩu</dt>
                <dd>{member.isFirstLogin ? "Chờ đổi mật khẩu lần đầu" : "Đã hoàn tất đăng nhập"}</dd>
              </div>
            </dl>
          </section>

          <section className="bs-sheet-section" aria-label="Thông tin phân công chi nhánh">
            <h3>Phân công chi nhánh</h3>
            <dl className="bs-info-grid">
              <div className="bs-info-card">
                <dt>Chi nhánh</dt>
                <dd>{branchName}</dd>
              </div>
              <div className="bs-info-card">
                <dt>Vai trò tại chi nhánh</dt>
                <dd>{roleLabel(member.role)} ({member.role})</dd>
              </div>
              <div className="bs-info-card">
                <dt>Trạng thái phân công</dt>
                <dd>{assignmentStatusLabel(member.assignmentStatus)}</dd>
              </div>
              <div className="bs-info-card">
                <dt>Ngày phân công</dt>
                <dd>{formatDateTime(member.assignedAt)}</dd>
              </div>
              {member.removedAt && (
                <div className="bs-info-card">
                  <dt>Ngày gỡ phân công</dt>
                  <dd>{formatDateTime(member.removedAt)}</dd>
                </div>
              )}
            </dl>
          </section>
        </div>

        {(allowToggle || allowEdit || allowRemove) && (
          <footer className="bs-sheet-foot">
            {allowToggle && (
              <>
                <div className="bs-sheet-foot-row">
                  <BranchStaffSwitch
                    checked={member.accountStatus === "ACTIVE"}
                    accountStatus={member.accountStatus}
                    busy={isBusy}
                    disabled={!allowToggle}
                    label={`Trạng thái ${member.fullName}`}
                    onToggle={() => {
                      if (member.accountStatus === "ACTIVE") onRequestLock(member);
                      else onRequestUnlock(member);
                    }}
                  />
                  {allowEdit && (
                    <button
                      type="button"
                      className="button button-small"
                      disabled={isBusy}
                      onClick={() => onEdit(member)}
                    >
                      <Pencil size={14} aria-hidden="true" /> Chỉnh sửa
                    </button>
                  )}
                </div>

                {member.accountStatus === "ACTIVE" ? (
                  <button
                    type="button"
                    className="button bd-danger-button bs-sheet-full-btn"
                    disabled={isBusy}
                    onClick={() => onRequestLock(member)}
                  >
                    <Lock size={15} aria-hidden="true" /> Tạm khóa tài khoản
                  </button>
                ) : (
                  <button
                    type="button"
                    className="button primary bs-sheet-full-btn"
                    disabled={isBusy}
                    onClick={() => onRequestUnlock(member)}
                  >
                    <Unlock size={15} aria-hidden="true" /> Kích hoạt lại
                  </button>
                )}
              </>
            )}

            {!allowToggle && allowEdit && (
              <button
                type="button"
                className="button bs-sheet-full-btn"
                disabled={isBusy}
                onClick={() => onEdit(member)}
              >
                <Pencil size={15} aria-hidden="true" /> Chỉnh sửa thông tin
              </button>
            )}

            {allowRemove && (
              <button
                type="button"
                className="button bs-sheet-full-btn"
                disabled={isBusy}
                onClick={() => onRequestRemove(member)}
              >
                <UserMinus size={15} aria-hidden="true" /> Gỡ phân công khỏi chi nhánh
              </button>
            )}
          </footer>
        )}
      </aside>
    </div>
  );
}
