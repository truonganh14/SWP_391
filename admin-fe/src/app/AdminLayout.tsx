import { useEffect, useRef, useState } from "react";
import type { ReactNode } from "react";
import { matchPath, Outlet, useLocation } from "react-router-dom";
import type { AdminProfile } from "@/shared/auth";
import type { Notifications } from "@/features/notifications/useNotifications";
import { allPages } from "./navigation";
import { matchBranchDetailPath } from "@/features/branches/branchDetail";
import Header from "./Header";
import Sidebar from "./Sidebar";

interface Props {
  profile?: AdminProfile;
  dashboardPath: string;
  onLogout: () => void;
  /** WF1 - thong bao goi het han / nha hang bi khoa, hien tren moi trang. */
  banner?: ReactNode;
  notifications?: Notifications;
}

const sidebarKey = "dineaura.admin.sidebar.collapsed";
const mobileQuery = "(max-width: 767px)";

function initialCollapsed() {
  try {
    return localStorage.getItem(sidebarKey) === "true";
  } catch {
    return false;
  }
}

export default function AdminLayout({ profile, dashboardPath, onLogout, banner, notifications }: Props) {
  const { pathname } = useLocation();
  const branchDetailMatch = matchBranchDetailPath(pathname);
  const pagePath = pathname.startsWith("/admin/") ? pathname.replace(/\/$/, "").toLowerCase()
    : matchPath("/:slug/dashboard/settings", pathname) ? "/settings"
    : matchPath("/:slug/dashboard/tables", pathname) || matchPath("/dashboard/tables", pathname) ? "/dashboard/tables"
    : branchDetailMatch ? "/branches"
    : matchPath("/:slug/dashboard/branches", pathname) ? "/branches"
    : matchPath("/:slug/dashboard", pathname) ? "/dashboard" : pathname.replace(/\/$/, "").toLowerCase();
  const settingsPath = dashboardPath === "/dashboard" ? "/settings" : `${dashboardPath}/settings`;
  const title = allPages.find((item) => item.path === pagePath)?.label
    ?? "Không tìm thấy trang";
  const [collapsed, setCollapsed] = useState(initialCollapsed);
  const drawer = useRef<HTMLDialogElement>(null);
  const content = useRef<HTMLElement>(null);

  useEffect(() => {
    document.title = `${title} | DineAura`;
  }, [title]);

  useEffect(() => {
    content.current?.scrollTo(0, 0);
    drawer.current?.close();
  }, [pathname]);

  useEffect(() => {
    const mobile = window.matchMedia(mobileQuery);
    const closeOnDesktop = () => {
      if (!mobile.matches) drawer.current?.close();
    };
    mobile.addEventListener("change", closeOnDesktop);
    return () => mobile.removeEventListener("change", closeOnDesktop);
  }, []);

  function toggleSidebar() {
    const next = !collapsed;
    setCollapsed(next);
    try {
      localStorage.setItem(sidebarKey, String(next));
    } catch {
      // The toggle still works for this visit when storage is unavailable.
    }
  }

  function toggleNavigation() {
    if (window.matchMedia(mobileQuery).matches) {
      if (drawer.current?.open) drawer.current.close();
      else drawer.current?.showModal();
    } else {
      toggleSidebar();
    }
  }

  return (
    <div className={`admin-shell ${collapsed ? "shell-collapsed" : ""}`}>
      <a className="skip-link" href="#main-content">Đến nội dung chính</a>
      <aside className="desktop-sidebar">
        <Sidebar profile={profile} dashboardPath={dashboardPath} settingsPath={settingsPath} collapsed={collapsed} onToggle={toggleSidebar} />
      </aside>
      <dialog ref={drawer} className="mobile-drawer" aria-label="Menu quản trị"
        onClick={(event) => { if (event.target === event.currentTarget) drawer.current?.close(); }}>
        <Sidebar profile={profile} dashboardPath={dashboardPath} settingsPath={settingsPath}
          onNavigate={() => drawer.current?.close()} onToggle={() => drawer.current?.close()} />
      </dialog>
      <div className="admin-workspace">
        <Header title={title} profile={profile} notifications={notifications} settingsPath={settingsPath} onToggle={toggleNavigation} onLogout={onLogout} />
        <main id="main-content" className="main-content" ref={content} tabIndex={-1}>
          <div className="content-frame">{banner}<Outlet /></div>
        </main>
      </div>
    </div>
  );
}
