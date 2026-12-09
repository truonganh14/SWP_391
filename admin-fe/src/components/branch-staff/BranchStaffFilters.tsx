import { Search, X } from "lucide-react";
import type {
  StaffAccountStatusFilter,
  StaffAssignmentFilter,
  StaffRoleFilter,
} from "../../types/branchStaff";

interface Props {
  searchInput: string;
  roleFilter: StaffRoleFilter;
  statusFilter: StaffAccountStatusFilter;
  assignmentFilter: StaffAssignmentFilter;
  onSearchChange: (value: string) => void;
  onRoleFilterChange: (next: StaffRoleFilter) => void;
  onStatusFilterChange: (next: StaffAccountStatusFilter) => void;
  onAssignmentFilterChange: (next: StaffAssignmentFilter) => void;
}

const roleOptions: readonly [StaffRoleFilter, string][] = [
  ["ALL", "Mọi vai trò"],
  ["STAFF", "Staff"],
  ["KDS", "KDS"],
];

const statusOptions: readonly [StaffAccountStatusFilter, string][] = [
  ["ALL", "Tất cả"],
  ["ACTIVE", "Hoạt động"],
  ["INACTIVE", "Tạm khóa"],
];

const assignmentOptions: readonly [StaffAssignmentFilter, string][] = [
  ["ACTIVE", "Đang phân công"],
  ["REMOVED", "Đã gỡ phân công"],
];

export default function BranchStaffFilters({
  searchInput,
  roleFilter,
  statusFilter,
  assignmentFilter,
  onSearchChange,
  onRoleFilterChange,
  onStatusFilterChange,
  onAssignmentFilterChange,
}: Props) {
  return (
    <section className="surface bs-filter-bar" aria-label="Tìm kiếm và bộ lọc nhân sự">
      <div className="bs-filter-row">
        <div className="branch-search bs-search-box" role="search">
          <Search size={18} aria-hidden="true" />
          <input
            type="search"
            aria-label="Tìm kiếm nhân sự"
            placeholder="Tìm theo tên, email, SĐT..."
            value={searchInput}
            onChange={(event) => onSearchChange(event.target.value)}
          />
          {searchInput && (
            <button
              type="button"
              className="branch-icon-button"
              aria-label="Xóa từ khóa tìm kiếm"
              onClick={() => onSearchChange("")}
            >
              <X size={16} aria-hidden="true" />
            </button>
          )}
        </div>

        <div className="bs-filter-groups">
          <div className="bs-pill-group" role="group" aria-label="Lọc theo vai trò">
            {roleOptions.map(([value, label]) => (
              <button
                key={value}
                type="button"
                aria-pressed={roleFilter === value}
                onClick={() => onRoleFilterChange(value)}
              >
                {label}
              </button>
            ))}
          </div>

          <div className="bs-pill-group" role="group" aria-label="Lọc theo trạng thái tài khoản">
            {statusOptions.map(([value, label]) => (
              <button
                key={value}
                type="button"
                aria-pressed={statusFilter === value}
                onClick={() => onStatusFilterChange(value)}
              >
                {label}
              </button>
            ))}
          </div>

          <div className="bs-pill-group" role="group" aria-label="Lọc theo trạng thái phân công">
            {assignmentOptions.map(([value, label]) => (
              <button
                key={value}
                type="button"
                aria-pressed={assignmentFilter === value}
                onClick={() => onAssignmentFilterChange(value)}
              >
                {label}
              </button>
            ))}
          </div>
        </div>
      </div>
    </section>
  );
}
