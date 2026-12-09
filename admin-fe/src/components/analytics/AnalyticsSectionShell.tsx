import { AlertTriangle, Clock, RefreshCw } from "lucide-react";
import type { ReactNode } from "react";
import type { SectionStatus } from "../../analytics";

interface Props {
  title: string;
  subtitle?: string;
  icon?: ReactNode;
  badge?: ReactNode;
  status: SectionStatus;
  errorMessage?: string;
  emptyTitle?: string;
  emptyMessage?: string;
  pendingTitle?: string;
  pendingMessage?: string;
  onRetry?: () => void;
  children?: ReactNode;
}

export default function AnalyticsSectionShell({
  title,
  subtitle,
  icon,
  badge,
  status,
  errorMessage,
  emptyTitle = "Chưa có dữ liệu trong khoảng thời gian đã chọn",
  emptyMessage = "Thử thay đổi khoảng ngày hoặc phạm vi chi nhánh để kiểm tra lại.",
  pendingTitle = "Chờ API báo cáo từ Backend (WF4 / WF5)",
  pendingMessage = "Backend hiện chưa cung cấp endpoint cho chỉ số này. Giao diện không hiển thị số liệu giả.",
  onRetry,
  children,
}: Props) {
  return (
    <section className="an-card" aria-label={title}>
      <div className="an-section-head">
        <div className="an-section-title">
          <h3>
            {icon}
            <span>{title}</span>
          </h3>
          {subtitle && <p>{subtitle}</p>}
        </div>
        {badge}
      </div>

      {status === "loading" && (
        <div className="an-skeleton-stack" role="status" aria-label={`Đang tải ${title}`}>
          <div className="an-skeleton" style={{ width: "45%" }} />
          <div className="an-skeleton an-skeleton-lg" />
        </div>
      )}

      {status === "error" && (
        <div className="an-state-box an-state-error" role="alert">
          <strong>
            <AlertTriangle size={15} aria-hidden="true" /> Không thể tải dữ liệu
          </strong>
          <span>{errorMessage || "Đã xảy ra lỗi khi tải dữ liệu từ máy chủ."}</span>
          {onRetry && (
            <button type="button" className="an-btn" onClick={onRetry}>
              <RefreshCw size={14} aria-hidden="true" /> Thử lại
            </button>
          )}
        </div>
      )}

      {status === "pending_backend" && (
        <div className="an-state-box" role="status">
          <strong>
            <Clock size={15} aria-hidden="true" /> {pendingTitle}
          </strong>
          <span>{pendingMessage}</span>
        </div>
      )}

      {status === "empty" && (
        <div className="an-state-box" role="status">
          <strong>{emptyTitle}</strong>
          <span>{emptyMessage}</span>
        </div>
      )}

      {status === "ready" && children}
    </section>
  );
}
