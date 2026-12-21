// WF4 (BR4-27, BR4-28) - Nut chuong tren thanh tieu de.
import { useState } from "react";
import { Bell, BellOff, ChefHat, ConciergeBell, PackageOpen, ReceiptText } from "lucide-react";
import { Link } from "react-router-dom";
import { canAccessPage } from "@/app/roleAccess";
import Dropdown from "@/shared/Dropdown";
import { timeAgo } from "./notification";
import type { TaskNotif } from "./notification";
import type { Notifications } from "./useNotifications";
import "./notifications.css";

const icons = { CUSTOMER_CALL: ConciergeBell, NEW_ORDER: ReceiptText, ORDER_READY: ChefHat, LOW_STOCK: PackageOpen };

/** Owner mo /payments se bi chuyen sang trang cau hinh, nen khong hien nut. */
function linkFor(item: TaskNotif, role?: string) {
  if (!item.link || (role === "OWNER" && item.link === "/payments")) return undefined;
  return canAccessPage(item.link.split("?")[0], role) ? item.link : undefined;
}

// Bang danh sach thong bao khi bam nut chuong (don moi, mon xong, khach goi, ton kho thap)
export function NotificationPanel({ notifications, role, close }: { notifications: Notifications; role?: string; close: () => void }) {
  const [pendingOnly, setPendingOnly] = useState(true);
  const { items, now, error, reload, take } = notifications;
  const pending = items.filter((item) => !item.isTaken);
  const shown = pendingOnly ? pending : items;

  return (
    <>
      <div className="notification-heading">
        <h2 className="popover-title">Thông báo</h2>
        <span>{pending.length} chờ xử lý</span>
      </div>
      <p className="panel-note">Trong 24 giờ gần nhất</p>
      <div className="notification-tabs" role="group" aria-label="Lọc thông báo">
        <button type="button" aria-pressed={pendingOnly} onClick={() => setPendingOnly(true)}>Chưa xử lý</button>
        <button type="button" aria-pressed={!pendingOnly} onClick={() => setPendingOnly(false)}>Tất cả</button>
      </div>
      {error && (
        <div className="notification-error">
          <p className="panel-note" role="alert">{error}</p>
          <button className="button button-small" type="button" onClick={() => { void reload(); }}>Tải lại</button>
        </div>
      )}
      {shown.length === 0 && !error && (
        <div className="notification-empty">
          <BellOff size={23} aria-hidden="true" />
          <p>{pendingOnly ? "Không còn thông báo chờ xử lý." : "Chưa có thông báo nào."}</p>
        </div>
      )}
      <div className="notification-list">
        {shown.map((item) => {
          const Icon = icons[item.type];
          const link = linkFor(item, role);
          return (
            <article className="notification-row" key={item.id}>
              <span className="tile-icon"><Icon size={18} aria-hidden="true" /></span>
              <div>
                <strong>{item.title}</strong>
                <p>{item.description}</p>
                <div className="notification-meta">
                  <span className="notification-status">
                    {item.isTaken ? `Đã nhận${item.takenByName ? `: ${item.takenByName}` : ""}` : "Mới"}
                  </span>
                  <span>{timeAgo(item.createdAt, now)}</span>
                  {role !== "STAFF" && item.branchName && <span>{item.branchName}</span>}
                </div>
                {!item.isTaken && (
                  <div className="notification-actions">
                    <button className="button button-small" type="button" onClick={() => { void take([item.id]); }}>Nhận</button>
                    {link && <Link className="button button-small" to={link} onClick={close}>Mở trang</Link>}
                  </div>
                )}
              </div>
            </article>
          );
        })}
      </div>
    </>
  );
}

// Nut chuong thong bao tren thanh tren cung, so do = thong bao chua ai nhan
export default function NotificationBell({ notifications, role }: { notifications: Notifications; role?: string }) {
  const count = notifications.items.filter((item) => !item.isTaken).length;
  return (
    <Dropdown label={`Thông báo, ${count} mục chờ xử lý`} variant="notifications" trigger={
      <><Bell size={21} />{count > 0 && <span className="notification-badge">{count > 99 ? "99+" : count}</span>}</>
    }>
      {(close) => <NotificationPanel notifications={notifications} role={role} close={close} />}
    </Dropdown>
  );
}
