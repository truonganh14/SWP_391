import type { BranchStaffStats } from "../../types/branchStaff";

interface Props {
  stats: BranchStaffStats;
}

export default function BranchStaffStatsBar({ stats }: Props) {
  return (
    <div className="bs-summary-chips" aria-label="Thống kê nhân sự chi nhánh">
      <span className="bs-summary-chip">
        <span>Quản lý</span>
        <strong>{stats.managerCount}</strong>
      </span>
      <span className="bs-summary-chip">
        <span>Nhân viên POS</span>
        <strong>{stats.staffActive}/{stats.staffTotal}</strong>
      </span>
      <span className="bs-summary-chip">
        <span>Màn hình KDS</span>
        <strong>{stats.kdsActive}/{stats.kdsTotal}</strong>
      </span>
    </div>
  );
}
