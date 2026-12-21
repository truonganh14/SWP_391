import { Check, ChevronsUpDown, PanelLeftClose, PanelLeftOpen, ShieldUser, UtensilsCrossed } from "lucide-react";
import { NavLink } from "react-router-dom";
import { navigationFor } from "./navigation";
import { roleLabels } from "@/shared/auth";
import { useStockBadge } from "@/features/inventory/useInventory";
import type { AdminProfile } from "@/shared/auth";
import { chainAnalyticsPath } from "@/features/analytics/analytics";
import { tablesDiagramPath } from "@/features/tables/tableStatus";
import Dropdown from "@/shared/Dropdown";

interface Props {
  profile?: AdminProfile;
  dashboardPath: string;
  settingsPath: string;
  collapsed?: boolean;
  onNavigate?: () => void;
  onToggle: () => void;
}

export default function Sidebar({ profile, dashboardPath, settingsPath, collapsed = false, onNavigate, onToggle }: Props) {
  const role = profile ? roleLabels[profile.role] : "Chưa đăng nhập";
  const stockBadge = useStockBadge(profile?.id);
  const ToggleIcon = collapsed ? PanelLeftOpen : PanelLeftClose;
  const toggleLabel = onNavigate ? "Đóng menu" : collapsed ? "Mở rộng sidebar" : "Thu gọn sidebar";

  return (
    <div className={`sidebar ${collapsed ? "sidebar-collapsed" : ""}`}>
      <NavLink to={dashboardPath} className="brand" onClick={onNavigate} aria-label="DineAura – Dashboard">
        <span className="brand-icon"><UtensilsCrossed size={21} /></span>
        <span className="sidebar-label brand-name">Dine<span>Aura</span></span>
      </NavLink>
      <Dropdown label="Vai trò tài khoản" variant="role-dropdown" trigger={
        <>
          <span className="role-icon"><ShieldUser size={18} /></span>
          <span className="sidebar-label role-label"><small>Vai trò hiện tại</small><strong>{role}</strong></span>
          <ChevronsUpDown className="sidebar-label role-chevron" size={15} />
        </>
      }>
        {() => (
          <>
            <h2 className="popover-title">Vai trò tài khoản</h2>
            {profile ? (
              <div className="role-current"><Check size={16} /> {role} <small>Đang sử dụng</small></div>
            ) : <p className="panel-note">Đăng nhập để xem vai trò được cấp.</p>}
          </>
        )}
      </Dropdown>
      <nav className="sidebar-nav" aria-label="Điều hướng quản trị">
        {navigationFor(profile?.role).map((group) => (
          <div className="nav-group" key={group.label}>
            <span className="group-label sidebar-label">{group.label}</span>
            {group.items.map(({ path, label, icon: Icon }) => (
              <NavLink key={path} to={path === "/dashboard" ? dashboardPath : path === "/settings" ? settingsPath
                : path === "/dashboard/tables" ? tablesDiagramPath(dashboardPath)
                : path === "/reports" ? chainAnalyticsPath(dashboardPath)
                : path === "/branches" && dashboardPath !== "/dashboard" ? `${dashboardPath}/branches` : path}
                end={path !== "/branches"} className="nav-item" aria-label={label}
                title={collapsed ? label : undefined} onClick={onNavigate}>
                <Icon size={18} aria-hidden="true" />
                <span className="sidebar-label">{label}</span>
                {path === "/inventory" && stockBadge > 0 && !collapsed &&
                  <b className="inventory-badge" title="Hết hàng, tồn thấp hoặc âm kho ở chi nhánh vừa xem">{stockBadge}</b>}
              </NavLink>
            ))}
          </div>
        ))}
      </nav>
      <div className="sidebar-footer">
        <button className="nav-item" type="button" onClick={onToggle} aria-label={toggleLabel} title={collapsed ? toggleLabel : undefined}>
          <ToggleIcon size={18} aria-hidden="true" />
          <span className="sidebar-label">{toggleLabel}</span>
        </button>
      </div>
    </div>
  );
}
