import {
  ChevronDown, KeyRound, LogIn, LogOut, PanelLeft, Search, Settings, UserRound, X,
} from "lucide-react";
import { useEffect, useRef, useState } from "react";
import { Link } from "react-router-dom";
import { roleLabels } from "@/shared/auth";
import type { AdminProfile } from "@/shared/auth";
import Dropdown from "@/shared/Dropdown";
import NotificationBell from "@/features/notifications/NotificationBell";
import type { Notifications } from "@/features/notifications/useNotifications";

interface Props {
  title: string;
  profile?: AdminProfile;
  settingsPath: string;
  notifications?: Notifications;
  onToggle: () => void;
  onLogout: () => void;
}

function SearchBox() {
  const [query, setQuery] = useState("");
  const input = useRef<HTMLInputElement>(null);

  useEffect(() => {
    const focusSearch = (event: KeyboardEvent) => {
      if ((event.ctrlKey || event.metaKey) && event.key.toLowerCase() === "k") {
        event.preventDefault();
        input.current?.focus();
      }
    };
    window.addEventListener("keydown", focusSearch);
    return () => window.removeEventListener("keydown", focusSearch);
  }, []);

  return (
    <div className="header-search" role="search">
      <Search size={18} aria-hidden="true" />
      <input ref={input} type="search" aria-label="Tìm kiếm" aria-keyshortcuts="Control+K Meta+K"
        placeholder="Tìm kiếm..." value={query} onChange={(event) => setQuery(event.target.value)} />
      {query ? (
        <button type="button" aria-label="Xóa tìm kiếm" onClick={() => { setQuery(""); input.current?.focus(); }}>
          <X size={16} />
        </button>
      ) : <kbd>Ctrl K</kbd>}
    </div>
  );
}

function Profile({ profile, settingsPath, onLogout }: Pick<Props, "profile" | "settingsPath" | "onLogout">) {
  const name = profile?.name || "Khách";
  const role = profile ? roleLabels[profile.role] : "Chưa đăng nhập";
  const initials = name.trim().split(/\s+/).slice(0, 2).map((part) => part[0]).join("").toUpperCase();

  return (
    <Dropdown label="Hồ sơ người dùng" variant="profile-dropdown" trigger={
      <>
        <span className="avatar">{profile ? initials : <UserRound size={18} />}
          {profile?.avatar && <img src={profile.avatar} alt="" referrerPolicy="no-referrer"
            onError={(event) => { event.currentTarget.hidden = true; }} />}
        </span>
        <span className="profile-label"><strong>{name}</strong><small>{role}</small></span>
        <ChevronDown className="profile-chevron" size={16} />
      </>
    }>
      {(close) => (
        <>
          <div className="profile-info">
            <strong>{name}</strong>
            {profile && <span>{profile.email}</span>}
            <span>{role}</span>
          </div>
          {profile?.role !== "ADMIN" && <Link className="profile-action" to={settingsPath} onClick={close}><Settings size={17} /> Cài đặt hệ thống</Link>}
          <Link className="profile-action" to="/change-password" onClick={close}><KeyRound size={17} /> Đổi mật khẩu</Link>
          {profile
            ? <button className="profile-action logout" type="button" onClick={() => { close(); onLogout(); }}><LogOut size={17} /> Đăng xuất</button>
            : <Link className="profile-action" to="/login" onClick={close}><LogIn size={17} /> Đăng nhập</Link>}
        </>
      )}
    </Dropdown>
  );
}

export default function Header({ title, profile, settingsPath, notifications, onToggle, onLogout }: Props) {
  return (
    <header className="topbar">
      <div className="topbar-title">
        <button className="icon-button" type="button" aria-label="Bật hoặc tắt menu" onClick={onToggle}>
          <PanelLeft size={20} />
        </button>
        <span>{title}</span>
      </div>
      <SearchBox />
      <div className="header-actions">
        {notifications && <NotificationBell notifications={notifications} role={profile?.role} />}
        <Profile profile={profile} settingsPath={settingsPath} onLogout={onLogout} />
      </div>
    </header>
  );
}
