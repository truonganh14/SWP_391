import { Building2, ReceiptText, RefreshCw, ShoppingBag, TrendingUp, Utensils } from "lucide-react";
import { formatCurrency, formatPercentDelta } from "../analytics";
import type {
  AnalyticsScope, BranchOverviewSummary, LiveTableOperationsSummary, SectionStatus,
} from "../analytics";

interface FinancialTodayMetrics {
  revenueInRange: number;
  revenueChangePercent: number | null;
  paymentsInRange: number;
  ordersChangePercent: number | null;
  averageOrderValue: number;
}

interface Props {
  scope: AnalyticsScope;
  currency: string;
  financialStatus: SectionStatus;
  financialData?: FinancialTodayMetrics | null;
  financialError?: string;
  onRetryFinancial?: () => void;
  operationalStatus: SectionStatus;
  branchSummary?: BranchOverviewSummary | null;
  tableSummary?: LiveTableOperationsSummary | null;
  operationalError?: string;
  onRetryOperational?: () => void;
}

function DeltaPill({ value }: { value: number | null | undefined }) {
  if (typeof value !== "number" || !Number.isFinite(value)) {
    return <span className="an-delta an-delta-neutral">—</span>;
  }
  const cls = value > 0 ? "an-delta-up" : value < 0 ? "an-delta-down" : "an-delta-neutral";
  return <span className={`an-delta ${cls}`}>{formatPercentDelta(value)} so với kỳ trước</span>;
}

