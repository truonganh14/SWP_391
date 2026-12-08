import { Monitor, Plus, UserPlus } from "lucide-react";
import type { AdminProfile } from "../../auth";
import type {
  BranchStaffMember,
  BranchStaffPagination,
  StaffAssignmentFilter,
} from "../../types/branchStaff";
import BranchKdsCard from "./BranchKdsCard";
import { KdsGridSkeleton } from "./BranchStaffSkeleton";
import TablePagination from "./TablePagination";

interface Props {
  items?: BranchStaffMember[];
  pagination?: BranchStaffPagination;
  loading: boolean;
  error: string;
  hasActiveFilters: boolean;
  assignmentFilter: StaffAssignmentFilter;
  canCreate: boolean;
  actorRole: AdminProfile["role"];
  currentUserId?: string;
  busyUserId?: string;
  formatDate: (iso: string | null) => string;
  onRetry: () => void;
  onAddKds: () => void;
  onAssignExistingKds: () => void;
  onViewDetail: (member: BranchStaffMember) => void;
  onEdit: (member: BranchStaffMember) => void;
  onRequestLock: (member: BranchStaffMember) => void;
  onRequestUnlock: (member: BranchStaffMember) => void;
  onRequestRemove: (member: BranchStaffMember) => void;
  onRequestReassign?: (member: BranchStaffMember) => void;
  onPageChange: (page: number) => void;
  onLimitChange: (limit: number) => void;
}

export default function BranchKdsSection({
  items,
  pagination,
  loading,
  error,
  hasActiveFilters,
  assignmentFilter,
  canCreate,
  actorRole,
  currentUserId,
  busyUserId,
  formatDate,
  onRetry,
  onAddKds,
  onAssignExistingKds,
  onViewDetail,
  onEdit,
  onRequestLock,
  onRequestUnlock,
  onRequestRemove,
  onRequestReassign,
  onPageChange,
  onLimitChange,
}: Props) {
  return (
    <section className="surface bs-card" aria-labelledby="bs-kds-heading">
      <div className="bs-card-head">
        <div className="bs-card-title-wrap">
          <span className="bs-stat-icon bs-tone-violet" aria-hidden="true">
            <Monitor size={20} />
          </span>
          <div>
            <h3 id="bs-kds-heading">Màn hình KDS</h3>
            <p>Màn hình bếp nhận và hiển thị order theo thời gian thực.</p>
          </div>
        </div>

        {canCreate && (
          <div className="bs-card-actions">
            <button type="button" className="button" onClick={onAssignExistingKds}>
              <UserPlus size={16} aria-hidden="true" /> Gán KDS có sẵn
            </button>
            <button type="button" className="button primary" onClick={onAddKds}>
              <Plus size={16} aria-hidden="true" /> Thêm màn hình KDS
            </button>
          </div>
        )}
      </div>

      {error ? (
        <div className="bs-error-box" role="alert">
          <span>Không thể tải danh sách nhân sự. {error}</span>
          <button type="button" className="button button-small" onClick={onRetry}>
            Thử lại
          </button>
        </div>
      ) : loading && !items ? (
        <KdsGridSkeleton />
      ) : items && items.length > 0 ? (
        <>
          <ul className="bs-kds-grid" aria-label="Danh sách màn hình KDS">
            {items.map((member, index) => (
              <BranchKdsCard
                key={member.userId}
                member={member}
                index={index}
                actorRole={actorRole}
                currentUserId={currentUserId}
                busy={busyUserId === member.userId}
                formatDate={formatDate}
                onViewDetail={onViewDetail}
                onEdit={onEdit}
                onRequestLock={onRequestLock}
                onRequestUnlock={onRequestUnlock}
                onRequestRemove={onRequestRemove}
                onRequestReassign={onRequestReassign}
              />
            ))}
          </ul>

          {pagination && pagination.total > 0 && (
            <TablePagination
              pagination={pagination}
              itemLabel="màn hình KDS"
              loading={loading}
              onPageChange={onPageChange}
              onLimitChange={onLimitChange}
            />
          )}
        </>
      ) : (
        <div className="bs-empty">
          <p>
            {assignmentFilter === "REMOVED"
              ? "Không có màn hình KDS nào đã gỡ phân công."
              : hasActiveFilters
                ? "Không tìm thấy nhân viên phù hợp."
                : "Chưa có màn hình KDS."}
          </p>
          {!hasActiveFilters && assignmentFilter === "ACTIVE" && canCreate && (
            <button type="button" className="button primary" onClick={onAddKds}>
              <Plus size={16} aria-hidden="true" /> Thêm màn hình KDS
            </button>
          )}
        </div>
      )}
    </section>
  );
}
