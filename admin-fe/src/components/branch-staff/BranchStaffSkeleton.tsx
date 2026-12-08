export function StatsSkeleton() {
  return (
    <div className="bs-stats-grid" role="status" aria-label="Đang tải thống kê nhân sự">
      {[0, 1, 2, 3].map((item) => (
        <div key={item} className="surface branch-skeleton bs-skel-stat" aria-hidden="true" />
      ))}
    </div>
  );
}

export function ManagerCardSkeleton() {
  return (
    <div
      className="surface branch-skeleton bd-skeleton-header"
      role="status"
      aria-label="Đang tải quản lý chi nhánh"
      style={{ minHeight: "108px" }}
    />
  );
}

export function StaffTableSkeleton() {
  return (
    <div className="bs-form-grid" role="status" aria-label="Đang tải danh sách nhân viên">
      {[0, 1, 2, 3].map((item) => (
        <div key={item} className="branch-skeleton bs-skel-row" aria-hidden="true" />
      ))}
    </div>
  );
}

export function KdsGridSkeleton() {
  return (
    <div className="bs-kds-grid" role="status" aria-label="Đang tải màn hình KDS">
      {[0, 1].map((item) => (
        <div key={item} className="branch-skeleton bs-skel-kds" aria-hidden="true" />
      ))}
    </div>
  );
}
