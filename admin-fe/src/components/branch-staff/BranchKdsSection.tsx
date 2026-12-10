import { AlertTriangle, LoaderCircle, Monitor, Plus } from "lucide-react";
import type { AdminProfile } from "../../auth";
import type {
  BranchStaffMember,
  BranchStaffPagination,
  StaffAssignmentFilter,
} from "../../types/branchStaff";
import BranchKdsCard from "./BranchKdsCard";
import TablePagination from "./TablePagination";

interface Props {
  items?: BranchStaffMember[];
  pagination?: BranchStaffPagination;
  loading: boolean;
  creating?: boolean;
  error: string;
  isNetworkError?: boolean;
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
  creating = false,
  error,
  isNetworkError = false,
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
  const hasItems = Boolean(items && items.length > 0);
  const preserveDataOnNetworkError = Boolean(error && isNetworkError && hasItems);
  const showErrorOnly = Boolean(error && !preserveDataOnNetworkError);

  return (
    <section className="bs-kds-section" aria-labelledby="bs-kds-heading">
      <div className="bs-card-head bs-kds-section-head">
        <div className="bs-section-heading">
          <h3 id="bs-kds-heading" className="bs-inline-title">
            <Monitor size={18} className="bs-title-icon-violet" aria-hidden="true" />
            <span>Màn hình KDS</span>
          </h3>
          <p>Màn hình bếp nhận và hiển thị order theo thời gian thực.</p>
        </div>

        <div className="bs-card-actions">
          {canCreate && (
            <button type="button" className="button bs-btn-assign-kds" onClick={onAssignExistingKds}>
              Gán có sẵn
            </button>
          )}
          <button
            type="button"
            className="button bs-btn-violet"
            disabled={!canCreate || creating}
            title={!canCreate ? "Bạn không có quyền thực hiện thao tác này." : undefined}
            onClick={onAddKds}
          >
            {creating ? (
              <LoaderCircle size={15} className="restaurant-spin" aria-hidden="true" />
            ) : (
              <Plus size={15} aria-hidden="true" />
            )}
            Thêm màn hình KDS
          </button>
        </div>
      </div>

      <div className="bs-card bs-kds-surface">
        {error && (
          <div className="bs-error-box bs-kds-error" role="alert">
            <div className="bs-error-content">
              <AlertTriangle size={18} aria-hidden="true" />
              <span>
                <strong>Không thể tải danh sách màn hình KDS.</strong>{" "}
                {error}
              </span>
            </div>
            <button type="button" className="button button-small" onClick={onRetry}>
              Thử lại
            </button>
          </div>
        )}

        {showErrorOnly ? null : loading && !hasItems ? (
          <div className="bs-kds-loading-inline" role="status" aria-live="polite">
            <LoaderCircle size={20} className="restaurant-spin bs-kds-loading-spinner" aria-hidden="true" />
            <span>Đang tải màn hình KDS...</span>
          </div>
        ) : hasItems && items ? (
          <>
            {loading && (
              <div className="bs-kds-refreshing" role="status" aria-live="polite">
                <LoaderCircle size={14} className="restaurant-spin" aria-hidden="true" />
                <span>Đang tải màn hình KDS...</span>
              </div>
            )}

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
          <div className="bs-empty-inline">
            {assignmentFilter === "REMOVED" ? (
              <p className="bs-empty-title">Không có màn hình KDS nào đã gỡ phân công.</p>
            ) : hasActiveFilters ? (
              <p className="bs-empty-title">Không tìm thấy màn hình KDS phù hợp.</p>
            ) : (
              <>
                <p className="bs-empty-title">Chưa có màn hình KDS.</p>
                <p className="bs-empty-desc">
                  Thêm tài khoản KDS để màn hình bếp có thể nhận order.
                </p>
                <button
                  type="button"
                  className="button bs-btn-violet"
                  disabled={!canCreate || creating}
                  title={!canCreate ? "Bạn không có quyền thực hiện thao tác này." : undefined}
                  onClick={onAddKds}
                >
                  <Plus size={15} aria-hidden="true" /> Thêm màn hình KDS
                </button>
              </>
            )}
          </div>
        )}
      </div>
    </section>
  );
}
