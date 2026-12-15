import { Lock, Shield, X } from "lucide-react";
import { useEffect, useRef } from "react";
import {
  formatAuditTimestamp,
  formatChangeValue,
  formatIpAddress,
  getCategoryMeta,
  getRoleMeta,
} from "../activityService";
import type { AuditLogChange, AuditLogItem } from "../types";

interface Props {
  item: AuditLogItem;
  timezone?: string | null;
  loadingDetail?: boolean;
  onClose: () => void;
}

function buildCombinedChanges(item: AuditLogItem): AuditLogChange[] {
  if (item.changes && item.changes.length > 0) return item.changes;
  if (!item.before && !item.after) return [];
  const keys = new Set<string>([
    ...Object.keys(item.before ?? {}),
    ...Object.keys(item.after ?? {}),
  ]);
  return Array.from(keys).map((field) => ({
    field,
    before: item.before?.[field],
    after: item.after?.[field],
  }));
}

export default function AuditLogDetailSheet({
  item,
  timezone,
  loadingDetail = false,
  onClose,
}: Props) {
  const closeButtonRef = useRef<HTMLButtonElement>(null);

  useEffect(() => {
    const previouslyFocused =
      document.activeElement instanceof HTMLElement ? document.activeElement : null;
    closeButtonRef.current?.focus();

    const handleKeyDown = (event: KeyboardEvent) => {
      if (event.key === "Escape") onClose();
    };
    window.addEventListener("keydown", handleKeyDown);
    return () => {
      window.removeEventListener("keydown", handleKeyDown);
      if (previouslyFocused && previouslyFocused.isConnected) {
        previouslyFocused.focus();
      }
    };
  }, [onClose]);

  const roleMeta = getRoleMeta(item.actorRole);
  const categoryMeta = getCategoryMeta(item.category);
  const diffRows = buildCombinedChanges(item);
  const targetDisplay = [item.targetType, item.targetLabel ?? item.targetId]
    .filter(Boolean)
    .join(" · ");

  return (
    <div
      className="act-sheet-backdrop"
      role="presentation"
      onClick={(event) => {
        if (event.target === event.currentTarget) onClose();
      }}
    >
      <aside
        className="act-sheet"
        role="dialog"
        aria-modal="true"
        aria-labelledby="act-detail-title"
      >
        <header className="act-sheet-head">
          <div>
            <h3 id="act-detail-title">Chi tiết bản ghi Audit Trail</h3>
            <p>Chỉ đọc · Không thể chỉnh sửa hoặc xóa nhật ký</p>
          </div>
          <button
            ref={closeButtonRef}
            type="button"
            className="act-sheet-close"
            aria-label="Đóng chi tiết bản ghi"
            onClick={onClose}
          >
            <X size={18} aria-hidden="true" />
          </button>
        </header>

        <div className="act-sheet-body">
          <dl className="act-detail-grid">
            <div className="act-detail-item">
              <dt>Người thực hiện</dt>
              <dd>
                <div>{item.actorName}</div>
                {item.actorEmail && item.actorEmail !== item.actorName && (
                  <div className="act-actor-email">{item.actorEmail}</div>
                )}
              </dd>
            </div>

            <div className="act-detail-item">
              <dt>Vai trò</dt>
              <dd>
                <span className={`act-badge ${roleMeta.badgeClass}`}>{roleMeta.label}</span>
                {item.isDemo && <span className="act-badge act-demo-badge">Dữ liệu demo</span>}
              </dd>
            </div>

            <div className="act-detail-item">
              <dt>Danh mục</dt>
              <dd>
                <span className={`act-badge ${categoryMeta.toneClass}`}>
                  {categoryMeta.label}
                </span>
              </dd>
            </div>

            <div className="act-detail-item">
              <dt>Thời gian</dt>
              <dd className="act-mono">{formatAuditTimestamp(item.timestamp, timezone)}</dd>
            </div>

            <div className="act-detail-item">
              <dt>Địa chỉ IP</dt>
              <dd className="act-mono">{formatIpAddress(item.ipAddress)}</dd>
            </div>

            <div className="act-detail-item">
              <dt>Đối tượng bị tác động</dt>
              <dd>{targetDisplay || "—"}</dd>
            </div>

            <div className="act-detail-item act-detail-item-full">
              <dt>Hành động &amp; Mô tả</dt>
              <dd>
                {item.action && (
                  <div className="act-mono" style={{ marginBottom: 4 }}>
                    {item.action}
                  </div>
                )}
                <div>{item.description || "—"}</div>
              </dd>
            </div>
          </dl>

          {loadingDetail && (
            <p className="act-actor-email" role="status">
              Đang tải chi tiết thay đổi từ máy chủ...
            </p>
          )}

          {diffRows.length > 0 && (
            <section className="act-diff-section" aria-label="Chi tiết thay đổi trước và sau">
              <h4>Chi tiết thay đổi (Trước / Sau)</h4>
              <table className="act-diff-table">
                <thead>
                  <tr>
                    <th scope="col">Trường</th>
                    <th scope="col">Trước</th>
                    <th scope="col">Sau</th>
                  </tr>
                </thead>
                <tbody>
                  {diffRows.map((row) => (
                    <tr key={row.field}>
                      <td className="act-mono">{row.field}</td>
                      <td className="act-diff-before">{formatChangeValue(row.before)}</td>
                      <td className="act-diff-after">{formatChangeValue(row.after)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </section>
          )}
        </div>

        <footer className="act-sheet-foot">
          <span className="act-shield-badge">
            <Shield size={13} aria-hidden="true" /> Audit Trail
          </span>
          <span style={{ display: "inline-flex", alignItems: "center", gap: 5 }}>
            <Lock size={13} aria-hidden="true" /> Bản ghi chỉ đọc
          </span>
        </footer>
      </aside>
    </div>
  );
}
