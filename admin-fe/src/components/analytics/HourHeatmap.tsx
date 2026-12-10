import { Flame, Globe } from "lucide-react";
import { formatCurrency, HEATMAP_DAYS, HEATMAP_HOURS } from "../../analytics";
import type { HeatmapCell, HeatmapData, SectionStatus } from "../../analytics";
import AnalyticsSectionShell from "./AnalyticsSectionShell";

interface Props {
  timezone: string;
  currency: string;
  status: SectionStatus;
  data?: HeatmapData | null;
  errorMessage?: string;
  onRetry?: () => void;
  onSelectCell?: (cell: HeatmapCell) => void;
}

const HEATMAP_PALETTE = ["#f8f4ef", "#fde4d4", "#f7bfa0", "#e58454", "#c14618"] as const;

function colorForRevenue(revenue: number, maxRevenue: number): { bg: string; text: string } {
  if (revenue <= 0 || maxRevenue <= 0) return { bg: HEATMAP_PALETTE[0], text: "#6e6258" };
  const ratio = revenue / maxRevenue;
  if (ratio < 0.25) return { bg: HEATMAP_PALETTE[1], text: "#5c240d" };
  if (ratio < 0.5) return { bg: HEATMAP_PALETTE[2], text: "#5c240d" };
  if (ratio < 0.75) return { bg: HEATMAP_PALETTE[3], text: "#ffffff" };
  return { bg: HEATMAP_PALETTE[4], text: "#ffffff" };
}

export default function HourHeatmap({
  timezone,
  currency,
  status,
  data,
  errorMessage,
  onRetry,
  onSelectCell,
}: Props) {
  const cellMap = new Map<string, HeatmapCell>();
  if (data) {
    for (const cell of data.cells) {
      cellMap.set(`${cell.dayIndex}-${cell.hour}`, cell);
    }
  }

  return (
    <AnalyticsSectionShell
      title="Doanh thu theo khung giờ"
      subtitle="Theo thứ trong tuần và giờ thanh toán"
      icon={<Flame size={17} aria-hidden="true" />}
      badge={
        <span className="an-badge">
          <Globe size={12} aria-hidden="true" /> {timezone}
        </span>
      }
      status={status}
      errorMessage={errorMessage}
      pendingTitle="Chưa có API bản đồ nhiệt doanh thu (WF5)"
      pendingMessage={`Backend chưa cung cấp ma trận doanh thu theo ngày/giờ và chi tiết hóa đơn theo khung giờ (múi giờ nhà hàng: ${timezone}).`}
      onRetry={onRetry}
    >
      {data && (
        <>
          <div className="an-heatmap-scroll">
            <div className="an-heatmap-grid" role="grid" aria-label="Bản đồ nhiệt doanh thu theo thứ và giờ">
              <div />
              {HEATMAP_HOURS.map((hour) => (
                <div key={hour} className="an-hm-hour">{String(hour).padStart(2, "0")}h</div>
              ))}

              {HEATMAP_DAYS.map((dayLabel, dayIndex) => (
                <div key={dayLabel} style={{ display: "contents" }}>
                  <div className="an-hm-day">{dayLabel}</div>
                  {HEATMAP_HOURS.map((hour) => {
                    const cell = cellMap.get(`${dayIndex}-${hour}`) ?? {
                      dayIndex,
                      hour,
                      revenue: 0,
                      orders: 0,
                    };
                    const colors = colorForRevenue(cell.revenue, data.maxRevenue);
                    const clickable = cell.orders > 0 && Boolean(onSelectCell);
                    const label = `${dayLabel} ${String(hour).padStart(2, "0")}:00 · ${formatCurrency(cell.revenue, currency)} (${cell.orders} hóa đơn)`;
                    return (
                      <button
                        key={`${dayIndex}-${hour}`}
                        type="button"
                        disabled={!clickable}
                        className={`an-hm-cell${clickable ? " clickable" : ""}`}
                        style={{ backgroundColor: colors.bg, color: colors.text }}
                        title={label}
                        aria-label={label}
                        onClick={() => clickable && onSelectCell?.(cell)}
                      >
                        {cell.orders > 0 ? cell.orders : ""}
                      </button>
                    );
                  })}
                </div>
              ))}
            </div>
          </div>

          <div className="an-hm-legend">
            <div>
              {data.peakLabel ? (
                <span>
                  Giờ cao điểm: <strong>{data.peakLabel}</strong> ({formatCurrency(data.peakRevenue, currency)})
                </span>
              ) : (
                <span>Chưa xác định giờ cao điểm trong kỳ.</span>
              )}
            </div>
            <div className="an-hm-scale">
              <span>Thấp</span>
              <span className="an-hm-swatches" aria-hidden="true">
                {HEATMAP_PALETTE.map((swatch) => (
                  <span key={swatch} className="an-hm-swatch" style={{ backgroundColor: swatch }} />
                ))}
              </span>
              <span>Cao</span>
            </div>
          </div>
        </>
      )}
    </AnalyticsSectionShell>
  );
}