export default function ReportSummaryCards({
  scope,
  currency,
  financialStatus,
  financialData,
  financialError,
  onRetryFinancial,
  operationalStatus,
  branchSummary,
  tableSummary,
  operationalError,
  onRetryOperational,
}: Props) {
  const showChainBranchesCard = scope === "chain";

  return (
    <div className="an-kpi-grid" aria-label="Chỉ số tổng quan">
      {/* 1. Doanh thu trong kỳ */}
      <article className="an-card an-kpi-card">
        <div className="an-kpi-head">
          <span className="an-kpi-label">Doanh thu trong kỳ</span>
          <span className="an-kpi-icon" aria-hidden="true"><TrendingUp size={18} /></span>
        </div>
        {financialStatus === "loading" ? (
          <div className="an-skeleton-stack"><div className="an-skeleton" /><div className="an-skeleton" style={{ width: "60%" }} /></div>
        ) : financialStatus === "ready" && financialData ? (
          <>
            <strong className="an-kpi-value">{formatCurrency(financialData.revenueInRange, currency)}</strong>
            <div className="an-kpi-foot"><DeltaPill value={financialData.revenueChangePercent} /></div>
          </>
        ) : financialStatus === "error" ? (
          <div className="an-kpi-foot" role="alert">
            <span>{financialError || "Lỗi tải doanh thu"}</span>
            {onRetryFinancial && (
              <button type="button" className="an-btn" onClick={onRetryFinancial}>
                <RefreshCw size={13} /> Thử lại
              </button>
            )}
          </div>
        ) : (
          <>
            <strong className="an-kpi-value">—</strong>
            <div className="an-kpi-foot">
              <span className="an-badge an-badge-pending">Chờ API WF5 (Thanh toán)</span>
            </div>
          </>
        )}
      </article>

      {/* 2. Giao dịch trong kỳ */}
      <article className="an-card an-kpi-card">
        <div className="an-kpi-head">
          <span className="an-kpi-label">Giao dịch trong kỳ</span>
          <span className="an-kpi-icon" aria-hidden="true"><ShoppingBag size={18} /></span>
        </div>
        {financialStatus === "loading" ? (
          <div className="an-skeleton-stack"><div className="an-skeleton" /><div className="an-skeleton" style={{ width: "60%" }} /></div>
        ) : financialStatus === "ready" && financialData ? (
          <>
            <strong className="an-kpi-value">{financialData.paymentsInRange.toLocaleString("vi-VN")}</strong>
            <div className="an-kpi-foot"><DeltaPill value={financialData.ordersChangePercent} /></div>
          </>
        ) : financialStatus === "error" ? (
          <div className="an-kpi-foot" role="alert"><span>{financialError || "Lỗi tải đơn hàng"}</span></div>
        ) : (
          <>
            <strong className="an-kpi-value">—</strong>
            <div className="an-kpi-foot">
              <span className="an-badge an-badge-pending">Chờ API WF4 (Đơn hàng)</span>
            </div>
          </>
        )}
      </article>

      {/* 3. Giá trị đơn trung bình */}
      <article className="an-card an-kpi-card">
        <div className="an-kpi-head">
          <span className="an-kpi-label">Giá trị giao dịch trung bình</span>
          <span className="an-kpi-icon" aria-hidden="true"><ReceiptText size={18} /></span>
        </div>
        {financialStatus === "loading" ? (
          <div className="an-skeleton-stack"><div className="an-skeleton" /><div className="an-skeleton" style={{ width: "60%" }} /></div>
        ) : financialStatus === "ready" && financialData ? (
          <>
            <strong className="an-kpi-value">{formatCurrency(financialData.averageOrderValue, currency)}</strong>
            <div className="an-kpi-foot"><span>Tính trên giao dịch thành công</span></div>
          </>
        ) : financialStatus === "error" ? (
          <div className="an-kpi-foot" role="alert"><span>{financialError || "Lỗi tải dữ liệu"}</span></div>
        ) : (
          <>
            <strong className="an-kpi-value">—</strong>
            <div className="an-kpi-foot">
              <span className="an-badge an-badge-pending">Chờ API WF4 / WF5</span>
            </div>
          </>
        )}
      </article>

      {/* 4. Chi nhánh hoạt động (toàn chuỗi) hoặc Bàn đang phục vụ (chi nhánh) — DỮ LIỆU THẬT WF2 */}
      <article className="an-card an-kpi-card">
        <div className="an-kpi-head">
          <span className="an-kpi-label">
            {showChainBranchesCard ? "Chi nhánh hoạt động" : "Bàn đang phục vụ"}
          </span>
          <span className="an-kpi-icon" aria-hidden="true">
            {showChainBranchesCard ? <Building2 size={18} /> : <Utensils size={18} />}
          </span>
        </div>
        {operationalStatus === "loading" ? (
          <div className="an-skeleton-stack"><div className="an-skeleton" /><div className="an-skeleton" style={{ width: "65%" }} /></div>
        ) : operationalStatus === "error" ? (
          <div className="an-kpi-foot" role="alert">
            <span>{operationalError || "Không thể tải trạng thái vận hành."}</span>
            {onRetryOperational && (
              <button type="button" className="an-btn" onClick={onRetryOperational}>
                <RefreshCw size={13} /> Thử lại
              </button>
            )}
          </div>
        ) : showChainBranchesCard && branchSummary ? (
          <>
            <strong className="an-kpi-value">
              {branchSummary.activeBranches} / {branchSummary.totalBranches}
            </strong>
            <div className="an-kpi-foot">
              <span className="an-badge an-badge-live">Dữ liệu thật WF2</span>
              {branchSummary.inactiveBranches > 0 && (
                <span>{branchSummary.inactiveBranches} chi nhánh đang tắt</span>
              )}
            </div>
          </>
        ) : tableSummary ? (
          <>
            <strong className="an-kpi-value">
              {tableSummary.occupiedTables} / {tableSummary.totalTables}
            </strong>
            <div className="an-kpi-foot">
              <span className="an-badge an-badge-live">Realtime WF2</span>
              <span>{tableSummary.availableTables} bàn trống</span>
            </div>
          </>
        ) : (
          <>
            <strong className="an-kpi-value">—</strong>
            <div className="an-kpi-foot"><span>Chưa có dữ liệu</span></div>
          </>
        )}
      </article>
    </div>
  );
}
