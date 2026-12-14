import { LayoutGrid } from "lucide-react";
import type { LiveTableOperationsSummary, SectionStatus } from "../analytics";
import AnalyticsSectionShell from "./AnalyticsSectionShell";

interface Props {
  liveStatus: SectionStatus;
  liveData?: LiveTableOperationsSummary | null;
  liveError?: string;
  partialFailedBranchesCount?: number;
  onRetryLive?: () => void;
}

export default function ReportOperationsCard({
  liveStatus,
  liveData,
  liveError,
  partialFailedBranchesCount = 0,
  onRetryLive,
}: Props) {
  const total = liveData?.totalTables ?? 0;
  const pct = (value: number) => (total > 0 ? `${(value / total) * 100}%` : "0%");

  return (
    <AnalyticsSectionShell
      title="Vận hành bàn"
      icon={<LayoutGrid size={17} aria-hidden="true" />}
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

        </>
      )}
    </AnalyticsSectionShell>
  );
}
