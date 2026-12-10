import { useState } from "react";
import type { FormEvent } from "react";
import BranchDialog, { BusyLabel } from "../../branches/components/BranchDialog";
import type { RoomWithTables, Table, roomTableService } from "../api/roomTable";
import { moveDestinations, validateCapacity, validateRoomTableName } from "../api/roomTable";

export type RoomTableAction =
  | { kind: "roomCreate" }
  | { kind: "roomEdit" | "roomStatus" | "tableCreate"; room: RoomWithTables }
  | { kind: "tableEdit" | "tableStatus" | "availability"; room: RoomWithTables; table: Table }
  | { kind: "move"; room: RoomWithTables; table?: Table };

type Service = ReturnType<typeof roomTableService>;
type Mutation = (service: Service) => Promise<unknown>;

export default function RoomTableDialog({ action, rooms, branchId, busy, error, uncertain, onClose, onSubmit }: {
  action: RoomTableAction;
  rooms: RoomWithTables[];
  branchId: string;
  busy: boolean;
  error: string;
  uncertain: boolean;
  onClose: () => void;
  onSubmit: (request: Mutation, message: string) => void;
}) {
  const room = "room" in action ? action.room : undefined;
  const table = "table" in action ? action.table : undefined;
  const [name, setName] = useState(action.kind === "roomEdit" ? action.room.name : action.kind === "tableEdit" ? action.table.name : "");
  const [capacity, setCapacity] = useState(action.kind === "tableEdit" ? String(action.table.capacity ?? "") : "4");
  const [attempted, setAttempted] = useState(false);
  const [target, setTarget] = useState("");
  const [selected, setSelected] = useState<string[]>(action.kind === "move" && table ? [table.id] : []);
  const moving = action.kind === "move";
  const destinations = moving ? moveDestinations(rooms, action.room) : [];
  const destination = destinations.find(({ id }) => id === target);
  const chosen = moving ? action.room.tables.filter(({ id }) => selected.includes(id)) : [];
  const editingRoom = action.kind === "roomCreate" || action.kind === "roomEdit";
  const editingTable = action.kind === "tableCreate" || action.kind === "tableEdit";
  const nameIssue = editingRoom || editingTable ? validateRoomTableName(name) : "";
  const capacityIssue = editingTable ? validateCapacity(capacity) : "";
  const roomStatus = room?.isActive === true ? "Ẩn khu vực" : "Kích hoạt khu vực";
  const tableStatus = table?.isActive === true ? "Vô hiệu hóa bàn" : "Kích hoạt bàn";
  const availability = table?.isAvailable === true ? "Giữ bàn" : "Giải phóng bàn";
  const titles = {
    roomCreate: "Thêm khu vực", roomEdit: "Sửa khu vực", roomStatus,
    tableCreate: `Thêm bàn · ${room?.name}`, tableEdit: "Chỉnh sửa bàn", tableStatus,
    move: "Chuyển bàn", availability,
  };
  const title = titles[action.kind];
  const submitLabel = action.kind === "roomCreate" ? "Tạo khu vực" : action.kind === "tableCreate" ? "Tạo bàn"
    : action.kind === "roomEdit" || action.kind === "tableEdit" ? "Lưu" : `Xác nhận ${title.toLowerCase()}`;

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setAttempted(true);
    if (busy || uncertain || nameIssue || capacityIssue) return;
    const trimmed = name.trim();
    switch (action.kind) {
      case "roomCreate": onSubmit((api) => api.createRoom(branchId, trimmed), "Đã tạo khu vực."); break;
      case "roomEdit": onSubmit((api) => api.renameRoom(action.room.id, trimmed), "Đã lưu khu vực."); break;
      case "roomStatus":
        onSubmit((api) => api.roomStatus(action.room.id, action.room.isActive !== true), `Đã ${roomStatus.toLowerCase()}.`);
        break;
      case "tableCreate":
        onSubmit((api) => api.createTable(branchId, action.room.id, trimmed, Number(capacity)), "Đã tạo bàn.");
        break;
      case "tableEdit":
        onSubmit((api) => api.updateTable(action.table.id, trimmed, Number(capacity)), "Đã lưu bàn.");
        break;
      case "tableStatus":
        onSubmit((api) => api.tableStatus(action.table.id, action.table.isActive !== true), `Đã ${tableStatus.toLowerCase()}.`);
        break;
      case "availability":
        onSubmit((api) => api.availability(action.table.id, action.table.isAvailable !== true), `Đã ${availability.toLowerCase()}.`);
        break;
      case "move":
        if (destination && chosen.length) {
          onSubmit((api) => api.move(destination.id, chosen.map(({ id }) => id)), "Đã chuyển bàn.");
        }
        break;
    }
  }

  return <BranchDialog title={title} busy={busy} onClose={onClose}>
    <form onSubmit={submit} noValidate>
      <div className="branch-dialog-body">
        <fieldset className="room-table-fields" disabled={busy || uncertain}>
          {(editingRoom || editingTable) && <label className="branch-field">
            {editingRoom ? "Tên khu vực" : "Tên bàn"}
            <input value={name} placeholder={editingRoom ? "Khu Máy Lạnh (Tầng 1)" : "Bàn 01"}
              onChange={(event) => setName(event.target.value)} required aria-invalid={attempted && Boolean(nameIssue)}
              aria-describedby={attempted && nameIssue ? "rt-name-error" : undefined} />
            {attempted && nameIssue && <small className="branch-issue" id="rt-name-error">{nameIssue}</small>}
          </label>}
          {editingTable && <label className="branch-field">Sức chứa (người)
            <input inputMode="numeric" value={capacity} onChange={(event) => setCapacity(event.target.value)} required
              aria-invalid={attempted && Boolean(capacityIssue)}
              aria-describedby={attempted && capacityIssue ? "rt-capacity-error" : undefined} />
            {attempted && capacityIssue && <small className="branch-issue" id="rt-capacity-error">{capacityIssue}</small>}
          </label>}
          {moving && <>
            <p>Khu vực nguồn · <strong>{room?.name}</strong></p>
            {table ? <p>Bàn đã chọn · <strong>{table.name}</strong></p> : <div className="room-table-choices" role="group" aria-label="Chọn bàn">
              {action.room.tables.map((item) => <label className="branch-check" key={item.id}>
                <input type="checkbox" checked={selected.includes(item.id)} onChange={(event) =>
                  setSelected(event.target.checked ? [...selected, item.id] : selected.filter((id) => id !== item.id))} />
                {item.name}{item.isActive !== true && " (Đã ẩn)"}
              </label>)}
            </div>}
            <label className="branch-field">Khu vực đích
              <select value={target} onChange={(event) => setTarget(event.target.value)} required>
                <option value="">Chọn khu vực đang hoạt động</option>
                {destinations.map((item) => <option value={item.id} key={item.id}>{item.name}</option>)}
              </select>
            </label>
            {destination && chosen.length > 0 && <p>Chuyển <strong>{chosen.map(({ name: item }) => item).join(", ")}</strong> đến <strong>{destination.name}</strong>.</p>}
            {attempted && (!destination || !chosen.length) && <p className="branch-issue" role="alert">Chọn bàn và khu vực đích.</p>}
          </>}
          {action.kind === "roomStatus" && <p>{roomStatus} <strong>{room?.name}</strong>? Các bàn trong khu vực vẫn được lưu.</p>}
          {action.kind === "tableStatus" && <p>{tableStatus} <strong>{table?.name}</strong>? Thao tác chỉ đổi trạng thái hoạt động của bàn.</p>}
          {action.kind === "availability" && <p>{availability} <strong>{table?.name}</strong>? Backend sẽ cập nhật phiên khách theo trạng thái sẵn sàng của bàn.</p>}
        </fieldset>
        {error && <p role="alert" className="branch-issue">{error}</p>}
        {uncertain && <p>Chưa xác định được kết quả ghi. Hãy đóng hộp thoại và tải lại để đối chiếu trước khi thực hiện thao tác mới.</p>}
      </div>
      <footer className="branch-dialog-footer">
        <button className="button" type="button" disabled={busy} onClick={onClose}>{uncertain ? "Đóng và tải lại" : "Hủy"}</button>
        <button className="button primary" type="submit" disabled={busy || uncertain}><BusyLabel busy={busy}>{submitLabel}</BusyLabel></button>
      </footer>
    </form>
  </BranchDialog>;
}
