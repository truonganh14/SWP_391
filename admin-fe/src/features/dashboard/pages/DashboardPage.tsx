import {
  ArrowDownRight, ArrowRight, ArrowUpRight, Building2, CalendarDays, ChartNoAxesCombined,
  CircleDollarSign, ReceiptText, RefreshCw, ShoppingBag, Utensils,
} from "lucide-react";
import { Link } from "react-router-dom";
import { pages } from "../../../app/navigation";

const quickActions = [
  { path: "/dashboard/tables", title: "Bàn & Đơn hàng", description: "Xem tình trạng bàn.", tint: "terracotta" },
  { path: "/kds", title: "Màn hình bếp", description: "Theo dõi món đang nấu.", tint: "sand" },
  { path: "/menu", title: "Thực đơn gốc", description: "Cập nhật món và giá.", tint: "olive" },
  { path: "/payment-settings", title: "Cấu hình thanh toán", description: "Tài khoản nhận tiền, Casso.", tint: "sand" },
];

const summary = [
  { label: "Doanh thu hôm nay", value: "0 ₫", icon: CircleDollarSign },
  { label: "Đơn hàng hôm nay", value: "0", icon: ShoppingBag },
  { label: "Giá trị đơn trung bình", value: "0 ₫", icon: ReceiptText },
  { label: "Chi nhánh hoạt động", value: "0", icon: Building2 },
];

const dateFormatter = new Intl.DateTimeFormat("vi-VN", { dateStyle: "full" });

export default function DashboardPage({ name }: { name?: string }) {
  return (
    <>
      <section className="welcome">
        <div>
          <h1>Bảng điều khiển</h1>
          <p className="greeting">Xin chào{name ? `, ${name}` : ""}!</p>
          <p className="welcome-date"><CalendarDays size={16} /> {dateFormatter.format(new Date())}</p>
        </div>
        <Link to="/reports" className="button welcome-action">Xem báo cáo chi tiết <ArrowUpRight size={17} /></Link>
      </section>

      <section className="dashboard-section" aria-labelledby="quick-actions">
        <h2 id="quick-actions">Thao tác nhanh</h2>
        <div className="card-grid">
          {quickActions.map(({ path, title, description, tint }) => {
            const Icon = pages.find((item) => item.path === path)?.icon ?? ArrowRight;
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
            <p id="report-status">Dữ liệu báo cáo chưa được kết nối.</p>
          </div>
          <button className="button refresh-button" type="button" disabled aria-describedby="report-status">
            <RefreshCw size={15} /> Làm mới
          </button>
        </div>
        <div className="card-grid">
          {summary.map(({ label, value, icon: Icon }) => (
            <article className="surface stat-card" key={label}>
              <span className="stat-label">{label}</span>
              <span className="tile-icon"><Icon size={18} /></span>
              <strong>{value}</strong>
            </article>
          ))}
        </div>
      </section>

      <section className="analytics-grid" aria-label="Phân tích hoạt động">
        <article className="surface analytics-card analytics-revenue">
          <h2>Xu hướng doanh thu</h2>
          <div className="analytics-empty chart-empty">
            <span className="tile-icon"><ChartNoAxesCombined size={24} /></span>
            <p>Chưa có dữ liệu doanh thu</p>
          </div>
        </article>
        <article className="surface analytics-card">
          <h2>Món bán chạy</h2>
          <div className="analytics-empty">
            <span className="tile-icon olive"><Utensils size={22} /></span>
            <p>Chưa có dữ liệu món bán chạy</p>
          </div>
        </article>
        <article className="surface analytics-card">
          <h2>Doanh thu chi nhánh hôm nay</h2>
          <div className="analytics-empty">
            <span className="tile-icon sand"><ArrowDownRight size={22} /></span>
            <p>Chưa có dữ liệu theo chi nhánh</p>
          </div>
        </article>
      </section>
    </>
  );
}
