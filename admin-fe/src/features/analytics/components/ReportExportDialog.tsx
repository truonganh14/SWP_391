import { AlertTriangle, Download, FileSpreadsheet, FileText, LoaderCircle, X } from "lucide-react";
import { useState } from "react";
import { ANALYTICS_GROUP_OPTIONS, buildAnalyticsCsv, formatDisplayDate } from "../analytics";
import type {
  AnalyticsGroupBy,
  BranchComparisonItem,
  BranchOverviewSummary,
  DateRange,
  HistoricalTableOperations,
  LiveTableOperationsSummary,
  PaymentMixData,
  RevenueTrendData,
  TopSellingItem,
} from "../analytics";

type ExportFormat = "csv" | "pdf";

interface Props {
  open: boolean;
  canExport: boolean;
  scopeLabel: string;
  dateRange: DateRange;
  groupBy: AnalyticsGroupBy;
  timezone: string;
  currency: string;
  financialData?: {
    revenueInRange: number;
    revenueChangePercent: number | null;
    paymentsInRange: number;
    ordersChangePercent: number | null;
    averageOrderValue: number;
  } | null;
  revenueTrendData?: RevenueTrendData | null;
  paymentMixData?: PaymentMixData | null;
  branchSummary?: BranchOverviewSummary | null;
  tableSummary?: LiveTableOperationsSummary | null;
  branchItems?: readonly BranchComparisonItem[];
  operations?: HistoricalTableOperations | null;
  topItems?: readonly TopSellingItem[];
  onClose: () => void;
  onExported?: (message: string) => void;
}

export default function ReportExportDialog({
  open,
  canExport,
  scopeLabel,
  dateRange,
  groupBy,
  timezone,
  currency,
  financialData,
  revenueTrendData,
  paymentMixData,
  branchSummary,
  tableSummary,
  branchItems,
  operations,
  topItems,
  onClose,
  onExported,
}: Props) {
  const [format, setFormat] = useState<ExportFormat>("csv");
  const [exporting, setExporting] = useState(false);
  const [error, setError] = useState("");

  if (!open) return null;

  const groupLabel = ANALYTICS_GROUP_OPTIONS.find((item) => item.key === groupBy)?.label ?? groupBy;

  async function handleExport() {
    setError("");
    if (!canExport) {
      setError("Tài khoản hiện tại không có quyền xuất báo cáo cho phạm vi này.");
      return;
    }

    setExporting(true);
    try {
      if (format === "pdf") {
        onClose();
        setTimeout(() => {
          window.print();
          onExported?.("Đã mở hộp thoại in / lưu PDF báo cáo.");
        }, 120);
        return;
      }

      const csv = buildAnalyticsCsv({
        scopeLabel,
        dateRange,
        groupBy,
        timezone,
        currency,
        financialData,
        revenueTrendData,
        paymentMixData,
        branchSummary,
        tableSummary,
        branchItems,
        operations,
        topItems,
      });

      const blob = new Blob([csv], { type: "text/csv;charset=utf-8;" });
      const url = URL.createObjectURL(blob);
      const anchor = document.createElement("a");
      anchor.href = url;
      anchor.download = `dineaura-report-${dateRange.from}_to_${dateRange.to}.csv`;
      document.body.appendChild(anchor);
      anchor.click();
      document.body.removeChild(anchor);
      URL.revokeObjectURL(url);

      onExported?.("Đã xuất file CSV báo cáo doanh thu và vận hành.");
      onClose();
    } catch {
      setError("Không thể tạo file xuất báo cáo. Vui lòng thử lại.");
    } finally {
      setExporting(false);
    }
  }

  return (
    <div className="an-dialog-backdrop" role="presentation" onClick={onClose}>
      <div
        className="an-dialog"
        role="dialog"
        aria-modal="true"
        aria-labelledby="an-export-title"
        onClick={(event) => event.stopPropagation()}
      >
        <div className="an-dialog-head">
          <div>
            <h3 id="an-export-title">Xuất báo cáo</h3>
            <p className="an-subtitle">
              Phạm vi: <strong>{scopeLabel}</strong> · {formatDisplayDate(dateRange.from)} – {formatDisplayDate(dateRange.to)} ({groupLabel})
            </p>
          </div>
          <button type="button" className="an-dialog-close" aria-label="Đóng hộp thoại xuất báo cáo" onClick={onClose}>
            <X size={17} />
          </button>
        </div>

        <div className="an-export-options" role="radiogroup" aria-label="Chọn định dạng xuất">
          <button
            type="button"
            role="radio"
            aria-checked={format === "csv"}
            className={`an-export-option${format === "csv" ? " selected" : ""}`}
            onClick={() => { setFormat("csv"); setError(""); }}
          >
            <strong style={{ display: "flex", alignItems: "center", gap: 6 }}>
              <FileSpreadsheet size={16} aria-hidden="true" /> Excel / CSV
            </strong>
            <span className="an-subtitle">Xuất đầy đủ số liệu doanh thu, thanh toán, top món và vận hành bàn (UTF-8 CSV).</span>
          </button>

          <button
            type="button"
            role="radio"
            aria-checked={format === "pdf"}
            className={`an-export-option${format === "pdf" ? " selected" : ""}`}
            onClick={() => { setFormat("pdf"); setError(""); }}
          >
            <strong style={{ display: "flex", alignItems: "center", gap: 6 }}>
              <FileText size={16} aria-hidden="true" /> PDF / In báo cáo
            </strong>
            <span className="an-subtitle">Mở bản in trình duyệt để lưu trực tiếp thành file PDF.</span>
          </button>
        </div>

        {error && (
          <div className="an-state-box an-state-error" role="alert">
            <strong><AlertTriangle size={14} aria-hidden="true" /> Không thể xuất báo cáo</strong>
            <span>{error}</span>
          </div>
        )}

        <div className="an-dialog-actions">
          <button type="button" className="an-btn" onClick={onClose} disabled={exporting}>Hủy</button>
          <button type="button" className="an-btn an-btn-primary" onClick={() => void handleExport()} disabled={exporting || !canExport}>
            {exporting ? <LoaderCircle size={15} className="an-spin" aria-hidden="true" /> : <Download size={15} aria-hidden="true" />}
            {exporting ? "Đang xuất..." : format === "csv" ? "Tải xuống CSV" : "In / Lưu PDF"}
          </button>
        </div>
      </div>
    </div>
  );
}
