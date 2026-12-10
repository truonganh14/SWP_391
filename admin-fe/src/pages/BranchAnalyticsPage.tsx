import { ArrowLeft, Banknote, RefreshCw, ShieldAlert, ShoppingBag, Store, UsersRound } from "lucide-react";
import { useEffect, useEffectEvent, useState } from "react";
import { Link } from "react-router-dom";
import {
  ANALYTICS_GROUP_OPTIONS, ANALYTICS_PRESETS, canAccessAnalytics, computePresetDateRange,
  DEFAULT_CURRENCY, formatCurrency, formatDisplayDate, formatPercentDelta, HEATMAP_DAYS, resolveTimezone,
} from "../analytics";
import type { AnalyticsGroupBy, AnalyticsPreset, HeatmapCell, RevenueTrendData } from "../analytics";
import { BranchApiError, branchErrorMessage } from "../branch";
import { branchAnalyticsService, groupBranchRevenue } from "../branchAnalytics";
import type { BranchAnalyticsReport, BranchCellPayment } from "../branchAnalytics";
import AnalyticsSectionShell from "../components/analytics/AnalyticsSectionShell";
import HourHeatmap from "../components/analytics/HourHeatmap";
import PaymentMixCard from "../components/analytics/PaymentMixCard";
import ReportCellPaymentsDialog from "../components/analytics/ReportCellPaymentsDialog";
import RevenueChart from "../components/analytics/RevenueChart";
import TopItemsList from "../components/analytics/TopItemsList";
import { useBranchDetail } from "../components/BranchDetailLayout";
import "../analytics.css";

const formatNumber = new Intl.NumberFormat("vi-VN", { maximumFractionDigits: 2 });
const average = (amount: number, count: number) => count > 0 ? amount / count : 0;
const percent = (amount: number, total: number) => average(amount, total) * 100;

function dailyChange(today: number, yesterday: number) {
  if (today === 0 && yesterday === 0) return "Không có dữ liệu hôm qua";
  const change = yesterday > 0 ? percent(today - yesterday, yesterday) : 100;
  return `${formatPercentDelta(change)} so với hôm qua`;
}

export default function BranchAnalyticsPage() {
  const { branch, role, dashboardPath } = useBranchDetail();

  if (!canAccessAnalytics(role, "branch")) {
    return (
      <section className="surface status-page" role="alert">
        <span className="tile-icon"><ShieldAlert size={23} /></span>
        <h2>Không có quyền truy cập</h2>
        <p>Tài khoản của bạn không có quyền xem báo cáo chi nhánh.</p>
        <Link className="button" to={dashboardPath}><ArrowLeft size={16} /> Về Dashboard</Link>
      </section>
    );
  }

  return <BranchReport key={branch.id} />;
}

