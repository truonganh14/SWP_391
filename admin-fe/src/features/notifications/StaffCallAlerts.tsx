// WF4 (BR4-26) - Thong bao khach goi nhan vien, hien o moi trang cua STAFF.
import { BellRing } from "lucide-react";
import { Link } from "react-router-dom";
import { openCalls, timeAgo } from "./notification";
import type { Notifications } from "./useNotifications";
import "./notifications.css";

// Bang khach goi nhan vien hien o moi trang cua Staff (ten ban, loai yeu cau, nut Nhan)
export default function StaffCallAlerts({ notifications }: { notifications?: Notifications }) {
  if (!notifications) return null;
  const { items, now, take } = notifications;
  return (
    <div className="staff-calls" role="alert">
      {openCalls(items, now).map((call) => (
        <article key={call.ids[call.ids.length - 1]} className="staff-call">
          <BellRing size={18} aria-hidden="true" />
          <div>
            <strong>{call.description}</strong>
            <small>{timeAgo(call.createdAt, now)}</small>
          </div>
          <div className="staff-call-actions">
            {call.link && <Link className="button button-small orders-primary" to={call.link}>Mở thu tiền</Link>}
            <button type="button" className="button button-small" onClick={() => { void take(call.ids); }}>Đã xử lý</button>
          </div>
        </article>
      ))}
    </div>
  );
}
