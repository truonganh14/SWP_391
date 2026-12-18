import { useEffect, useRef, useState } from "react";
import { BranchApiError, branchErrorMessage } from "@/features/branches/branch";
import BranchDialog, { BusyLabel } from "@/shared/BranchDialog";
import { roomTableService } from "../roomTable";
import { transferTargets } from "../tableStatus";
import type { TableStatusItem } from "../tableStatus";

interface Props {
  token: string;
  source: TableStatusItem;
  tables: TableStatusItem[];
  onClose: () => void;
  onExpired: () => void;
  onTransferred: (targetTableId: string, targetName: string) => void;
}

/** Chuyển khách đang ngồi sang bàn khác (BR2-23). */
export default function TransferTableDialog({ token, source, tables, onClose, onExpired, onTransferred }: Props) {
  // Giữ phiên lúc mở hộp thoại: sơ đồ cập nhật realtime có thể đã đổi sang khách khác.
  const [moving] = useState(source);
  const [targetId, setTargetId] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const request = useRef<AbortController | null>(null);
  useEffect(() => () => request.current?.abort(), []);

  const targets = transferTargets(tables, moving.tableId);
  const target = targets.find((table) => table.tableId === targetId);

  async function confirm() {
    if (!target || !moving.guestSessionId || request.current) return;
    const controller = new AbortController();
    request.current = controller;
    setBusy(true);
    setError("");
    try {
      const moved = await roomTableService(token, controller.signal)
        .transferSession(moving.tableId, moving.guestSessionId, target.tableId);
      if (!controller.signal.aborted) onTransferred(moved.tableId, moved.tableName);
    } catch (failure) {
      if (controller.signal.aborted) return;
      if (failure instanceof BranchApiError && failure.status === 401) onExpired();
      else setError(branchErrorMessage(failure));
    } finally {
      request.current = null;
      if (!controller.signal.aborted) setBusy(false);
    }
  }

  return (
    <BranchDialog title={`Chuyển bàn – ${moving.tableName}`} busy={busy} onClose={() => { if (!busy) onClose(); }}>
      <div className="branch-dialog-body">
        {targets.length ? (
          <label className="ts-transfer-field">
            <span>Chuyển tới bàn</span>
            <select value={target?.tableId ?? ""} disabled={busy} onChange={(event) => setTargetId(event.target.value)}>
              <option value="">Chọn bàn</option>
              {targets.map((table) => (
                <option key={table.tableId} value={table.tableId}>
                  {table.tableName} · {table.roomName ?? "Chưa rõ khu vực"}
                  {table.capacity == null ? "" : ` · ${table.capacity} người`}
                  {table.guestSessionOpen ? " · có khách chưa gọi món" : table.isAvailable ? "" : " · đang giữ"}
                </option>
              ))}
            </select>
          </label>
        ) : <p>Không còn bàn nào có thể chuyển tới trong chi nhánh.</p>}
        <p>Món đã gọi, giỏ hàng và trạng thái món giữ nguyên. {moving.tableName} sẽ trống.</p>
        {target?.guestSessionOpen && (
          <p className="ts-transfer-warning" role="status">
            {target.tableName} đang có phiên khách chưa gọi món. Phiên đó sẽ đóng, khách ở bàn này phải nhập lại tên.
          </p>
        )}
        {error && <p className="branch-issue" role="alert">{error}</p>}
      </div>
      <footer className="branch-dialog-footer">
        <button type="button" className="button" disabled={busy} onClick={onClose}>Hủy</button>
        <button type="button" className="button primary" disabled={busy || !target} onClick={() => void confirm()}>
          <BusyLabel busy={busy}>Chuyển bàn</BusyLabel>
        </button>
      </footer>
    </BranchDialog>
  );
}
