import {
  AlertTriangle, ArrowRight, ArrowUpRight, Building2, CalendarDays, ChartNoAxesCombined,
  CircleDollarSign, ReceiptText, RefreshCw, ShoppingBag, Utensils,
} from "lucide-react";
import { useCallback, useEffect, useEffectEvent, useMemo, useState } from "react";
import { Link } from "react-router-dom";
import { pages } from "@/app/navigation";
import {
  branchAnalyticsPath,
  buildRevenueTrendData,
  buildTodayBranchRevenueItems,
  chainAnalyticsPath,
  computePercentChange,
  computePresetDateRange,
  DEFAULT_CURRENCY,
  formatCurrency,
  formatDisplayDate,
  formatPercentDelta,
  resolveTimezone,
  summarizeBranches,
  todayInTimezone,
} from "@/features/analytics/analytics";
import type { TopSellingItem } from "@/features/analytics/analytics";
import { groupBranchRevenue, paymentAnalyticsService } from "@/features/analytics/api/branchAnalytics";
import type { PaymentAnalyticsReport } from "@/features/analytics/api/branchAnalytics";
import { BranchApiError, branchErrorMessage, branchService } from "@/features/branches/branch";
import type { Branch } from "@/features/branches/branch";
import { MenuApiError, menuService } from "@/features/menu/menuService";
import type { RestaurantProfile } from "@/features/restaurant/restaurant";
import { tablesDiagramPath } from "@/features/tables/tableStatus";
import "./dashboard.css";

export interface DashboardPageProps {
  name?: string;
  token?: string;
  restaurant?: RestaurantProfile;
  dashboardPath?: string;
  onExpired?: () => void;
}

type LoadStatus = "loading" | "ready" | "error";

function DeltaBadge({ value }: { value: number | null }) {
  if (value == null || !Number.isFinite(value)) {
    return <span className="dash-delta dash-delta-neutral">— so với hôm qua</span>;
  }
  const cls = value > 0 ? "dash-delta-up" : value < 0 ? "dash-delta-down" : "dash-delta-neutral";
  return <span className={`dash-delta ${cls}`}>{formatPercentDelta(value)} so với hôm qua</span>;
}

