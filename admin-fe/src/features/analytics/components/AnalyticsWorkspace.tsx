import { Calendar, Download, Globe, RefreshCw } from "lucide-react";
import { useCallback, useEffect, useEffectEvent, useMemo, useState } from "react";
import {
  ANALYTICS_PRESETS,
  buildBranchComparisonItems,
  computePresetDateRange,
  computePreviousDateRange,
  DEFAULT_CURRENCY,
  fetchScopeTableSnapshots,
  formatDisplayDate,
  resolveTimezone,
  shiftIsoDate,
  summarizeBranches,
  summarizeTableSnapshots,
  validateDateRange,
} from "../analytics";
import type {
  AnalyticsGroupBy,
  AnalyticsPreset,
  AnalyticsScope,
  DateRange,
  PaymentMixData,
  RevenueSeriesPoint,
  RevenueTrendData,
  LiveTableOperationsSummary,
  SectionStatus,
  TopSellingItem,
} from "../analytics";
import { BranchApiError, branchErrorMessage, branchService } from "@/features/branches/branch";
import type { Branch } from "@/features/branches/branch";
import { MenuApiError, menuService } from "@/features/menu/menuService";
import { getPaymentReport, PaymentReportError } from "../api/paymentReport";
import type { PaymentReport } from "../api/paymentReport";
import type { RestaurantProfile } from "@/features/restaurant/restaurant";
import type { TableStatusSnapshot } from "@/features/tables/tableStatus";
import BranchComparison from "./BranchComparison";
import PaymentMixCard from "./PaymentMixCard";
import ReportExportDialog from "./ReportExportDialog";
import ReportOperationsCard from "./ReportOperationsCard";
import ReportSummaryCards from "./ReportSummaryCards";
import RevenueChart from "./RevenueChart";
import TopItemsList from "./TopItemsList";
import "../analytics.css";

function groupPaymentReport(report: PaymentReport, from: string, to: string, groupBy: AnalyticsGroupBy): RevenueSeriesPoint[] {
  const grouped = new Map<string, RevenueSeriesPoint>();
  for (let date = from; date <= to; date = shiftIsoDate(date, 1)) {
    const weekday = new Date(`${date}T00:00:00Z`).getUTCDay();
    const key = groupBy === "month" ? `${date.slice(0, 7)}-01`
      : groupBy === "week" ? shiftIsoDate(date, -((weekday + 6) % 7)) : date;
    const label = groupBy === "month" ? `Tháng ${Number(key.slice(5, 7))}/${key.slice(0, 4)}`
      : `${groupBy === "week" ? "Tuần " : ""}${formatDisplayDate(key).slice(0, 5)}`;
    const point = grouped.get(key) ?? { key, label, revenue: 0, orders: 0 };
    point.revenue += report.daily[date]?.revenue ?? 0;
    point.orders += report.daily[date]?.payments ?? 0;
    grouped.set(key, point);
  }
  return [...grouped.values()];
}

interface Props {
  scope: AnalyticsScope;
  token: string;
  canExport: boolean;
  restaurant?: RestaurantProfile;
  fixedBranch?: Branch<unknown>;
  onExpired: () => void;
  onNotice?: (message: string) => void;
}

