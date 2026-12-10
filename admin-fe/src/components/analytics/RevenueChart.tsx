import { BarChart3, TrendingUp } from "lucide-react";
import { useState } from "react";
import { formatCurrency, formatPercentDelta } from "../../analytics";
import type { AnalyticsGroupBy, RevenueTrendData, SectionStatus } from "../../analytics";
import AnalyticsSectionShell from "./AnalyticsSectionShell";

interface Props {
  groupBy: AnalyticsGroupBy;
  currency: string;
  status: SectionStatus;
  data?: RevenueTrendData | null;
  errorMessage?: string;
  onRetry?: () => void;
  branchView?: boolean;
}

export default function RevenueChart({
  groupBy,
  currency,
  status,
  data,
  errorMessage,
  onRetry,
  branchView = false,
}: Props) {
  const [hoveredIndex, setHoveredIndex] = useState<number | null>(null);
  const isLine = groupBy === "day";

  const points = data?.points ?? [];
  const maxVal = Math.max(1, ...points.map((p) => p.revenue));
  const hovered = hoveredIndex != null ? points[hoveredIndex] : null;

  const width = 620;
  const height = 210;
  const padX = 36;
  const padY = 22;
  const chartW = width - padX * 2;
  const chartH = height - padY * 2;

  return (
    <AnalyticsSectionShell
      title="Xu hướng doanh thu"
      subtitle={branchView ? "Theo kỳ đã chọn" : isLine ? "Biểu đồ đường theo ngày (so sánh kỳ trước)" : "Biểu đồ cột theo tuần/tháng (so sánh kỳ trước)"}
      icon={branchView ? undefined : isLine ? <TrendingUp size={17} aria-hidden="true" /> : <BarChart3 size={17} aria-hidden="true" />}
      badge={branchView ? undefined :
        status === "pending_backend"
          ? <span className="an-badge an-badge-pending">Chờ API WF5</span>
          : <span className="an-badge">{isLine ? "LineChart" : "BarChart"}</span>
      }
      status={status}
      errorMessage={errorMessage}
      pendingTitle="Chưa có API xu hướng doanh thu (WF5)"
      pendingMessage="Backend chưa có endpoint thống kê doanh thu hóa đơn đã thanh toán theo ngày/tuần/tháng và so sánh kỳ trước. Không hiển thị số liệu doanh thu giả."
      onRetry={onRetry}
    >
      {data && (
        <>
          <div className="an-mini-stats">
            <div className="an-mini-stat">
              <span>Doanh thu</span>
              <strong>{formatCurrency(data.totalRevenue, currency)}</strong>
            </div>
            <div className="an-mini-stat">
              <span>Hóa đơn</span>
              <strong>{data.paidOrders.toLocaleString("vi-VN")}</strong>
            </div>
            <div className="an-mini-stat">
              <span>Trung bình / hóa đơn</span>
              <strong>{formatCurrency(data.averageOrderValue, currency)}</strong>
            </div>
            {!branchView && <div className="an-mini-stat">
              <span>So với kỳ trước</span>
              <strong>{formatPercentDelta(data.changePercent)}</strong>
            </div>}
          </div>

          {branchView && data.paidOrders === 0 ? (
            <p className="an-chart-empty">Chưa có dữ liệu doanh thu trong kỳ này.</p>
          ) : <div className="an-chart-wrap" onMouseLeave={() => setHoveredIndex(null)}>
            <svg className="an-chart-svg" viewBox={`0 0 ${width} ${height}`} role="img" aria-label="Biểu đồ xu hướng doanh thu">
              {[0, 0.25, 0.5, 0.75, 1].map((ratio) => {
                const y = padY + chartH * (1 - ratio);
                return (
                  <line
                    key={ratio}
                    x1={padX}
                    y1={y}
                    x2={width - padX}
                    y2={y}
                    stroke="#efe6dc"
                    strokeDasharray="3 3"
                  />
                );
              })}

              {isLine ? (
                <>
                  <polyline
                    fill="none"
                    stroke="#C14618"
                    strokeWidth="2.8"
                    strokeLinejoin="round"
                    strokeLinecap="round"
                    points={points.map((point, index) => {
                      const x = padX + (points.length > 1 ? (index / (points.length - 1)) * chartW : chartW / 2);
                      const y = padY + chartH * (1 - point.revenue / maxVal);
                      return `${x},${y}`;
                    }).join(" ")}
                  />
                  {points.map((point, index) => {
                    const x = padX + (points.length > 1 ? (index / (points.length - 1)) * chartW : chartW / 2);
                    const y = padY + chartH * (1 - point.revenue / maxVal);
                    return (
                      <g key={point.key} tabIndex={0} aria-label={`${point.label} · ${formatCurrency(point.revenue, currency)}`}
                        onFocus={() => setHoveredIndex(index)} onBlur={() => setHoveredIndex(null)}
                        onMouseEnter={() => setHoveredIndex(index)}>
                        <rect x={x - chartW / Math.max(points.length, 7) / 2} y={padY}
                          width={chartW / Math.max(points.length, 7)} height={chartH} fill="transparent" />
                        <circle cx={x} cy={y} r={hoveredIndex === index ? 6 : 4} fill="#C14618" stroke="#fff" strokeWidth="2" />
                        {(index % Math.ceil(points.length / 7) === 0 || index === points.length - 1) &&
                          <text x={x} y={height - 4} textAnchor="middle" fontSize="10" fill="#6E6258">
                          {point.label}
                        </text>}
                      </g>
                    );
                  })}
                </>
              ) : (
                points.map((point, index) => {
                  const slot = chartW / Math.max(points.length, 1);
                  const barW = Math.min(38, slot * 0.6);
                  const x = padX + index * slot + (slot - barW) / 2;
                  const barH = Math.max(2, (point.revenue / maxVal) * chartH);
                  const y = padY + chartH - barH;
                  return (
                    <g key={point.key} tabIndex={0} aria-label={`${point.label} · ${formatCurrency(point.revenue, currency)}`}
                      onFocus={() => setHoveredIndex(index)} onBlur={() => setHoveredIndex(null)}
                      onMouseEnter={() => setHoveredIndex(index)}>
                      <rect x={padX + index * slot} y={padY} width={slot} height={chartH} fill="transparent" />
                      <rect
                        x={x}
                        y={y}
                        width={barW}
                        height={barH}
                        rx="6"
                        fill={hoveredIndex === index ? "#9E350F" : "#C14618"}
                      />
                      <text x={x + barW / 2} y={height - 4} textAnchor="middle" fontSize="10" fill="#6E6258">
                        {point.label}
                      </text>
                    </g>
                  );
                })
              )}
            </svg>

            {hovered && (
              <div className="an-tooltip" role="status">
                <strong>{hovered.label}</strong>
                <span>Doanh thu: {formatCurrency(hovered.revenue, currency)}</span>
                <span>Số đơn: {hovered.orders.toLocaleString("vi-VN")}</span>
              </div>
            )}
          </div>}
        </>
      )}
    </AnalyticsSectionShell>
  );
}
