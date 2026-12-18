// WF4 (BR4-26) - Thong bao khi khach goi nhan vien, hien o moi trang cua STAFF.
import { useEffect, useState } from "react";
import { BellRing } from "lucide-react";
import { Link } from "react-router-dom";
import { io } from "socket.io-client";
import { apiBase } from "@/shared/auth";
import { playBell, time } from "../orderService";
import { addStaffCall } from "../staffCall";
import type { StaffCall, StaffCallEvent } from "../staffCall";
import "../orders.css";

export function StaffCallList({ calls, onDone }: { calls: StaffCall[]; onDone: (key: string) => void }) {
  return (
    <div className="staff-calls" role="alert">
      {calls.map((call) => (
        <article key={call.key} className="staff-call">
          <BellRing size={18} aria-hidden="true" />
          <div>
            <strong>Bàn {call.tableName}: {call.request}</strong>
            <small>{time(call.calledAt)}{call.note && ` · ${call.note}`}</small>
          </div>
          <div className="staff-call-actions">
            {call.isCash && <Link className="button button-small orders-primary" to="/payments">Mở thu tiền</Link>}
            <button type="button" className="button button-small" onClick={() => onDone(call.key)}>Đã xử lý</button>
          </div>
        </article>
      ))}
    </div>
  );
}

export default function StaffCallAlerts({ token }: { token: string }) {
  const [calls, setCalls] = useState<StaffCall[]>([]);

  useEffect(() => {
    const socket = io(apiBase, { auth: { token } });
    socket.on("staff:call", (event: StaffCallEvent) => {
      playBell();
      setCalls((current) => addStaffCall(current, event, new Date().toISOString()));
    });
    return () => { socket.disconnect(); };
  }, [token]);

  return <StaffCallList calls={calls} onDone={(key) => setCalls((current) => current.filter((call) => call.key !== key))} />;
}
