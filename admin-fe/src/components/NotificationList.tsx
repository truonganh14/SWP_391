import { BellOff, ConciergeBell } from "lucide-react";

interface Props {
  pendingOnly: boolean;
  accepted: boolean;
  onAccept: () => void;
}

export default function NotificationList({ pendingOnly, accepted, onAccept }: Props) {
  if (pendingOnly && accepted) {
    return (
      <div className="notification-empty">
        <BellOff size={23} aria-hidden="true" />
        <p>Không còn thông báo chờ xử lý.</p>
      </div>
    );
  }

  return (
    <article className="notification-row">
      <span className="tile-icon"><ConciergeBell size={18} /></span>
      <div>
        <strong>Khách gọi nhân viên</strong>
        <p>Bàn 2 cần hỗ trợ.</p>
        <div className="notification-meta">
          <span className="notification-status">{accepted ? "Đã nhận trong bản mẫu" : "Mới"}</span>
          <span>6 giờ trước</span>
        </div>
        {!accepted && <button className="button button-small" type="button" onClick={onAccept}>Nhận</button>}
      </div>
    </article>
  );
}
