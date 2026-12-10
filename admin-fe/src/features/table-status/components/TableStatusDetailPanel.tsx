import {
  Check, Clock3, Copy, Info, LayoutGrid, QrCode, RotateCcw, UsersRound, X,
} from "lucide-react";
import { useEffect, useState } from "react";
import { tableStatusLabels } from "../api/tableStatus";
import type { TableStatusItem } from "../api/tableStatus";

const timeFormat = new Intl.DateTimeFormat("vi-VN", {
  hour: "2-digit",
  minute: "2-digit",
  day: "2-digit",
  month: "2-digit",
  timeZone: "Asia/Ho_Chi_Minh",
});

function formatDateTime(iso: string | null) {
  if (!iso) return "—";
  const parsed = new Date(iso);
  return Number.isFinite(parsed.getTime()) ? timeFormat.format(parsed) : "—";
}

function formatDuration(openedAt: string | null, nowMs: number) {
  if (!openedAt) return "—";
  const started = new Date(openedAt).getTime();
  if (!Number.isFinite(started)) return "—";
  const minutes = Math.max(0, Math.floor((nowMs - started) / 60_000));
  if (minutes < 60) return `${minutes} phút`;
  const hours = Math.floor(minutes / 60);
  const rem = minutes % 60;
  return rem ? `${hours} giờ ${rem} phút` : `${hours} giờ`;
}

interface Props {
  table?: TableStatusItem;
  branchName: string;
  branchActive: boolean;
  canViewQr: boolean;
  qrUrl?: string;
  canReleaseUnavailable: boolean;
  onClose: () => void;
  onOpenQr: (table: TableStatusItem) => void;
  onRequestRelease: (table: TableStatusItem) => void;
  onNotice?: (message: string) => void;
}