export default function DashboardPage({
  name,
  token,
  restaurant,
  dashboardPath = "/dashboard",
  onExpired,
}: DashboardPageProps) {
  const timezone = resolveTimezone(restaurant?.settings?.timezone);
  const currency = restaurant?.settings?.currency?.trim() || DEFAULT_CURRENCY;
  const reportsHref = chainAnalyticsPath(dashboardPath);

  const [refreshTick, setRefreshTick] = useState(0);
  const [lastUpdated, setLastUpdated] = useState<Date | null>(null);
  const [hoveredIndex, setHoveredIndex] = useState<number | null>(null);

  const [branches, setBranches] = useState<Branch<unknown>[]>([]);
  const [branchesStatus, setBranchesStatus] = useState<LoadStatus>(token ? "loading" : "ready");
  const [branchesError, setBranchesError] = useState("");

  const [analytics7d, setAnalytics7d] = useState<PaymentAnalyticsReport | null>(null);
  const [analyticsToday, setAnalyticsToday] = useState<PaymentAnalyticsReport | null>(null);
  const [analyticsStatus, setAnalyticsStatus] = useState<LoadStatus>(token ? "loading" : "ready");
  const [analyticsError, setAnalyticsError] = useState("");

  const [topItems, setTopItems] = useState<TopSellingItem[]>([]);
  const [topItemsStatus, setTopItemsStatus] = useState<LoadStatus>(token ? "loading" : "ready");
  const [topItemsError, setTopItemsError] = useState("");

  const expire = useEffectEvent(() => onExpired?.());

  const dateRange7d = useMemo(() => computePresetDateRange("7d", timezone), [timezone, refreshTick]);
  const todayIso = useMemo(() => todayInTimezone(timezone), [timezone, refreshTick]);

  const dateLabel = useMemo(() => {
    try {
      return new Intl.DateTimeFormat("vi-VN", { dateStyle: "full", timeZone: timezone }).format(new Date());
    } catch {
      return new Intl.DateTimeFormat("vi-VN", { dateStyle: "full" }).format(new Date());
    }
  }, [timezone]);

  const updatedLabel = useMemo(() => {
    if (!lastUpdated) return "";
    try {
      return new Intl.DateTimeFormat("vi-VN", {
        hour: "2-digit",
        minute: "2-digit",
        timeZone: timezone,
      }).format(lastUpdated);
    } catch {
      return lastUpdated.toLocaleTimeString("vi-VN", { hour: "2-digit", minute: "2-digit" });
    }
  }, [lastUpdated, timezone]);

  const quickActions = useMemo(() => [
    { path: tablesDiagramPath(dashboardPath), iconPath: "/dashboard/tables", title: "Bàn & Đơn hàng", description: "Xem tình trạng bàn.", tint: "terracotta" },
    { path: "/kds", iconPath: "/kds", title: "Màn hình bếp", description: "Theo dõi món đang nấu.", tint: "sand" },
    { path: "/menu", iconPath: "/menu", title: "Thực đơn gốc", description: "Cập nhật món và giá.", tint: "olive" },
    { path: "/payment-settings", iconPath: "/payment-settings", title: "Cấu hình thanh toán", description: "Tài khoản nhận tiền, Casso.", tint: "sand" },
  ], [dashboardPath]);

  const handleRefresh = useCallback(() => {
    setRefreshTick((tick) => tick + 1);
  }, []);

  // 1. Fetch chain branches (WF2)
  useEffect(() => {
    if (!token) {
      setBranches([]);
      setBranchesStatus("ready");
      return;
    }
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
      setBranchesStatus("ready");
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
  }, [token, restaurant?.id, refreshTick]);

  // 2. Fetch 7-day + today financial analytics (WF5)
  useEffect(() => {
    if (!token) {
      setAnalytics7d(null);
      setAnalyticsToday(null);
      setAnalyticsStatus("ready");
      return;
    }
    const controller = new AbortController();
    setAnalyticsStatus("loading");
    setAnalyticsError("");

    void Promise.all([
      paymentAnalyticsService.report(token, controller.signal, { from: dateRange7d.from, to: dateRange7d.to }),
      paymentAnalyticsService.report(token, controller.signal, { from: todayIso, to: todayIso }),
    ]).then(([report7d, reportToday]) => {
      if (controller.signal.aborted) return;
      setAnalytics7d(report7d);
      setAnalyticsToday(reportToday);
      setAnalyticsStatus("ready");
      setLastUpdated(new Date());
    }).catch((failure: unknown) => {
      if (controller.signal.aborted) return;
      if (failure instanceof BranchApiError && failure.status === 401) {
        expire();
        return;
      }
      setAnalytics7d(null);
      setAnalyticsToday(null);
      setAnalyticsStatus("error");
      setAnalyticsError(branchErrorMessage(failure));
    });

    return () => controller.abort();
  }, [token, dateRange7d.from, dateRange7d.to, todayIso, refreshTick]);

  // 3. Fetch top-5 selling items over last 7 days (WF3)
  useEffect(() => {
    if (!token) {
      setTopItems([]);
      setTopItemsStatus("ready");
      return;
    }
    const controller = new AbortController();
    setTopItemsStatus("loading");
    setTopItemsError("");

    void menuService.getTopSellingItems(
      token,
      { from: dateRange7d.from, to: dateRange7d.to, limit: 5 },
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
      setTopItemsStatus("ready");
    }).catch((failure: unknown) => {
      if (controller.signal.aborted) return;
      if (failure instanceof MenuApiError && failure.status === 401) {
        expire();
        return;
      }
      setTopItems([]);
      setTopItemsStatus("error");
      setTopItemsError(
        failure instanceof Error && failure.message ? failure.message : "Không thể tải món bán chạy.",
      );
    });

    return () => controller.abort();
  }, [token, dateRange7d.from, dateRange7d.to, refreshTick]);

  const branchSummary = useMemo(() => summarizeBranches(branches), [branches]);

  const kpi = useMemo(() => {
    const todayRev = analytics7d?.today?.revenue ?? 0;
    const yesterdayRev = analytics7d?.yesterday?.revenue ?? 0;
    const todayOrders = analytics7d?.today?.payments ?? 0;
    const yesterdayOrders = analytics7d?.yesterday?.payments ?? 0;
    const todayAov = todayOrders > 0 ? Math.round(todayRev / todayOrders) : 0;
    const periodOrders = analytics7d?.totals?.payments ?? 0;
    const periodRev = analytics7d?.totals?.revenue ?? 0;
    const periodAov = periodOrders > 0 ? Math.round(periodRev / periodOrders) : 0;

    return {
      revenueToday: todayRev,
      revenueChange: computePercentChange(todayRev, yesterdayRev),
      ordersToday: todayOrders,
      ordersChange: computePercentChange(todayOrders, yesterdayOrders),
      averageOrderValue: todayAov,
      periodAov,
    };
  }, [analytics7d]);

  const revenueTrend = useMemo(() => {
    if (!analytics7d) return null;
    const points = groupBranchRevenue(
      { from: analytics7d.from, to: analytics7d.to, daily: analytics7d.daily ?? {} },
      "day",
    );
    return buildRevenueTrendData({
      totals: analytics7d.totals ?? { revenue: 0, payments: 0 },
      previousTotals: analytics7d.previousTotals ?? { revenue: 0, payments: 0 },
      points,
    });
  }, [analytics7d]);

  const todayBranchItems = useMemo(
    () => buildTodayBranchRevenueItems(branches, analyticsToday?.branches),
    [branches, analyticsToday],
  );
  const todayBranchTotal = useMemo(
    () => todayBranchItems.reduce((sum, item) => sum + item.revenue, 0),
    [todayBranchItems],
  );
  const maxBranchRev = Math.max(1, ...todayBranchItems.map((item) => item.revenue));
  const maxItemQty = Math.max(1, ...topItems.map((item) => item.quantity));

  const isRefreshing = branchesStatus === "loading" || analyticsStatus === "loading" || topItemsStatus === "loading";

  // SVG chart dimensions
  const points = revenueTrend?.points ?? [];
  const maxChartVal = Math.max(1, ...points.map((point) => point.revenue));
  const hovered = hoveredIndex != null ? points[hoveredIndex] : null;
  const chartW = 520;
  const chartH = 160;
  const padX = 24;
  const padY = 18;
  const innerW = chartW - padX * 2;
  const innerH = chartH - padY * 2;
  const polylinePoints = points.map((point, index) => {
    const x = padX + (points.length > 1 ? (index / (points.length - 1)) * innerW : innerW / 2);
    const y = padY + innerH * (1 - point.revenue / maxChartVal);
    return `${x},${y}`;
  }).join(" ");

  return (
    <>
      <section className="welcome">
        <div>
          <h1>Bảng điều khiển{restaurant?.name ? ` · ${restaurant.name}` : ""}</h1>
          <p className="greeting">Xin chào{name ? `, ${name}` : ""}!</p>
          <p className="welcome-date"><CalendarDays size={16} /> {dateLabel}</p>
        </div>
        <Link to={reportsHref} className="button welcome-action">Xem báo cáo chi tiết <ArrowUpRight size={17} /></Link>
      </section>

      <section className="dashboard-section" aria-labelledby="quick-actions">
        <h2 id="quick-actions">Thao tác nhanh</h2>
        <div className="card-grid">
          {quickActions.map(({ path, iconPath, title, description, tint }) => {
            const Icon = pages.find((item) => item.path === iconPath)?.icon ?? ArrowRight;
            return (
              <Link to={path} key={path} className="surface quick-card">
                <span className={`tile-icon ${tint}`}><Icon size={20} /></span>
                <span className="quick-text"><strong>{title}</strong><small>{description}</small></span>
                <ArrowUpRight className="quick-arrow" size={16} aria-hidden="true" />
              </Link>
            );
          })}
        </div>
      </section>

      <section className="dashboard-section" aria-labelledby="summary-title">
        <div className="section-heading">
          <div>
            <h2 id="summary-title">Tổng quan chuỗi</h2>
            <p id="report-status">
              {!token
                ? "Đăng nhập tài khoản chủ nhà hàng để xem số liệu."
                : isRefreshing
                  ? "Đang đồng bộ số liệu toàn chuỗi..."
                  : analyticsStatus === "error"
                    ? analyticsError || "Không thể tải số liệu doanh thu."
                    : `Kỳ 7 ngày: ${formatDisplayDate(dateRange7d.from)} – ${formatDisplayDate(dateRange7d.to)}${updatedLabel ? ` · Cập nhật lúc ${updatedLabel}` : ""}`}
            </p>
          </div>
          <button
            className="button refresh-button"
            type="button"
            onClick={handleRefresh}
            disabled={!token || isRefreshing}
            aria-describedby="report-status"
          >
            <RefreshCw size={15} className={isRefreshing ? "dash-spin" : undefined} /> Làm mới
          </button>
        </div>

        <div className="card-grid">
          {/* 1. Doanh thu hôm nay */}
          <article className="surface stat-card">
            <span className="stat-label">Doanh thu hôm nay</span>
            <span className="tile-icon"><CircleDollarSign size={18} /></span>
            {analyticsStatus === "loading" ? (
              <>
                <div className="dash-skeleton" />
                <div className="dash-skeleton dash-skeleton-sm" />
              </>
            ) : analyticsStatus === "error" ? (
              <>
                <strong>—</strong>
                <div className="dash-stat-meta">{analyticsError || "Lỗi tải dữ liệu"}</div>
              </>
            ) : (
              <>
                <strong>{formatCurrency(kpi.revenueToday, currency)}</strong>
                <div className="dash-stat-meta"><DeltaBadge value={kpi.revenueChange} /></div>
              </>
            )}
          </article>

          {/* 2. Đơn hàng hôm nay */}
          <article className="surface stat-card">
            <span className="stat-label">Đơn hàng hôm nay</span>
            <span className="tile-icon"><ShoppingBag size={18} /></span>
            {analyticsStatus === "loading" ? (
              <>
                <div className="dash-skeleton" />
                <div className="dash-skeleton dash-skeleton-sm" />
              </>
            ) : analyticsStatus === "error" ? (
              <>
                <strong>—</strong>
                <div className="dash-stat-meta">{analyticsError || "Lỗi tải dữ liệu"}</div>
              </>
            ) : (
              <>
                <strong>{kpi.ordersToday.toLocaleString("vi-VN")}</strong>
                <div className="dash-stat-meta"><DeltaBadge value={kpi.ordersChange} /></div>
              </>
            )}
          </article>

          {/* 3. Giá trị đơn trung bình */}
          <article className="surface stat-card">
            <span className="stat-label">Giá trị đơn trung bình</span>
            <span className="tile-icon"><ReceiptText size={18} /></span>
            {analyticsStatus === "loading" ? (
              <>
                <div className="dash-skeleton" />
                <div className="dash-skeleton dash-skeleton-sm" />
              </>
            ) : analyticsStatus === "error" ? (
              <>
                <strong>—</strong>
                <div className="dash-stat-meta">{analyticsError || "Lỗi tải dữ liệu"}</div>
              </>
            ) : (
              <>
                <strong>{formatCurrency(kpi.averageOrderValue, currency)}</strong>
                <div className="dash-stat-meta">
                  {kpi.ordersToday > 0
                    ? "Trên hóa đơn thanh toán hôm nay"
                    : `TB 7 ngày: ${formatCurrency(kpi.periodAov, currency)}`}
                </div>
              </>
            )}
          </article>

          {/* 4. Chi nhánh hoạt động */}
          <article className="surface stat-card">
            <span className="stat-label">Chi nhánh hoạt động</span>
            <span className="tile-icon"><Building2 size={18} /></span>
            {branchesStatus === "loading" ? (
              <>
                <div className="dash-skeleton" />
                <div className="dash-skeleton dash-skeleton-sm" />
              </>
            ) : branchesStatus === "error" ? (
              <>
                <strong>—</strong>
                <div className="dash-stat-meta">{branchesError || "Lỗi tải chi nhánh"}</div>
              </>
            ) : (
              <>
                <strong>{branchSummary.activeBranches} / {branchSummary.totalBranches}</strong>
                <div className="dash-stat-meta">
                  {branchSummary.totalBranches === 0
                    ? "Chưa có chi nhánh"
                    : branchSummary.inactiveBranches > 0
                      ? `${branchSummary.inactiveBranches} chi nhánh đang tắt`
                      : "Tất cả chi nhánh đang mở"}
                </div>
              </>
            )}
          </article>
        </div>
      </section>

      <section className="analytics-grid" aria-label="Phân tích hoạt động">
        {/* Card 1: Xu hướng doanh thu 7 ngày */}
        <article className="surface analytics-card analytics-revenue">
          <div className="dash-card-head">
            <div>
              <h2>Xu hướng doanh thu</h2>
              <p className="dash-card-sub">7 ngày gần nhất ({formatDisplayDate(dateRange7d.from)} – {formatDisplayDate(dateRange7d.to)})</p>
            </div>
            <Link to={reportsHref} className="dash-inline-link">Chi tiết <ArrowUpRight size={14} /></Link>
          </div>

          {analyticsStatus === "loading" ? (
            <div className="dash-list">
              <div className="dash-skeleton" />
              <div className="dash-skeleton" style={{ height: 110 }} />
            </div>
          ) : analyticsStatus === "error" ? (
            <div className="dash-error-box" role="alert">
              <AlertTriangle size={18} />
              <span>{analyticsError || "Không thể tải xu hướng doanh thu."}</span>
              <button type="button" className="button button-small" onClick={handleRefresh}>
                <RefreshCw size={13} /> Thử lại
              </button>
            </div>
          ) : !revenueTrend || revenueTrend.paidOrders === 0 ? (
            <div className="analytics-empty chart-empty">
              <span className="tile-icon"><ChartNoAxesCombined size={24} /></span>
              <p>Chưa có hóa đơn thanh toán trong 7 ngày qua</p>
            </div>
          ) : (
            <>
              <div className="dash-mini-stats">
                <div className="dash-mini-stat">
                  <span>Tổng 7 ngày</span>
                  <strong>{formatCurrency(revenueTrend.totalRevenue, currency)}</strong>
                </div>
                <div className="dash-mini-stat">
                  <span>Hóa đơn</span>
                  <strong>{revenueTrend.paidOrders.toLocaleString("vi-VN")}</strong>
                </div>
                <div className="dash-mini-stat">
                  <span>So với 7 ngày trước</span>
                  <strong>{formatPercentDelta(revenueTrend.changePercent)}</strong>
                </div>
              </div>

              <div className="dash-chart-wrap" onMouseLeave={() => setHoveredIndex(null)}>
                <svg className="dash-chart-svg" viewBox={`0 0 ${chartW} ${chartH}`} role="img" aria-label="Biểu đồ doanh thu 7 ngày gần nhất">
                  {[0, 0.5, 1].map((ratio) => {
                    const y = padY + innerH * (1 - ratio);
                    return (
                      <line
                        key={ratio}
                        x1={padX}
                        y1={y}
                        x2={chartW - padX}
                        y2={y}
                        stroke="#efe6dc"
                        strokeDasharray="3 3"
                      />
                    );
                  })}
                  <polyline
                    fill="none"
                    stroke="#C14618"
                    strokeWidth="2.6"
                    strokeLinejoin="round"
                    strokeLinecap="round"
                    points={polylinePoints}
                  />
                  {points.map((point, index) => {
                    const x = padX + (points.length > 1 ? (index / (points.length - 1)) * innerW : innerW / 2);
                    const y = padY + innerH * (1 - point.revenue / maxChartVal);
                    return (
                      <g
                        key={point.key}
                        tabIndex={0}
                        aria-label={`${point.label} · ${formatCurrency(point.revenue, currency)}`}
                        onMouseEnter={() => setHoveredIndex(index)}
                        onFocus={() => setHoveredIndex(index)}
                        onBlur={() => setHoveredIndex(null)}
                      >
                        <rect
                          x={x - innerW / Math.max(points.length, 7) / 2}
                          y={padY}
                          width={innerW / Math.max(points.length, 7)}
                          height={innerH}
                          fill="transparent"
                        />
                        <circle
                          cx={x}
                          cy={y}
                          r={hoveredIndex === index ? 5.5 : 3.8}
                          fill="#C14618"
                          stroke="#fff"
                          strokeWidth="2"
                        />
                        <text x={x} y={chartH - 2} textAnchor="middle" fontSize="10" fill="#6E6258">
                          {point.label}
                        </text>
                      </g>
                    );
                  })}
                </svg>

                {hovered && (
                  <div className="dash-tooltip" role="status">
                    <strong>{hovered.label}</strong>
                    <span>{formatCurrency(hovered.revenue, currency)} · {hovered.orders} đơn</span>
                  </div>
                )}
              </div>
            </>
          )}
        </article>

        {/* Card 2: Món bán chạy */}
        <article className="surface analytics-card">
          <div className="dash-card-head">
            <div>
              <h2>Món bán chạy</h2>
              <p className="dash-card-sub">Top 5 trong 7 ngày gần nhất</p>
            </div>
            <Link to={reportsHref} className="dash-inline-link">Tất cả <ArrowUpRight size={14} /></Link>
          </div>

          {topItemsStatus === "loading" ? (
            <div className="dash-list">
              <div className="dash-skeleton" />
              <div className="dash-skeleton" />
              <div className="dash-skeleton" />
            </div>
          ) : topItemsStatus === "error" ? (
            <div className="dash-error-box" role="alert">
              <AlertTriangle size={18} />
              <span>{topItemsError || "Không thể tải món bán chạy."}</span>
              <button type="button" className="button button-small" onClick={handleRefresh}>
                <RefreshCw size={13} /> Thử lại
              </button>
            </div>
          ) : topItems.length === 0 ? (
            <div className="analytics-empty">
              <span className="tile-icon olive"><Utensils size={22} /></span>
              <p>Chưa có dữ liệu món bán chạy trong 7 ngày qua</p>
            </div>
          ) : (
            <div className="dash-list">
              {topItems.map((item, index) => (
                <div className="dash-list-item" key={item.itemId}>
                  <div className="dash-list-row">
                    <span className="dash-list-title">
                      <span className="dash-rank">#{index + 1}</span>
                      <span title={item.name}>{item.name}</span>
                    </span>
                    <span className="dash-list-val">
                      <span>{item.quantity} phần</span>
                      <strong>{formatCurrency(item.revenue, currency)}</strong>
                    </span>
                  </div>
                  <div className="dash-bar-track">
                    <div
                      className="dash-bar-fill"
                      style={{ width: `${Math.round((item.quantity / maxItemQty) * 100)}%` }}
                    />
                  </div>
                </div>
              ))}
            </div>
          )}
        </article>

        {/* Card 3: Doanh thu chi nhánh hôm nay */}
        <article className="surface analytics-card">
          <div className="dash-card-head">
            <div>
              <h2>Doanh thu chi nhánh hôm nay</h2>
              <p className="dash-card-sub">{formatDisplayDate(todayIso)}</p>
            </div>
            <Link to={reportsHref} className="dash-inline-link">So sánh <ArrowUpRight size={14} /></Link>
          </div>

          {branchesStatus === "loading" || analyticsStatus === "loading" ? (
            <div className="dash-list">
              <div className="dash-skeleton" />
              <div className="dash-skeleton" />
              <div className="dash-skeleton" />
            </div>
          ) : branchesStatus === "error" || analyticsStatus === "error" ? (
            <div className="dash-error-box" role="alert">
              <AlertTriangle size={18} />
              <span>{analyticsError || branchesError || "Không thể tải doanh thu chi nhánh."}</span>
              <button type="button" className="button button-small" onClick={handleRefresh}>
                <RefreshCw size={13} /> Thử lại
              </button>
            </div>
          ) : todayBranchItems.length === 0 ? (
            <div className="analytics-empty">
              <span className="tile-icon sand"><Building2 size={22} /></span>
              <p>Chưa có chi nhánh nào trong chuỗi</p>
            </div>
          ) : (
            <>
              <div className="dash-list">
                {todayBranchItems.slice(0, 5).map((item) => (
                  <Link
                    key={item.branchId}
                    to={branchAnalyticsPath(dashboardPath, item.branchId)}
                    className="dash-branch-link"
                  >
                    <div className="dash-list-row">
                      <span className="dash-list-title">
                        <i className="dash-dot" style={{ background: item.color }} />
                        <span title={item.branchName}>{item.branchName}</span>
                        {!item.isActive && <em className="dash-pill-muted">Đã tắt</em>}
                      </span>
                      <span className="dash-list-val">
                        <span>{item.orders} đơn</span>
                        <strong>{formatCurrency(item.revenue, currency)}</strong>
                      </span>
                    </div>
                    <div className="dash-bar-track">
                      <div
                        className="dash-bar-fill"
                        style={{
                          width: `${item.revenue > 0 ? Math.max(4, Math.round((item.revenue / maxBranchRev) * 100)) : 0}%`,
                          background: item.color,
                        }}
                      />
                    </div>
                  </Link>
                ))}
              </div>
              <div className="dash-card-foot">
                <span>Tổng hôm nay ({todayBranchItems.length} chi nhánh)</span>
                <strong>{formatCurrency(todayBranchTotal, currency)}</strong>
              </div>
            </>
          )}
        </article>
      </section>
    </>
  );
}