export default function AnalyticsWorkspace({
  scope,
  token,
  canExport,
  restaurant,
  fixedBranch,
  onExpired,
  onNotice,
}: Props) {
  const timezone = resolveTimezone(restaurant?.settings?.timezone);
  const currency = restaurant?.settings?.currency?.trim() || DEFAULT_CURRENCY;

  const [preset, setPreset] = useState<AnalyticsPreset>("7d");
  const [dateRange, setDateRange] = useState<DateRange>(() => computePresetDateRange("7d", timezone));
  const groupBy: AnalyticsGroupBy = "day";
  const [selectedBranchId, setSelectedBranchId] = useState<string>(fixedBranch?.id ?? "ALL");
  const [refreshTick, setRefreshTick] = useState(0);
  const [exportOpen, setExportOpen] = useState(false);

  // Chain branches state (chain scope only)
  const [branches, setBranches] = useState<Branch<unknown>[]>(fixedBranch ? [fixedBranch] : []);
  const [branchesStatus, setBranchesStatus] = useState<SectionStatus>(scope === "chain" ? "loading" : "ready");
  const [branchesError, setBranchesError] = useState("");

  // Live table snapshots state (WF2 real API)
  const [snapshots, setSnapshots] = useState<TableStatusSnapshot[]>([]);
  const [failedSnapshotBranchIds, setFailedSnapshotBranchIds] = useState<string[]>([]);
  const [tableStatus, setTableStatus] = useState<SectionStatus>("loading");
  const [tableError, setTableError] = useState("");

  // Top-selling menu items state (WF3 real API)
  const [topItems, setTopItems] = useState<TopSellingItem[]>([]);
  const [topItemsStatus, setTopItemsStatus] = useState<SectionStatus>("loading");
  const [topItemsError, setTopItemsError] = useState("");

  const [paymentReport, setPaymentReport] = useState<PaymentReport | null>(null);
  const [previousPaymentReport, setPreviousPaymentReport] = useState<PaymentReport | null>(null);
  const [financialStatus, setFinancialStatus] = useState<SectionStatus>("loading");
  const [financialError, setFinancialError] = useState("");

  const expire = useEffectEvent(onExpired);

  // Keep fixedBranch synced when switching branch detail routes
  useEffect(() => {
    if (scope === "branch" && fixedBranch) {
      setBranches([fixedBranch]);
      setSelectedBranchId(fixedBranch.id);
      setBranchesStatus("ready");
      setBranchesError("");
    }
  }, [scope, fixedBranch]);

  // Fetch accessible branches for chain-wide scope
  useEffect(() => {
    if (scope !== "chain") return;
    const controller = new AbortController();
    setBranchesStatus("loading");
    setBranchesError("");

    void branchService.list(token, controller.signal).then((list) => {
      if (controller.signal.aborted) return;
      const scoped = list.filter((item) => {
        if (item.isDeleted === true) return false;
        if (restaurant?.id && item.restaurantId !== restaurant.id) return false;
        return true;
      });
      setBranches(scoped);
      setBranchesStatus(scoped.length > 0 ? "ready" : "empty");
      setSelectedBranchId((current) => {
        if (current === "ALL") return "ALL";
        return scoped.some((item) => item.id === current) ? current : "ALL";
      });
    }).catch((failure: unknown) => {
      if (controller.signal.aborted) return;
      if (failure instanceof BranchApiError && failure.status === 401) {
        expire();
        return;
      }
      setBranches([]);
      setBranchesStatus("error");
      setBranchesError(branchErrorMessage(failure));
    });

    return () => controller.abort();
  }, [scope, token, restaurant?.id, refreshTick]);

  // Determine target branch IDs for live table snapshot fetch
  const targetBranchIds = useMemo(() => {
    if (scope === "branch") {
      return fixedBranch ? [fixedBranch.id] : [];
    }
    if (branchesStatus !== "ready") return [];
    if (selectedBranchId !== "ALL") return [selectedBranchId];
    return branches.map((branch) => branch.id);
  }, [scope, fixedBranch, branchesStatus, selectedBranchId, branches]);

  // Fetch real live table status snapshots (WF2 API)
  useEffect(() => {
    if (scope === "chain" && branchesStatus === "loading") {
      setTableStatus("loading");
      return;
    }
    if (scope === "chain" && branchesStatus === "error") {
      setSnapshots([]);
      setFailedSnapshotBranchIds([]);
      setTableStatus("error");
      setTableError(branchesError || "Không thể tải danh sách chi nhánh.");
      return;
    }
    if (targetBranchIds.length === 0) {
      setSnapshots([]);
      setFailedSnapshotBranchIds([]);
      setTableStatus("empty");
      setTableError("");
      return;
    }

    const controller = new AbortController();
    setTableStatus("loading");
    setTableError("");

    void fetchScopeTableSnapshots(token, controller.signal, targetBranchIds).then((result) => {
      if (controller.signal.aborted) return;
      if (result.unauthorized) {
        expire();
        return;
      }
      setSnapshots(result.snapshots);
      setFailedSnapshotBranchIds(result.failedBranchIds);
      if (result.snapshots.length === 0 && result.failedBranchIds.length > 0) {
        setTableStatus("error");
        setTableError("Không thể tải dữ liệu trạng thái bàn từ máy chủ. Vui lòng thử lại.");
        return;
      }
      const summary = summarizeTableSnapshots(result.snapshots);
      setTableStatus(summary.totalTables > 0 ? "ready" : "empty");
    }).catch((failure: unknown) => {
      if (controller.signal.aborted) return;
      if (failure instanceof BranchApiError && failure.status === 401) {
        expire();
        return;
      }
      setSnapshots([]);
      setFailedSnapshotBranchIds(targetBranchIds);
      setTableStatus("error");
      setTableError(branchErrorMessage(failure));
    });

    return () => controller.abort();
  }, [scope, token, branchesStatus, branchesError, targetBranchIds, refreshTick]);

  const handlePresetClick = useCallback((nextPreset: Exclude<AnalyticsPreset, "custom">) => {
    setPreset(nextPreset);
    setDateRange(computePresetDateRange(nextPreset, timezone));
  }, [timezone]);

  const handleCustomDateChange = useCallback((field: "from" | "to", value: string) => {
    setPreset("custom");
    setDateRange((current) => ({ ...current, [field]: value }));
  }, []);

  const handleRefresh = useCallback(() => {
    setRefreshTick((tick) => tick + 1);
  }, []);

  const rangeValidation = useMemo(() => validateDateRange(dateRange.from, dateRange.to), [dateRange.from, dateRange.to]);
  const previousRange = useMemo(
    () => (rangeValidation.valid ? computePreviousDateRange(dateRange.from, dateRange.to) : null),
    [rangeValidation.valid, dateRange.from, dateRange.to],
  );

  useEffect(() => {
    if (!rangeValidation.valid || !previousRange) {
      setFinancialStatus("error");
      setFinancialError(rangeValidation.error || "Khoảng ngày không hợp lệ.");
      return;
    }
    if (scope === "branch" && !fixedBranch?.id) {
      setFinancialStatus("empty");
      setFinancialError("");
      return;
    }
    const controller = new AbortController();
    const reportBranchId = scope === "branch"
      ? fixedBranch?.id
      : selectedBranchId !== "ALL" ? selectedBranchId : undefined;
    setFinancialStatus("loading");
    setFinancialError("");

    void Promise.allSettled([
      getPaymentReport(token, controller.signal, dateRange.from, dateRange.to, reportBranchId),
      getPaymentReport(token, controller.signal, previousRange.from, previousRange.to, reportBranchId),
    ]).then(([currentResult, previousResult]) => {
      if (controller.signal.aborted) return;
      if (currentResult.status === "rejected") throw currentResult.reason;
      if (previousResult.status === "rejected"
        && previousResult.reason instanceof PaymentReportError
        && previousResult.reason.status === 401) {
        expire();
        return;
      }
      setPaymentReport(currentResult.value);
      setPreviousPaymentReport(previousResult.status === "fulfilled" ? previousResult.value : null);
      setFinancialStatus("ready");
    }).catch((failure: unknown) => {
      if (controller.signal.aborted) return;
      if (failure instanceof PaymentReportError && failure.status === 401) {
        expire();
        return;
      }
      setPaymentReport(null);
      setPreviousPaymentReport(null);
      setFinancialStatus("error");
      setFinancialError(failure instanceof Error && failure.message ? failure.message : "Không thể tải báo cáo doanh thu.");
    });

    return () => controller.abort();
  }, [scope, fixedBranch?.id, selectedBranchId, token, dateRange.from, dateRange.to, previousRange, rangeValidation.valid, rangeValidation.error, refreshTick]);

  // Fetch real top-selling dishes from WF3 analytics API
  useEffect(() => {
    if (!rangeValidation.valid) {
      setTopItems([]);
      setTopItemsStatus("error");
      setTopItemsError(rangeValidation.error || "Khoảng ngày không hợp lệ.");
      return;
    }
    const scopedBranchId = scope === "branch"
      ? fixedBranch?.id
      : selectedBranchId !== "ALL"
        ? selectedBranchId
        : undefined;
    if (scope === "branch" && !scopedBranchId) {
      setTopItems([]);
      setTopItemsStatus("empty");
      setTopItemsError("");
      return;
    }

    const controller = new AbortController();
    setTopItemsStatus("loading");
    setTopItemsError("");

    void menuService.getTopSellingItems(
      token,
      { branchId: scopedBranchId, from: dateRange.from, to: dateRange.to, limit: 10 },
      controller.signal,
    ).then((report) => {
      if (controller.signal.aborted) return;
      const mapped: TopSellingItem[] = (report?.items ?? []).map((item) => ({
        itemId: item.itemId || item.menuItemId || item.name,
        name: item.name,
        quantity: item.quantity ?? item.totalQuantity ?? 0,
        revenue: item.revenue ?? item.totalRevenue ?? 0,
      }));
      setTopItems(mapped);
      setTopItemsStatus(mapped.length > 0 ? "ready" : "empty");
    }).catch((failure: unknown) => {
      if (controller.signal.aborted) return;
      if (failure instanceof MenuApiError && failure.status === 401) {
        expire();
        return;
      }
      setTopItems([]);
      setTopItemsStatus("error");
      setTopItemsError(
        failure instanceof Error && failure.message
          ? failure.message
          : "Không thể tải danh sách món bán chạy.",
      );
    });

    return () => controller.abort();
  }, [scope, fixedBranch?.id, selectedBranchId, token, dateRange.from, dateRange.to, rangeValidation.valid, rangeValidation.error, refreshTick]);

  const branchSummary = useMemo(
    () => (scope === "chain" ? summarizeBranches(branches) : null),
    [scope, branches],
  );

  const tableSummary: LiveTableOperationsSummary | null = useMemo(
    () => (snapshots.length > 0 ? summarizeTableSnapshots(snapshots) : null),
    [snapshots],
  );

  const snapshotsByBranchId = useMemo(() => {
    const map = new Map<string, TableStatusSnapshot>();
    for (const snap of snapshots) {
      map.set(snap.branchId, snap);
    }
    return map;
  }, [snapshots]);

  const branchComparisonItems = useMemo(
    () => buildBranchComparisonItems(branches, snapshotsByBranchId),
    [branches, snapshotsByBranchId],
  );

  const activeBranchObj = useMemo(() => {
    if (scope === "branch") return fixedBranch;
    if (selectedBranchId === "ALL") return undefined;
    return branches.find((branch) => branch.id === selectedBranchId);
  }, [scope, fixedBranch, selectedBranchId, branches]);

  const effectiveScopeForCard4: AnalyticsScope = scope === "chain" && selectedBranchId === "ALL" ? "chain" : "branch";
  const showBranchComparison = scope === "chain" && selectedBranchId === "ALL";
  const scopeLabel = activeBranchObj ? `Chi nhánh: ${activeBranchObj.name}` : "Toàn chuỗi nhà hàng";
  const isRefreshing = branchesStatus === "loading" || tableStatus === "loading" || topItemsStatus === "loading" || financialStatus === "loading";

  const financialData = paymentReport ? {
    revenueInRange: paymentReport.totals.revenue,
    revenueChangePercent: previousPaymentReport?.totals.revenue
      ? ((paymentReport.totals.revenue - previousPaymentReport.totals.revenue) / previousPaymentReport.totals.revenue) * 100
      : null,
    paymentsInRange: paymentReport.totals.payments,
    ordersChangePercent: previousPaymentReport?.totals.payments
      ? ((paymentReport.totals.payments - previousPaymentReport.totals.payments) / previousPaymentReport.totals.payments) * 100
      : null,
    averageOrderValue: paymentReport.totals.payments ? paymentReport.totals.revenue / paymentReport.totals.payments : 0,
  } : null;

  const revenueTrendData: RevenueTrendData | null = paymentReport ? {
    totalRevenue: paymentReport.totals.revenue,
    paidOrders: paymentReport.totals.payments,
    averageOrderValue: financialData?.averageOrderValue ?? 0,
    previousPeriodRevenue: previousPaymentReport?.totals.revenue ?? null,
    changePercent: financialData?.revenueChangePercent ?? null,
    points: groupPaymentReport(paymentReport, dateRange.from, dateRange.to, groupBy),
  } : null;

  const paymentMixData: PaymentMixData | null = paymentReport ? {
    totalCollected: paymentReport.totals.revenue,
    cashAmount: paymentReport.totals.cash,
    transferAmount: paymentReport.totals.online,
    cashPercent: paymentReport.totals.revenue ? (paymentReport.totals.cash / paymentReport.totals.revenue) * 100 : 0,
    transferPercent: paymentReport.totals.revenue ? (paymentReport.totals.online / paymentReport.totals.revenue) * 100 : 0,
  } : null;

  const comparisonItems = paymentReport && showBranchComparison
    ? branchComparisonItems.map((item) => {
      const branchReport = paymentReport.branches.find((entry) => entry.branchId === item.branchId);
      const revenue = branchReport?.totals.revenue ?? 0;
      const totalRevenue = paymentReport.totals.revenue;
      return {
        ...item,
        revenue,
        orders: branchReport?.totals.payments ?? 0,
        sharePercent: totalRevenue ? (revenue / totalRevenue) * 100 : 0,
      };
    })
    : branchComparisonItems;

  const comparisonStatus = branchesStatus === "error" || branchesStatus === "empty"
    ? branchesStatus
    : financialStatus;

  return (
    <div className="an-page">
      {/* SECTION A: HEADER & FILTERS */}
      <header className="an-card an-header-card">
        <div className="an-header-top">
          <div className="an-title-group">
            <div className="an-title-row">
              {scope === "chain" ? <h1>Báo cáo &amp; Thống kê</h1> : <h2>Báo cáo &amp; Thống kê</h2>}
              <span className="an-scope-pill">{scopeLabel}</span>
            </div>
            <p className="an-subtitle">
              {scope === "chain"
                ? `Tổng hợp hiệu suất kinh doanh và vận hành bàn toàn chuỗi${restaurant ? ` ${restaurant.name}` : ""}.`
                : `Theo dõi doanh thu, hiệu suất bàn và cơ cấu thanh toán riêng của chi nhánh ${fixedBranch?.name ?? ""}.`}
            </p>
          </div>

          <div className="an-header-actions">
            <button
              type="button"
              className="an-btn"
              onClick={handleRefresh}
              disabled={isRefreshing}
            >
              <RefreshCw size={15} className={isRefreshing ? "an-spin" : undefined} aria-hidden="true" />
              Làm mới
            </button>
            <button
              type="button"
              className="an-btn an-btn-primary"
              onClick={() => setExportOpen(true)}
              disabled={!rangeValidation.valid}
            >
              <Download size={15} aria-hidden="true" />
              Xuất báo cáo
            </button>
          </div>
        </div>

        <div className="an-filter-bar" aria-label="Bộ lọc báo cáo">
          <div className="an-presets" role="group" aria-label="Khoảng thời gian nhanh">
            {ANALYTICS_PRESETS.map(({ key, label }) => (
              <button
                key={key}
                type="button"
                className={`an-preset-btn${preset === key ? " active" : ""}`}
                onClick={() => handlePresetClick(key)}
              >
                {label}
              </button>
            ))}
          </div>

          <div className="an-field">
            <label htmlFor="an-date-from">Từ ngày</label>
            <input
              id="an-date-from"
              type="date"
              className="an-input"
              value={dateRange.from}
              onChange={(event) => handleCustomDateChange("from", event.target.value)}
            />
          </div>

          <div className="an-field">
            <label htmlFor="an-date-to">Đến ngày</label>
            <input
              id="an-date-to"
              type="date"
              className="an-input"
              value={dateRange.to}
              onChange={(event) => handleCustomDateChange("to", event.target.value)}
            />
          </div>

          {scope === "chain" && (
            <div className="an-field">
              <label htmlFor="an-branch-filter">Phạm vi chi nhánh</label>
              <select
                id="an-branch-filter"
                className="an-select"
                value={selectedBranchId}
                onChange={(event) => setSelectedBranchId(event.target.value)}
                disabled={branchesStatus === "loading"}
              >
                <option value="ALL">Toàn chuỗi ({branches.length})</option>
                {branches.map((branch) => (
                  <option key={branch.id} value={branch.id}>
                    {branch.name}{branch.isActive === false ? " (Đã tắt)" : ""}
                  </option>
                ))}
              </select>
            </div>
          )}

        </div>

        {!rangeValidation.valid ? (
          <p className="an-range-error" role="alert">{rangeValidation.error}</p>
        ) : (
          <div className="an-meta-strip">
            <div className="an-meta-badges">
              <span className="an-meta-item">
                <Calendar size={14} aria-hidden="true" />
                Kỳ báo cáo: <strong>{formatDisplayDate(dateRange.from)} – {formatDisplayDate(dateRange.to)}</strong> ({rangeValidation.dayCount} ngày)
              </span>
              {previousRange && (
                <span className="an-meta-item">
                  Kỳ so sánh: <strong>{formatDisplayDate(previousRange.from)} – {formatDisplayDate(previousRange.to)}</strong>
                </span>
              )}
            </div>
            <span className="an-meta-item">
              <Globe size={14} aria-hidden="true" />
              Múi giờ: <strong>{timezone}</strong> · Tiền tệ: <strong>{currency}</strong>
            </span>
          </div>
        )}
      </header>

      {/* SECTION B: 4 SUMMARY KPI CARDS */}
      <ReportSummaryCards
        scope={effectiveScopeForCard4}
        currency={currency}
        financialStatus={financialStatus}
        financialData={financialData}
        financialError={financialError}
        onRetryFinancial={handleRefresh}
        operationalStatus={effectiveScopeForCard4 === "chain" ? branchesStatus : tableStatus}
        branchSummary={branchSummary}
        tableSummary={tableSummary}
        operationalError={effectiveScopeForCard4 === "chain" ? branchesError : tableError}
        onRetryOperational={handleRefresh}
      />

      {/* SECTION C: REVENUE TREND + TOP SELLING ITEMS */}
      <div className="an-grid-2">
        <RevenueChart
          groupBy={groupBy}
          currency={currency}
          status={financialStatus}
          data={revenueTrendData}
          errorMessage={financialError}
          onRetry={handleRefresh}
        />
        <TopItemsList
          currency={currency}
          status={topItemsStatus}
          items={topItems}
          errorMessage={topItemsError}
          onRetry={handleRefresh}
        />
      </div>

      {/* SECTION E: TABLE OPERATIONS + PAYMENT MIX */}
      <div className="an-grid-equal">
        <ReportOperationsCard
          liveStatus={tableStatus}
          liveData={tableSummary}
          liveError={tableError}
          partialFailedBranchesCount={failedSnapshotBranchIds.length}
          onRetryLive={handleRefresh}
        />
        <PaymentMixCard
          currency={currency}
          status={financialStatus}
          data={paymentMixData}
          errorMessage={financialError}
          onRetry={handleRefresh}
        />
      </div>

      {/* SECTION F: BRANCH COMPARISON (Chain-wide only when "Toàn chuỗi" is selected) */}
      {showBranchComparison && (
        <BranchComparison
          currency={currency}
          status={comparisonStatus}
          items={comparisonItems}
          errorMessage={branchesStatus === "error" ? branchesError : financialError}
          onRetry={handleRefresh}
        />
      )}

      {/* SECTION G: EXPORT DIALOG */}
      <ReportExportDialog
        open={exportOpen}
        canExport={canExport}
        scopeLabel={scopeLabel}
        dateRange={dateRange}
        groupBy={groupBy}
        timezone={timezone}
        currency={currency}
        financialData={financialData}
        revenueTrendData={revenueTrendData}
        topItems={topItems}
        paymentMixData={paymentMixData}
        branchSummary={branchSummary}
        tableSummary={tableSummary}
        branchItems={showBranchComparison ? comparisonItems : undefined}
        onClose={() => setExportOpen(false)}
        onExported={onNotice}
      />

    </div>
  );
}
