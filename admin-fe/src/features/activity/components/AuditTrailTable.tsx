import { AlertTriangle, History, RefreshCw, SearchX } from "lucide-react";
import {
  formatAuditTimestamp,
  formatIpAddress,
  getCategoryMeta,
  getRoleMeta,
} from "../activityService";
import type { AuditLogItem } from "../types";

interface Props {
  items: AuditLogItem[];
  loading: boolean;
  errorMessage?: string;
  hasActiveFilters: boolean;
  backendAvailable: boolean;
  detailSupported: boolean;
  timezone?: string | null;
  onRetry?: () => void;
  onSelectItem: (item: AuditLogItem) => void;
}

const SKELETON_ROWS = [0, 1, 2, 3, 4] as const;

export default function AuditTrailTable({
  items,
  loading,
  errorMessage,
  hasActiveFilters,
  backendAvailable,
  detailSupported,
  timezone,
  onRetry,
  onSelectItem,
}: Props) {
  if (errorMessage) {
    return (
      <div className="act-state-box act-state-error" role="alert">
        <span className="act-state-icon">
          <AlertTriangle size={20} aria-hidden="true" />
        </span>
        <h3>Không thể tải lịch sử hoạt động.</h3>
        <p>{errorMessage}</p>
        {onRetry && (
          <button type="button" className="button primary" onClick={onRetry}>
            <RefreshCw size={15} aria-hidden="true" /> Thử lại
          </button>
        )}
      </div>
    );
  }

  if (!loading && items.length === 0) {
    const isFilterEmpty = backendAvailable && hasActiveFilters;
    return (
      <div className="act-state-box" role="status">
        <span className="act-state-icon">
          {isFilterEmpty ? (
            <SearchX size={20} aria-hidden="true" />
          ) : (
            <History size={20} aria-hidden="true" />
          )}
        </span>
        <h3>
          {isFilterEmpty
            ? "Không có bản ghi phù hợp bộ lọc."
            : "Chưa có bản ghi hoạt động từ backend."}
        </h3>
        <p>
          {isFilterEmpty
            ? "Thử thay đổi từ khóa tìm kiếm, danh mục, vai trò hoặc khoảng thời gian."
            : "Dữ liệu Audit Trail chỉ hiển thị bản ghi thật do máy chủ ghi nhận (chế độ chỉ đọc)."}
        </p>
      </div>
    );
  }

  return (
    <>
      <div className="act-table-wrap">
        <table className="act-table" aria-label="Bảng lịch sử hoạt động Audit Trail">
          <thead>
            <tr>
              <th scope="col">Thời gian</th>
              <th scope="col">Tài khoản</th>
              <th scope="col">Danh mục</th>
              <th scope="col">Mô tả hành động</th>
              <th scope="col">Địa chỉ IP</th>
            </tr>
          </thead>
          <tbody>
            {loading
              ? SKELETON_ROWS.map((row) => (
                  <tr key={row} aria-hidden="true">
                    <td>
                      <span className="act-skeleton-line" style={{ width: "132px" }} />
                    </td>
                    <td>
                      <span className="act-skeleton-line" style={{ width: "150px" }} />
                    </td>
                    <td>
                      <span className="act-skeleton-line" style={{ width: "96px" }} />
                    </td>
                    <td>
                      <span className="act-skeleton-line" style={{ width: "85%" }} />
                    </td>
                    <td>
                      <span className="act-skeleton-line" style={{ width: "102px" }} />
                    </td>
                  </tr>
                ))
              : items.map((item) => {
                  const roleMeta = getRoleMeta(item.actorRole);
                  const categoryMeta = getCategoryMeta(item.category);
                  const clickable = detailSupported;
                  return (
                    <tr
                      key={item.id}
                      className={clickable ? "act-row-clickable" : undefined}
                      tabIndex={clickable ? 0 : undefined}
                      onClick={clickable ? () => onSelectItem(item) : undefined}
                      onKeyDown={
                        clickable
                          ? (event) => {
                              if (event.key === "Enter" || event.key === " ") {
                                event.preventDefault();
                                onSelectItem(item);
                              }
                            }
                          : undefined
                      }
                    >
                      <td className="act-mono">
                        {formatAuditTimestamp(item.timestamp, timezone)}
                      </td>
                      <td>
                        <div className="act-actor-cell">
                          <span className="act-actor-name">{item.actorName}</span>
                          {item.actorEmail && item.actorEmail !== item.actorName && (
                            <span className="act-actor-email">{item.actorEmail}</span>
                          )}
                          <span className={`act-badge ${roleMeta.badgeClass}`}>
                            {roleMeta.label}
                          </span>
                          {item.isDemo && <span className="act-badge act-demo-badge">Demo</span>}
                        </div>
                      </td>
                      <td>
                        <span className={`act-badge ${categoryMeta.toneClass}`}>
                          {categoryMeta.label}
                        </span>
                      </td>
                      <td className="act-desc-cell">
                        <span>{item.description || item.action || "—"}</span>
                        {item.targetLabel && (
                          <span className="act-desc-target">
                            Đối tượng: {item.targetLabel}
                          </span>
                        )}
                      </td>
                      <td className="act-mono">{formatIpAddress(item.ipAddress)}</td>
                    </tr>
                  );
                })}
          </tbody>
        </table>
      </div>

      <div className="act-mobile-list" aria-label="Danh sách lịch sử hoạt động">
        {loading
          ? SKELETON_ROWS.slice(0, 3).map((row) => (
              <div key={row} className="act-mobile-card" aria-hidden="true">
                <span className="act-skeleton-line" style={{ width: "55%" }} />
                <span className="act-skeleton-line" style={{ width: "90%" }} />
                <span className="act-skeleton-line" style={{ width: "45%" }} />
              </div>
            ))
          : items.map((item) => {
              const roleMeta = getRoleMeta(item.actorRole);
              const categoryMeta = getCategoryMeta(item.category);
              const content = (
                <>
                  <div className="act-mobile-top">
                    <span className={`act-badge ${categoryMeta.toneClass}`}>
                      {categoryMeta.label}
                    </span>
                    <span className="act-mono">
                      {formatAuditTimestamp(item.timestamp, timezone)}
                    </span>
                  </div>
                  <div className="act-desc-cell">
                    <span>{item.description || item.action || "—"}</span>
                    {item.targetLabel && (
                      <span className="act-desc-target">
                        Đối tượng: {item.targetLabel}
                      </span>
                    )}
                  </div>
                  <div className="act-mobile-meta">
                    <div className="act-actor-cell">
                      <span className="act-actor-name">{item.actorName}</span>
                      <span className={`act-badge ${roleMeta.badgeClass}`}>
                        {roleMeta.label}
                      </span>
                      {item.isDemo && <span className="act-badge act-demo-badge">Demo</span>}
                    </div>
                    <span className="act-mono">{formatIpAddress(item.ipAddress)}</span>
                  </div>
                </>
              );

              return detailSupported ? (
                <button
                  key={item.id}
                  type="button"
                  className="act-mobile-card act-mobile-card-clickable"
                  onClick={() => onSelectItem(item)}
                >
                  {content}
                </button>
              ) : (
                <article key={item.id} className="act-mobile-card">
                  {content}
                </article>
              );
            })}
      </div>
    </>
  );
}
