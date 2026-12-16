import { Calendar, Download, Globe, RefreshCw } from "lucide-react";
import { useCallback, useEffect, useEffectEvent, useMemo, useState } from "react";
import {
  ANALYTICS_GROUP_OPTIONS,
  ANALYTICS_PRESETS,
  buildBranchComparisonItems,
  buildHeatmapData,
  buildPaymentMix,
  buildRevenueTrendData,
  computePercentChange,
  computePresetDateRange,
  computePreviousDateRange,
  DEFAULT_CURRENCY,
  fetchScopeTableSnapshots,
  formatDisplayDate,
  resolveTimezone,
  summarizeBranches,
  summarizeTableSnapshots,
  validateDateRange,
} from "../analytics";
import type {
  AnalyticsGroupBy,
  AnalyticsPreset,
  AnalyticsScope,
  CellPaymentDetail,
  DateRange,
  HeatmapCell,
  LiveTableOperationsSummary,
  SectionStatus,
  TopSellingItem,
} from "../analytics";
import { groupBranchRevenue, paymentAnalyticsService } from "../api/branchAnalytics";
import type { PaymentAnalyticsReport } from "../api/branchAnalytics";
import { BranchApiError, branchErrorMessage, branchService } from "@/features/branches/branch";
import type { Branch } from "@/features/branches/branch";
import { MenuApiError, menuService } from "@/features/menu/menuService";
import type { RestaurantProfile } from "@/features/restaurant/restaurant";
import type { TableStatusSnapshot } from "@/features/tables/tableStatus";
import BranchComparison from "./BranchComparison";
import HourHeatmap from "./HourHeatmap";
import PaymentMixCard from "./PaymentMixCard";
import ReportCellPaymentsDialog from "./ReportCellPaymentsDialog";
import ReportExportDialog from "./ReportExportDialog";
import ReportOperationsCard from "./ReportOperationsCard";
import ReportSummaryCards from "./ReportSummaryCards";
import RevenueChart from "./RevenueChart";
import TopItemsList from "./TopItemsList";
import "../analytics.css";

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
  const [groupBy, setGroupBy] = useState<AnalyticsGroupBy>("day");
  const [selectedBranchId, setSelectedBranchId] = useState<string>(fixedBranch?.id ?? "ALL");
  const [refreshTick, setRefreshTick] = useState(0);
  const [exportOpen, setExportOpen] = useState(false);
  const [selectedHeatmapCell, setSelectedHeatmapCell] = useState<HeatmapCell | null>(null);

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

  // Financial, heatmap, payment mix, branch revenue & historical operations (WF5 real API)
  const [analyticsReport, setAnalyticsReport] = useState<PaymentAnalyticsReport | null>(null);
  const [financialStatus, setFinancialStatus] = useState<SectionStatus>("loading");
  const [financialError, setFinancialError] = useState("");

  // Heatmap cell drill-down payments state
  const [cellPayments, setCellPayments] = useState<CellPaymentDetail[]>([]);
  const [cellPaymentsLoading, setCellPaymentsLoading] = useState(false);
  const [cellPaymentsError, setCellPaymentsError] = useState("");
  const [cellPaymentsRetryTick, setCellPaymentsRetryTick] = useState(0);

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

  // Fetch real financial, heatmap, payment mix, branch revenue & historical operations (WF5 API)
  useEffect(() => {
    if (!rangeValidation.valid) {
      setAnalyticsReport(null);
      setFinancialStatus("error");
      setFinancialError(rangeValidation.error || "Khoảng ngày không hợp lệ.");
      return;
    }
    const scopedBranchId = scope === "branch"
      ? fixedBranch?.id
      : selectedBranchId !== "ALL"
        ? selectedBranchId
        : undefined;
    if (scope === "branch" && !scopedBranchId) {
      setAnalyticsReport(null);
      setFinancialStatus("empty");
      setFinancialError("");
      return;
    }

    const controller = new AbortController();
    setFinancialStatus("loading");
    setFinancialError("");

    void paymentAnalyticsService.report(
      token,
      controller.signal,
      { from: dateRange.from, to: dateRange.to, branchId: scopedBranchId },
    ).then((report) => {
      if (controller.signal.aborted) return;
      setAnalyticsReport(report);
      setFinancialStatus("ready");
    }).catch((failure: unknown) => {
      if (controller.signal.aborted) return;
      if (failure instanceof BranchApiError && failure.status === 401) {
        expire();
        return;
      }
      setAnalyticsReport(null);
      setFinancialStatus("error");
      setFinancialError(branchErrorMessage(failure));
    });

    return () => controller.abort();
  }, [scope, fixedBranch?.id, selectedBranchId, token, dateRange.from, dateRange.to, rangeValidation.valid, rangeValidation.error, refreshTick]);

  // Fetch paid invoice details when a heatmap cell is clicked
  useEffect(() => {
    if (!selectedHeatmapCell || !rangeValidation.valid) {
      setCellPayments([]);
      setCellPaymentsLoading(false);
      setCellPaymentsError("");
      return;
    }
    const scopedBranchId = scope === "branch"
      ? fixedBranch?.id
      : selectedBranchId !== "ALL"
        ? selectedBranchId
        : undefined;

    const controller = new AbortController();
    setCellPayments([]);
    setCellPaymentsLoading(true);
    setCellPaymentsError("");

    void paymentAnalyticsService.cellPayments(
      token,
      controller.signal,
      {
        from: dateRange.from,
        to: dateRange.to,
        dayIndex: selectedHeatmapCell.dayIndex,
        hour: selectedHeatmapCell.hour,
        branchId: scopedBranchId,
      },
    ).then((list) => {
      if (controller.signal.aborted) return;
      setCellPayments(list);
      setCellPaymentsLoading(false);
    }).catch((failure: unknown) => {
      if (controller.signal.aborted) return;
      if (failure instanceof BranchApiError && failure.status === 401) {
        expire();
        return;
      }
      setCellPayments([]);
      setCellPaymentsLoading(false);
      setCellPaymentsError(branchErrorMessage(failure));
    });

    return () => controller.abort();
  }, [selectedHeatmapCell, scope, fixedBranch?.id, selectedBranchId, token, dateRange.from, dateRange.to, rangeValidation.valid, cellPaymentsRetryTick]);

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

  const branchRevenueById = useMemo(() => {
    if (!analyticsReport) return undefined;
    const map = new Map<string, { revenue: number; payments: number }>();
    for (const item of analyticsReport.branches ?? []) {
      map.set(item.branchId, {
        revenue: item.totals?.revenue ?? 0,
        payments: item.totals?.payments ?? 0,
      });
    }
    return map;
  }, [analyticsReport]);

  const branchComparisonItems = useMemo(
    () => buildBranchComparisonItems(branches, snapshotsByBranchId, branchRevenueById),
    [branches, snapshotsByBranchId, branchRevenueById],
  );

  const financialData = useMemo(() => {
    if (!analyticsReport) return null;
    const rev = analyticsReport.totals?.revenue ?? 0;
    const prevRev = analyticsReport.previousTotals?.revenue ?? 0;
    const payments = analyticsReport.totals?.payments ?? 0;
    const prevPayments = analyticsReport.previousTotals?.payments ?? 0;
    return {
      revenueInRange: rev,
      revenueChangePercent: computePercentChange(rev, prevRev),
      paymentsInRange: payments,
      ordersChangePercent: computePercentChange(payments, prevPayments),
      averageOrderValue: payments > 0 ? Math.round(rev / payments) : 0,
    };
  }, [analyticsReport]);

  const revenueTrendData = useMemo(() => {
    if (!analyticsReport) return null;
    const points = groupBranchRevenue(
      { from: analyticsReport.from, to: analyticsReport.to, daily: analyticsReport.daily ?? {} },
      groupBy,
    );
    return buildRevenueTrendData({
      totals: analyticsReport.totals ?? { revenue: 0, payments: 0 },
      previousTotals: analyticsReport.previousTotals ?? { revenue: 0, payments: 0 },
      points,
    });
  }, [analyticsReport, groupBy]);

  const effectiveTimezone = analyticsReport?.timezone || timezone;

  const heatmapData = useMemo(
    () => (analyticsReport ? buildHeatmapData(analyticsReport.cells ?? [], effectiveTimezone) : null),
    [analyticsReport, effectiveTimezone],
  );

  const paymentMixData = useMemo(
    () => (analyticsReport ? buildPaymentMix(analyticsReport.totals ?? { revenue: 0, cash: 0, online: 0 }) : null),
    [analyticsReport],
  );

  const historicalOperations = analyticsReport?.operations ?? null;

  const activeBranchObj = useMemo(() => {
    if (scope === "branch") return fixedBranch;
    if (selectedBranchId === "ALL") return undefined;
    return branches.find((branch) => branch.id === selectedBranchId);
  }, [scope, fixedBranch, selectedBranchId, branches]);

  const effectiveScopeForCard4: AnalyticsScope = scope === "chain" && selectedBranchId === "ALL" ? "chain" : "branch";
  const showBranchComparison = scope === "chain" && selectedBranchId === "ALL";
  const scopeLabel = activeBranchObj ? `Chi nhánh: ${activeBranchObj.name}` : "Toàn chuỗi nhà hàng";
  const isRefreshing = branchesStatus === "loading" || tableStatus === "loading" || topItemsStatus === "loading" || financialStatus === "loading";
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

          <div className="an-field">
            <label htmlFor="an-group-by">Nhóm theo</label>
            <select
              id="an-group-by"
              className="an-select"
              value={groupBy}
              onChange={(event) => setGroupBy(event.target.value as AnalyticsGroupBy)}
            >
              {ANALYTICS_GROUP_OPTIONS.map(({ key, label }) => (
                <option key={key} value={key}>{label}</option>
              ))}
            </select>
          </div>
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
              Múi giờ: <strong>{effectiveTimezone}</strong> · Tiền tệ: <strong>{currency}</strong>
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

      {/* SECTION D: REVENUE HEATMAP */}
      <HourHeatmap
        timezone={effectiveTimezone}
        currency={currency}
        status={financialStatus}
        data={heatmapData}
        errorMessage={financialError}
        onRetry={handleRefresh}
        onSelectCell={setSelectedHeatmapCell}
      />

      {/* SECTION E: TABLE OPERATIONS + PAYMENT MIX */}
      <div className="an-grid-equal">
        <ReportOperationsCard
          liveStatus={tableStatus}
          liveData={tableSummary}
          liveError={tableError}
          partialFailedBranchesCount={failedSnapshotBranchIds.length}
          onRetryLive={handleRefresh}
          historicalData={historicalOperations}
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
          items={branchComparisonItems}
          errorMessage={branchesStatus === "error" ? branchesError : financialError}
          onRetry={handleRefresh}
        />
      )}

      {/* SECTION G: EXPORT DIALOG & CELL PAYMENTS DIALOG */}
      <ReportExportDialog
        open={exportOpen}
        canExport={canExport}
        scopeLabel={scopeLabel}
        dateRange={dateRange}
        groupBy={groupBy}
        timezone={effectiveTimezone}
        currency={currency}
        financialData={financialData}
        revenueTrendData={revenueTrendData}
        paymentMixData={paymentMixData}
        branchSummary={branchSummary}
        tableSummary={tableSummary}
        branchItems={showBranchComparison ? branchComparisonItems : undefined}
        operations={historicalOperations}
        topItems={topItems}
        onClose={() => setExportOpen(false)}
        onExported={onNotice}
      />

      <ReportCellPaymentsDialog
        cell={selectedHeatmapCell}
        currency={currency}
        timezone={effectiveTimezone}
        payments={cellPayments}
        loading={cellPaymentsLoading}
        error={cellPaymentsError}
        onRetry={() => setCellPaymentsRetryTick((tick) => tick + 1)}
        onClose={() => setSelectedHeatmapCell(null)}
      />
    </div>
  );
}