function BranchReport() {
  const { branch, token, restaurant, onExpired } = useBranchDetail();
  const currency = restaurant?.settings?.currency?.trim() || DEFAULT_CURRENCY;
  const [period, setPeriod] = useState<Exclude<AnalyticsPreset, "custom">>("7d");
  const [groupBy, setGroupBy] = useState<AnalyticsGroupBy>("day");
  const [reload, setReload] = useState(0);
  const [report, setReport] = useState<BranchAnalyticsReport>();
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [cell, setCell] = useState<HeatmapCell | null>(null);
  const [payments, setPayments] = useState<BranchCellPayment[]>();
  const [paymentsError, setPaymentsError] = useState("");
  const expire = useEffectEvent(() => onExpired());

  useEffect(() => {
    const controller = new AbortController();
    void branchAnalyticsService.report(token, controller.signal, branch.id, period).then((data) => {
      if (controller.signal.aborted) return;
      setReport(data);
      setLoading(false);
    }).catch((failure: unknown) => {
      if (controller.signal.aborted) return;
      if (failure instanceof BranchApiError && failure.status === 401) {
        expire();
        return;
      }
      setError(branchErrorMessage(failure));
      setLoading(false);
    });
    return () => controller.abort();
  }, [token, branch.id, period, reload]);

  useEffect(() => {
    if (!cell || !report) return;
    const controller = new AbortController();
    void branchAnalyticsService.cellPayments(token, controller.signal, branch.id, report, cell).then((data) => {
      if (!controller.signal.aborted) setPayments(data);
    }).catch((failure: unknown) => {
      if (controller.signal.aborted) return;
      if (failure instanceof BranchApiError && failure.status === 401) {
        expire();
        return;
      }
      setPaymentsError(branchErrorMessage(failure));
    });
    return () => controller.abort();
  }, [token, branch.id, report, cell]);

  const refresh = () => {
    setLoading(true);
    setError("");
    setCell(null);
    setReload((value) => value + 1);
  };
  const status = loading ? "loading" : error ? "error" : "ready";
  const timezone = report?.timezone ?? resolveTimezone(restaurant?.settings?.timezone);
  const { from, to } = report ?? computePresetDateRange(period, timezone);
  const total = report?.totals;
  const live = report?.liveTables;
  const operations = report?.operations;
  const today = report?.today;
  const yesterday = report?.yesterday;
  const trend: RevenueTrendData | undefined = report && total && {
    totalRevenue: total.revenue,
    paidOrders: total.payments,
    averageOrderValue: average(total.revenue, total.payments),
    previousPeriodRevenue: null,
    changePercent: null,
    points: groupBranchRevenue(report, groupBy),
  };
  const peak = report?.cells.reduce<HeatmapCell | undefined>(
    (best, item) => !best || item.revenue > best.revenue ? item : best, undefined,
  );
  const cards = [
    { label: "Doanh thu hôm nay", icon: Banknote, value: formatCurrency(today?.revenue, currency),
      detail: dailyChange(today?.revenue ?? 0, yesterday?.revenue ?? 0) },
    { label: "Đơn hàng hôm nay", icon: ShoppingBag, value: today && formatNumber.format(today.payments),
      detail: dailyChange(today?.payments ?? 0, yesterday?.payments ?? 0) },
    { label: "Giá trị đơn trung bình", icon: UsersRound,
      value: today && formatCurrency(average(today.revenue, today.payments), currency),
      detail: today?.payments ? "Tính trên hóa đơn đã thanh toán" : "Chưa có đơn hôm nay" },
    { label: "Bàn đang phục vụ", icon: Store, value: live && `${live.occupiedTables}/${live.totalTables}`,
      detail: live && `${formatNumber.format(live.activeSessionsCount)} phiên khách đang mở` },
  ];

  return (
    <div className="an-page an-branch-report">
      <header className="an-header-top">
        <div className="an-title-group">
          <div className="an-title-row"><h2>Báo cáo &amp; thống kê chi nhánh</h2></div>
          <p className="an-subtitle">Doanh thu và vận hành của <strong>{branch.name}</strong>.</p>
        </div>
        <button type="button" className="an-btn" onClick={refresh} disabled={loading}>
          <RefreshCw size={16} className={loading ? "an-spin" : undefined} aria-hidden="true" /> Làm mới
        </button>
      </header>

      <div className="an-filter-bar">
        <div className="an-presets" role="group" aria-label="Kỳ báo cáo">
          {ANALYTICS_PRESETS.map(({ key, label }) => (
            <button key={key} type="button" className={`an-preset-btn${key === period ? " active" : ""}`}
              aria-pressed={key === period} onClick={() => {
                if (key === period) return;
                setReport(undefined);
                setCell(null);
                setError("");
                setLoading(true);
                setPeriod(key);
              }}>
              {label}
            </button>
          ))}
        </div>
        <select className="an-select" aria-label="Nhóm doanh thu" value={groupBy}
          onChange={(event) => setGroupBy(event.target.value as AnalyticsGroupBy)}>
          {ANALYTICS_GROUP_OPTIONS.map(({ key, label }) => <option key={key} value={key}>{label}</option>)}
        </select>
      </div>

      <p className="an-subtitle">Kỳ báo cáo: {formatDisplayDate(from)} → {formatDisplayDate(to)}</p>
      {error && <p className="an-range-error" role="alert">Không thể tải báo cáo chi nhánh. {error}</p>}

      <div className="an-kpi-grid" aria-label="Chỉ số tổng quan" aria-busy={loading}>
        {cards.map(({ label, icon: Icon, value, detail }) => (
          <article className="an-card an-kpi-card" key={label}>
            <span className="an-kpi-label">{label}</span>
            <span className="an-kpi-icon" aria-hidden="true"><Icon size={20} /></span>
            <strong className="an-kpi-value">{status === "ready" ? value : "—"}</strong>
            {status === "ready" && <span className="an-kpi-foot">{detail}</span>}
          </article>
        ))}
      </div>

      <div className="an-grid-2">
        <RevenueChart key={`${from}-${to}-${groupBy}`} branchView groupBy={groupBy} currency={currency}
          status={status} data={trend} />
        <TopItemsList branchView currency={currency} status={status} items={report?.topItems} />
      </div>

      <HourHeatmap timezone={timezone} currency={currency} status={status}
        data={report && {
          timezone,
          peakLabel: peak && peak.revenue > 0 ? `${HEATMAP_DAYS[peak.dayIndex]} · ${String(peak.hour).padStart(2, "0")}:00` : null,
          peakRevenue: peak?.revenue ?? 0,
          maxRevenue: peak?.revenue ?? 0,
          cells: report.cells,
        }}
        onSelectCell={(selected) => {
          setPayments(undefined);
          setPaymentsError("");
          setCell(selected);
        }} />

      <div className="an-grid-2">
        <AnalyticsSectionShell title="Vận hành bàn" status={status}>
          {operations && live && (
            <dl className="an-ops-grid">
              <div className="an-ops-tile"><dt>Lượt phục vụ</dt><dd><strong>{formatNumber.format(operations.servedSessions)}</strong></dd></div>
              <div className="an-ops-tile"><dt>Lượt trung bình mỗi bàn mỗi ngày</dt><dd><strong>{formatNumber.format(operations.tableTurnover)}</strong></dd></div>
              <div className="an-ops-tile"><dt>Thời lượng phục vụ trung bình</dt><dd><strong>{formatNumber.format(operations.averageDurationMinutes)} phút</strong></dd></div>
              <div className="an-ops-tile"><dt>Tỷ lệ bàn đang dùng</dt><dd><strong>{formatNumber.format(percent(live.occupiedTables, live.totalTables))}%</strong></dd></div>
            </dl>
          )}
        </AnalyticsSectionShell>
        <PaymentMixCard currency={currency} status={status} data={total && {
          totalCollected: total.revenue, cashAmount: total.cash, transferAmount: total.online,
          cashPercent: percent(total.cash, total.revenue), transferPercent: percent(total.online, total.revenue),
        }} />
      </div>

      <ReportCellPaymentsDialog cell={cell} timezone={timezone} currency={currency}
        branchDetails={{ payments, error: paymentsError }} onClose={() => setCell(null)} />
    </div>
  );
}