export default function TableStatusDetailPanel({
  table, branchName, branchActive, canViewQr, qrUrl, canReleaseUnavailable,
  onClose, onOpenQr, onRequestRelease, onNotice,
}: Props) {
  const [copied, setCopied] = useState(false);
  const [nowMs, setNowMs] = useState(() => Date.now());

  useEffect(() => {
    setCopied(false);
  }, [table?.tableId]);

  useEffect(() => {
    if (!table?.guestSessionOpen) return;
    setNowMs(Date.now());
    const timer = window.setInterval(() => setNowMs(Date.now()), 30_000);
    return () => window.clearInterval(timer);
  }, [table?.guestSessionOpen, table?.guestSessionOpenedAt]);

  async function copyQrLink() {
    if (!qrUrl || !navigator.clipboard) return;
    try {
      await navigator.clipboard.writeText(qrUrl);
      setCopied(true);
      onNotice?.("Đã sao chép đường link QR.");
      window.setTimeout(() => setCopied(false), 2500);
    } catch {
      // Clipboard may be blocked in non-secure contexts.
    }
  }

  if (!table) {
    return (
      <aside className="surface ts-detail-panel ts-detail-empty" aria-label="Chi tiết bàn">
        <span className="branch-symbol"><LayoutGrid size={22} aria-hidden="true" /></span>
        <h2>Chọn bàn để xem thông tin</h2>
        <p>Chọn bàn trên sơ đồ bên trái để xem chi tiết.</p>
      </aside>
    );
  }

  const tone = table.tableStatus.toLowerCase();
  const statusLabel = tableStatusLabels[table.tableStatus];

  return (
    <aside className="surface ts-detail-panel" aria-label={`Chi tiết ${table.tableName}`}>
      <header className="ts-detail-header">
        <div className="ts-detail-heading">
          <div className="ts-detail-title-row">
            <h2>{table.tableName}</h2>
            <span className={`ts-status-pill ts-pill-${tone}`}>{statusLabel}</span>
          </div>
          <p>{branchName} · {table.roomName ?? "Chưa rõ khu vực"}</p>
        </div>
        <button type="button" className="branch-icon-button" aria-label="Đóng chi tiết bàn" onClick={onClose}>
          <X size={18} aria-hidden="true" />
        </button>
      </header>

      <div className="ts-detail-body">
        <section className="ts-detail-section" aria-labelledby="ts-info-heading">
          <h3 id="ts-info-heading">Thông tin bàn</h3>
          <dl className="ts-dl">
            <div><dt>Khu vực</dt><dd>{table.roomName ?? "—"}</dd></div>
            <div><dt>Sức chứa</dt><dd>{table.capacity == null ? "Chưa rõ" : `${table.capacity} người`}</dd></div>
            <div><dt>Trạng thái hiệu lực</dt><dd>{statusLabel}</dd></div>
            <div><dt>Hoạt động</dt><dd>{table.isActive && table.roomActive && branchActive ? "Đang hoạt động" : "Đang tắt / ẩn"}</dd></div>
            <div><dt>Cờ khả dụng</dt><dd>{table.isAvailable ? "Sẵn sàng" : "Đang giữ"}</dd></div>
            <div><dt>Đồng bộ</dt><dd>v{table.version} · {formatDateTime(table.updatedAt)}</dd></div>
          </dl>
        </section>

        <section className="ts-detail-section" aria-labelledby="ts-session-heading">
          <h3 id="ts-session-heading"><UsersRound size={16} aria-hidden="true" /> Phiên khách (GuestSession)</h3>
          {table.guestSessionOpen ? (
            <>
              <dl className="ts-dl">
                <div><dt>Trạng thái phiên</dt><dd>Đang mở</dd></div>
                <div><dt>Mã phiên</dt><dd className="ts-mono">{table.guestSessionId ?? "—"}</dd></div>
                <div><dt>Bắt đầu lúc</dt><dd>{formatDateTime(table.guestSessionOpenedAt)}</dd></div>
                <div><dt>Thời lượng</dt><dd><Clock3 size={13} aria-hidden="true" /> {formatDuration(table.guestSessionOpenedAt, nowMs)}</dd></div>
                <div><dt>Độ ưu tiên</dt><dd>{table.priority}</dd></div>
                <div><dt>Số khách</dt><dd>Chưa có trong DTO</dd></div>
              </dl>
              <p className="ts-note">
                <Info size={15} aria-hidden="true" />
                <span>
                  Bàn đang có phiên khách mở. Không cho phép đánh dấu trống trực tiếp tại sơ đồ cho đến khi
                  phiên được đóng hợp lệ sau thanh toán (WF2-23).
                </span>
              </p>
            </>
          ) : (
            <p className="ts-muted">Bàn hiện không có phiên khách đang mở.</p>
          )}
        </section>

        <section className="ts-detail-section" aria-labelledby="ts-order-boundary-heading">
          <h3 id="ts-order-boundary-heading">Đơn hàng &amp; Thanh toán (WF4 / WF5)</h3>
          <p className="ts-note">
            <Info size={15} aria-hidden="true" />
            <span>
              Danh sách món đã gọi, tạo đơn mới, in hóa đơn và thanh toán thuộc phạm vi nghiệp vụ WF4 và WF5.
              Khu vực này sẽ hiển thị tóm tắt đơn hàng khi API WF4/WF5 sẵn sàng trên nhánh chung.
            </span>
          </p>
        </section>
      </div>

      <footer className="ts-detail-footer">
        {canViewQr && (
          <button type="button" className="button primary" onClick={() => onOpenQr(table)}>
            <QrCode size={16} aria-hidden="true" /> Xem QR gọi món
          </button>
        )}
        {canViewQr && qrUrl && (
          <button type="button" className="button" onClick={() => void copyQrLink()}>
            {copied ? <Check size={16} aria-hidden="true" /> : <Copy size={16} aria-hidden="true" />}
            {copied ? "Đã sao chép link" : "Sao chép link QR"}
          </button>
        )}
        {canReleaseUnavailable && table.tableStatus === "UNAVAILABLE" && !table.guestSessionOpen && (
          <button type="button" className="button" onClick={() => onRequestRelease(table)}>
            <RotateCcw size={16} aria-hidden="true" /> Đánh dấu trống
          </button>
        )}
      </footer>
    </aside>
  );
}
