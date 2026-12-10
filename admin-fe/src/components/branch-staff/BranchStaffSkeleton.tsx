export function ManagerCardSkeleton() {
  return (
    <div
      className="bs-card bs-card-compact branch-skeleton bs-skel-manager"
      role="status"
      aria-label="Đang tải quản lý chi nhánh"
    />
  );
}

export function StaffTableSkeleton() {
  return (
    <div className="bs-form-grid" role="status" aria-label="Đang tải danh sách nhân viên">
      {[0, 1, 2].map((item) => (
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
