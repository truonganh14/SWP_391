import { Clock, LayoutGrid } from "lucide-react";
import type {
  HistoricalTableOperations, LiveTableOperationsSummary, SectionStatus,
} from "../analytics";
import AnalyticsSectionShell from "./AnalyticsSectionShell";

interface Props {
  liveStatus: SectionStatus;
  liveData?: LiveTableOperationsSummary | null;
  liveError?: string;
  partialFailedBranchesCount?: number;
  onRetryLive?: () => void;
  historicalData?: HistoricalTableOperations | null;
}

export default function ReportOperationsCard({
  liveStatus,
  liveData,
  liveError,
  partialFailedBranchesCount = 0,
  onRetryLive,
  historicalData,
}: Props) {
  const total = liveData?.totalTables ?? 0;
  const pct = (value: number) => (total > 0 ? `${(value / total) * 100}%` : "0%");

  return (
    <AnalyticsSectionShell
      title="Vận hành bàn"
      subtitle="Trạng thái bàn realtime (WF2) & hiệu suất lượt phục vụ theo kỳ (WF4)"
      icon={<LayoutGrid size={17} aria-hidden="true" />}
      badge={
        liveStatus === "ready"
          ? <span className="an-badge an-badge-live">Realtime WF2</span>
          : undefined
      }
      status={liveStatus}
      errorMessage={liveError}
      emptyTitle="Chưa có bàn nào trong phạm vi đã chọn"
      emptyMessage="Tạo phòng và bàn tại mục Quản lý phòng/bàn để theo dõi vận hành."
      onRetry={onRetryLive}
    >
      {liveData && (
        <>
          {partialFailedBranchesCount > 0 && (
            <p className="an-range-error" role="status" style={{ marginBottom: 12 }}>
              Không thể tải snapshot trạng thái bàn của {partialFailedBranchesCount} chi nhánh. Số liệu bên dưới chỉ tính các chi nhánh tải thành công.
            </p>
          )}

          <div className="an-ops-grid">
            <div className="an-ops-tile">
              <span>Tổng số bàn</span>
              <strong>{liveData.totalTables.toLocaleString("vi-VN")}</strong>
              <small>Dữ liệu thật WF2</small>
            </div>
            <div className="an-ops-tile">
              <span>Tổng chỗ ngồi</span>
              <strong>{liveData.totalSeats != null ? liveData.totalSeats.toLocaleString("vi-VN") : "—"}</strong>
              <small>
                {liveData.hasCompleteSeatData
                  ? "Đủ dữ liệu sức chứa"
                  : "Thiếu sức chứa ở một số bàn"}
              </small>
            </div>
            <div className="an-ops-tile">
              <span>Bàn đang sử dụng</span>
              <strong>{liveData.occupiedTables.toLocaleString("vi-VN")}</strong>
              <small>
                {liveData.occupancyRate != null
                  ? `Công suất ${liveData.occupancyRate}%`
                  : "Chưa có bàn mở phục vụ"}
              </small>
            </div>
            <div className="an-ops-tile">
              <span>Lượt phục vụ</span>
              <strong>{historicalData ? historicalData.servedSessions.toLocaleString("vi-VN") : "—"}</strong>
              <small>{historicalData ? "Trong kỳ báo cáo" : "Chưa có dữ liệu kỳ"}</small>
            </div>
            <div className="an-ops-tile">
              <span>Vòng quay bàn</span>
              <strong>{historicalData ? `${historicalData.tableTurnover.toFixed(1)} lượt/bàn` : "—"}</strong>
              <small>{historicalData ? "Trung bình kỳ" : "Chưa có dữ liệu kỳ"}</small>
            </div>
            <div className="an-ops-tile">
              <span>Thời lượng trung bình</span>
              <strong>{historicalData ? `${Math.round(historicalData.averageDurationMinutes)} phút` : "—"}</strong>
              <small>{historicalData ? "Mỗi lượt khách" : "Chưa có dữ liệu kỳ"}</small>
            </div>
          </div>

          <div className="an-status-bar" role="img" aria-label="Phân bổ trạng thái bàn hiện tại">
            <div style={{ width: pct(liveData.occupiedTables), background: "#C14618" }} title={`Đang phục vụ: ${liveData.occupiedTables}`} />
            <div style={{ width: pct(liveData.availableTables), background: "#2F7D57" }} title={`Trống: ${liveData.availableTables}`} />
            <div style={{ width: pct(liveData.unavailableTables), background: "#D99B26" }} title={`Không khả dụng: ${liveData.unavailableTables}`} />
            <div style={{ width: pct(liveData.disabledTables), background: "#B6ABA1" }} title={`Vô hiệu hóa: ${liveData.disabledTables}`} />
          </div>

          <div className="an-status-legend">
            <span><i className="an-dot" style={{ background: "#C14618" }} />Đang phục vụ: <strong>{liveData.occupiedTables}</strong></span>
            <span><i className="an-dot" style={{ background: "#2F7D57" }} />Trống: <strong>{liveData.availableTables}</strong></span>
            <span><i className="an-dot" style={{ background: "#D99B26" }} />Không khả dụng: <strong>{liveData.unavailableTables}</strong></span>
            <span><i className="an-dot" style={{ background: "#B6ABA1" }} />Vô hiệu hóa: <strong>{liveData.disabledTables}</strong></span>
          </div>

          {historicalData && historicalData.durationBuckets.length > 0 ? (
            <div className="an-top-list">
              {historicalData.durationBuckets.map((bucket) => {
                const max = Math.max(1, ...historicalData.durationBuckets.map((b) => b.sessions));
                return (
                  <div key={bucket.label} className="an-top-item">
                    <div className="an-top-row">
                      <span>{bucket.label}</span>
                      <strong>{bucket.sessions} lượt</strong>
                    </div>
                    <div className="an-progress-track">
                      <div className="an-progress-fill" style={{ width: `${(bucket.sessions / max) * 100}%` }} />
                    </div>
                  </div>
                );
              })}
            </div>
          ) : historicalData ? (
            <div className="an-state-box">
              <strong><Clock size={14} aria-hidden="true" /> Phân bổ thời gian sử dụng bàn</strong>
              <span>Chưa có phiên bàn hoàn tất nào trong khoảng ngày đã chọn để thống kê thời lượng.</span>
            </div>
          ) : (
            <div className="an-state-box">
              <strong><Clock size={14} aria-hidden="true" /> Chưa có dữ liệu phiên bàn theo kỳ</strong>
              <span>Không thể tải thống kê thời lượng sử dụng bàn cho khoảng ngày này.</span>
            </div>
          )}
        </>
      )}
    </AnalyticsSectionShell>
  );
}
