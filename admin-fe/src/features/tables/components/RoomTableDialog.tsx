import { useState } from "react";
import type { FormEvent } from "react";
import BranchDialog, { BusyLabel } from "@/shared/BranchDialog";
import type { RoomWithTables, Table, roomTableService } from "../roomTable";
import { hasDuplicateRoomNames, hasDuplicateRoomTableNames, moveDestinations, PartialTableBatchCreationError, validateCapacity, validateRoomTableName } from "../roomTable";
import { downloadRoomImportTemplate, downloadTableImportTemplate, parseRoomExcelFile, parseTableExcelFile } from "../roomExcelImport";
import type { RoomImportArea } from "../roomExcelImport";

export type RoomTableAction =
  | { kind: "roomCreate" }
  | { kind: "roomEdit" | "roomStatus" | "tableCreate"; room: RoomWithTables }
  | { kind: "tableEdit" | "tableStatus" | "availability"; room: RoomWithTables; table: Table }
  | { kind: "move"; room: RoomWithTables; table?: Table };

type Service = ReturnType<typeof roomTableService>;
type Mutation = (service: Service) => Promise<unknown>;
type NewTableRow = { name: string; capacity: string };

function defaultTableName(index: number) {
  return `Bàn ${String(index + 1).padStart(2, "0")}`;
}

async function createTableBatch(api: Service, branchId: string, roomId: string, rows: NewTableRow[]) {
  try {
    for (const item of rows) await api.createTable(branchId, roomId, item.name.trim(), Number(item.capacity));
  } catch (failure) {
    if (failure instanceof Error && "status" in failure && failure.status === 401) throw failure;
    throw new PartialTableBatchCreationError();
  }
}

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
  const [tableCount, setTableCount] = useState("4");
  const [newTables, setNewTables] = useState<NewTableRow[]>(() => Array.from({ length: 4 }, (_, index) => ({
    name: defaultTableName(index), capacity: "4",
  })));
  const [attempted, setAttempted] = useState(false);
  const [importMode, setImportMode] = useState(false);
  const [importAreas, setImportAreas] = useState<RoomImportArea[]>([]);
  const [importTables, setImportTables] = useState<{ name: string; capacity: number }[]>([]);
  const [importErrors, setImportErrors] = useState<string[]>([]);
  const [importLoading, setImportLoading] = useState(false);
  const [target, setTarget] = useState("");
  const [selected, setSelected] = useState<string[]>(action.kind === "move" && table ? [table.id] : []);
  const moving = action.kind === "move";
  const destinations = moving ? moveDestinations(rooms, action.room) : [];
  const destination = destinations.find(({ id }) => id === target);
  const chosen = moving ? action.room.tables.filter(({ id }) => selected.includes(id)) : [];
  const creatingRoom = action.kind === "roomCreate";
  const creatingTables = creatingRoom || action.kind === "tableCreate";
  const importTableCount = creatingRoom
    ? importAreas.reduce((count, area) => count + area.tables.length, 0)
    : importTables.length;
  const editingRoom = creatingRoom || action.kind === "roomEdit";
  const editingTable = action.kind === "tableEdit";
  const nameIssue = editingRoom || editingTable ? validateRoomTableName(name) : "";
  const capacityIssue = editingTable ? validateCapacity(capacity) : "";
  const tableCountNumber = Number(tableCount);
  const tableCountIssue = /^(0|[1-9]\d*)$/.test(tableCount) && tableCountNumber <= 100
    && (creatingRoom || tableCountNumber > 0)
    ? "" : `Số bàn phải là số nguyên từ ${creatingRoom ? 0 : 1} đến 100.`;
  const tableRows = tableCountIssue ? newTables : newTables.slice(0, tableCountNumber);
  const proposedTableNames = action.kind === "tableEdit" ? [name]
    : action.kind === "move" ? chosen.map((item) => item.name)
    : action.kind === "tableCreate" ? (importMode ? importTables.map((item) => item.name) : tableRows.map((item) => item.name))
      : action.kind === "roomCreate" && !importMode ? tableRows.map((item) => item.name) : [];
  const duplicateTableNames = hasDuplicateRoomTableNames(proposedTableNames,
    action.kind === "tableCreate" || action.kind === "tableEdit" ? action.room.tables
      : action.kind === "move" ? rooms.find((item) => item.id === destination?.id)?.tables ?? [] : [],
    action.kind === "tableEdit" ? action.table.id : undefined);
  const proposedRoomNames = action.kind === "roomEdit" ? [name]
    : creatingRoom ? (importMode ? importAreas.map((area) => area.name) : [name]) : [];
  const duplicateRoomNames = hasDuplicateRoomNames(proposedRoomNames, rooms,
    action.kind === "roomEdit" ? action.room.id : undefined);
  const roomStatus = room?.isActive === true ? "Ẩn khu vực" : "Kích hoạt khu vực";
  const tableStatus = table?.isActive === true ? "Vô hiệu hóa bàn" : "Kích hoạt bàn";
  const availability = table?.isAvailable === true ? "Giữ bàn" : "Giải phóng bàn";
  const titles = {
    roomCreate: "Thêm khu vực", roomEdit: "Sửa khu vực", roomStatus,
    tableCreate: `Thêm bàn · ${room?.name}`, tableEdit: "Chỉnh sửa bàn", tableStatus,
    move: "Chuyển bàn", availability,
  };
  const title = titles[action.kind];
  const submitLabel = creatingRoom ? `Tạo khu vực và ${tableCountIssue ? "bàn" : `${tableCountNumber} bàn`}`
    : action.kind === "tableCreate" ? `Tạo ${tableCountIssue ? "bàn" : `${tableCountNumber} bàn`}`
    : action.kind === "roomEdit" || action.kind === "tableEdit" ? "Lưu" : `Xác nhận ${title.toLowerCase()}`;

  const visibleSubmitLabel = creatingTables && importMode
    ? (creatingRoom ? "Nhập " + importAreas.length + " khu vực, " : "Nhập vào khu vực · ") + importTableCount + " bàn"
    : submitLabel;

  function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    setAttempted(true);
    const invalidImport = creatingTables && importMode && (importErrors.length > 0
      || (creatingRoom ? !importAreas.length : !importTables.length));
    if (busy || uncertain || importLoading || invalidImport
      || (!(creatingTables && importMode) && (nameIssue || capacityIssue)) || (creatingTables && !importMode
      && (tableCountIssue || tableRows.some((item) => validateRoomTableName(item.name) || validateCapacity(item.capacity))))
      || duplicateTableNames || duplicateRoomNames) return;
    const trimmed = name.trim();
    if (action.kind === "roomCreate" && importMode) {
      onSubmit((api) => api.importRooms(branchId, importAreas),
        "Đã nhập " + importAreas.length + " khu vực và " + importTableCount + " bàn.");
      return;
    }
    if (action.kind === "tableCreate" && importMode) {
      const roomId = action.room.id;
      const rows = importTables.map((item) => ({ name: item.name, capacity: String(item.capacity) }));
      onSubmit((api) => createTableBatch(api, branchId, roomId, rows),
        "Đã nhập " + importTableCount + " bàn vào khu vực " + action.room.name + ".");
      return;
    }
    switch (action.kind) {
      case "roomCreate": onSubmit(async (api) => {
        const createdRoom = await api.createRoom(branchId, trimmed);
        await createTableBatch(api, branchId, createdRoom.id, tableRows);
        return createdRoom;
      }, `Đã tạo khu vực và ${tableRows.length} bàn.`); break;
      case "roomEdit": onSubmit((api) => api.renameRoom(action.room.id, trimmed), "Đã lưu khu vực."); break;
      case "roomStatus":
        onSubmit((api) => api.roomStatus(action.room.id, action.room.isActive !== true), `Đã ${roomStatus.toLowerCase()}.`);
        break;
      case "tableCreate": onSubmit((api) => createTableBatch(api, branchId, action.room.id, tableRows), `Đã tạo ${tableRows.length} bàn.`); break;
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

  async function readImportFile(file: File | undefined) {
    if (!file) return;
    setImportLoading(true);
    setImportAreas([]);
    setImportTables([]);
    setImportErrors([]);
    try {
      if (creatingRoom) {
        const result = await parseRoomExcelFile(file);
        setImportAreas(result.areas);
        setImportErrors(result.errors);
      } else {
        const result = await parseTableExcelFile(file);
        setImportTables(result.tables);
        setImportErrors(result.errors);
      }
    } finally {
      setImportLoading(false);
    }
  }

  return <BranchDialog title={title} busy={busy} onClose={onClose}>
    <form onSubmit={submit} noValidate>
      <div className="branch-dialog-body">
        {creatingTables && <section className="rt-import-section" aria-label={creatingRoom ? "Nhập dữ liệu khu vực và bàn" : "Nhập danh sách bàn"}>
          <div className="rt-import-switch" role="group" aria-label={creatingRoom ? "Cách thêm khu vực" : "Cách thêm bàn"}>
            <button type="button" className={"button " + (!importMode ? "primary" : "")} disabled={busy} onClick={() => setImportMode(false)}>Nhập thủ công</button>
            <button type="button" className={"button " + (importMode ? "primary" : "")} disabled={busy} onClick={() => setImportMode(true)}>Tải từ Excel</button>
          </div>
          {importMode && <div className="rt-import-panel">
            {creatingRoom
              ? <p>File cần có các cột <strong>Tên khu vực</strong>, <strong>Tên bàn</strong>, <strong>Số người</strong>. Có thể để trống tên khu vực ở các dòng tiếp theo để dùng lại khu vực ngay phía trên. Mỗi lần nhập tối đa <strong>50 khu vực</strong>, <strong>500 bàn tổng cộng</strong> và <strong>100 bàn mỗi khu vực</strong>.</p>
              : <p>File cần có hai cột <strong>Tên bàn</strong> và <strong>Số người</strong>. Dữ liệu sẽ được thêm vào khu vực <strong>{room?.name}</strong>. Mỗi lần nhập tối đa <strong>100 bàn</strong>.</p>}
            <button type="button" className="button" onClick={creatingRoom ? downloadRoomImportTemplate : downloadTableImportTemplate}>Tải file mẫu CSV cho Excel</button>
            <label className="branch-field">Chọn file Excel (.xlsx) hoặc CSV
              <input type="file" accept=".xlsx,.csv,application/vnd.openxmlformats-officedocument.spreadsheetml.sheet,text/csv"
                disabled={busy || importLoading} onChange={(event) => {
                  void readImportFile(event.currentTarget.files?.[0]);
                  event.currentTarget.value = "";
                }} />
            </label>
            {importLoading && <p role="status">Đang đọc file...</p>}
            {importErrors.length > 0 && <ul className="branch-issue" role="alert">{importErrors.map((item, index) => <li key={index}>{item}</li>)}</ul>}
            {creatingRoom && importMode && duplicateRoomNames && <p className="branch-issue" role="alert">Tên khu vực trong file đã tồn tại ở chi nhánh này. Hãy đổi tên trước khi nhập.</p>}
            {creatingRoom && importAreas.length > 0 && importErrors.length === 0 && <>
              <p role="status">Đã đọc {importAreas.length} khu vực và {importTableCount} bàn. Kiểm tra dữ liệu trước khi nhập.</p>
              <div className="rt-bulk-editor rt-import-preview">
                <table>
                  <thead><tr><th scope="col">Khu vực</th><th scope="col">Tên bàn</th><th scope="col">Số người</th></tr></thead>
                  <tbody>{importAreas.flatMap((area) => area.tables.map((item, index) => <tr key={area.name + "-" + item.name}>
                    {index === 0 && <th scope="rowgroup" rowSpan={area.tables.length}>{area.name}</th>}
                    <td>{item.name}</td><td>{item.capacity}</td>
                  </tr>))}</tbody>
                </table>
              </div>
            </>}
            {!creatingRoom && importTables.length > 0 && importErrors.length === 0 && <>
              <p role="status">Đã đọc {importTables.length} bàn cho khu vực {room?.name}. Kiểm tra dữ liệu trước khi nhập.</p>
              <div className="rt-bulk-editor rt-import-preview">
                <table>
                  <thead><tr><th scope="col">Tên bàn</th><th scope="col">Số người</th></tr></thead>
                  <tbody>{importTables.map((item) => <tr key={item.name}>
                    <td>{item.name}</td><td>{item.capacity}</td>
                  </tr>)}</tbody>
                </table>
              </div>
            </>}
          </div>}
        </section>}
        <fieldset className="room-table-fields" disabled={busy || uncertain || importLoading || (creatingTables && importMode)}>
          {(editingRoom || editingTable) && !(creatingRoom && importMode) && <label className="branch-field">
            {editingRoom ? "Tên khu vực" : "Tên bàn"}
            <input value={name} placeholder={editingRoom ? "Khu Máy Lạnh (Tầng 1)" : "Bàn 01"}
              onChange={(event) => setName(event.target.value)} required aria-invalid={attempted && Boolean(nameIssue)}
              aria-describedby={attempted && nameIssue ? "rt-name-error" : undefined} />
            {attempted && nameIssue && <small className="branch-issue" id="rt-name-error">{nameIssue}</small>}
            {attempted && duplicateRoomNames && <small className="branch-issue" role="alert">Tên khu vực đã tồn tại trong chi nhánh này.</small>}
          </label>}
          {creatingTables && !importMode && <>
            {action.kind === "tableCreate" && <p>Khu vực · <strong>{action.room.name}</strong></p>}
            <label className="branch-field">Số bàn
              <input type="number" min={creatingRoom ? 0 : 1} max="100" step="1" inputMode="numeric" value={tableCount}
                onChange={(event) => {
                  const value = event.target.value;
                  setTableCount(value);
                  const count = Number(value);
                  if (/^(0|[1-9]\d*)$/.test(value) && count <= 100) {
                    setNewTables((current) => count > current.length ? [...current,
                      ...Array.from({ length: count - current.length }, (_, index) => ({
                        name: defaultTableName(current.length + index), capacity: "4",
                      }))] : current);
                  }
                }} aria-invalid={attempted && Boolean(tableCountIssue)} aria-describedby={attempted && tableCountIssue ? "rt-count-error" : undefined} />
              {attempted && tableCountIssue && <small className="branch-issue" id="rt-count-error">{tableCountIssue}</small>}
            </label>
            {tableRows.length > 0 && <div className="rt-bulk-editor" aria-label="Danh sách bàn trong khu vực">
              <table>
                <caption className="rt-sr-only">Nhập tên và sức chứa cho từng bàn</caption>
                <thead><tr><th scope="col">#</th><th scope="col">Tên bàn</th><th scope="col">Sức chứa (người)</th></tr></thead>
                <tbody>{tableRows.map((item, index) => {
                  const rowNameIssue = validateRoomTableName(item.name);
                  const rowCapacityIssue = validateCapacity(item.capacity);
                  return <tr key={index}>
                    <th scope="row">{index + 1}</th>
                    <td><input aria-label={`Tên bàn ${index + 1}`} value={item.name}
                      onChange={(event) => setNewTables((current) => current.map((row, rowIndex) => rowIndex === index
                        ? { ...row, name: event.target.value } : row))}
                      aria-invalid={attempted && Boolean(rowNameIssue)} /></td>
                    <td><input aria-label={`Sức chứa bàn ${index + 1}`} inputMode="numeric" value={item.capacity}
                      onChange={(event) => setNewTables((current) => current.map((row, rowIndex) => rowIndex === index
                        ? { ...row, capacity: event.target.value } : row))}
                      aria-invalid={attempted && Boolean(rowCapacityIssue)} /></td>
                  </tr>;
                })}</tbody>
              </table>
              {attempted && tableRows.some((item) => validateRoomTableName(item.name) || validateCapacity(item.capacity))
                && <small className="branch-issue" role="alert">Mỗi bàn cần tên và sức chứa là số nguyên lớn hơn 0.</small>}
            </div>}
            {creatingRoom && tableCount === "0" && <p>Khu vực sẽ được tạo chưa có bàn.</p>}
          </>}
          {editingTable && <label className="branch-field">Sức chứa (người)
            <input inputMode="numeric" value={capacity} onChange={(event) => setCapacity(event.target.value)} required
              aria-invalid={attempted && Boolean(capacityIssue)}
              aria-describedby={attempted && capacityIssue ? "rt-capacity-error" : undefined} />
            {attempted && capacityIssue && <small className="branch-issue" id="rt-capacity-error">{capacityIssue}</small>}
          </label>}
          {attempted && duplicateTableNames && <p className="branch-issue" role="alert">Tên bàn bị trùng trong khu vực. Mỗi khu vực không thể có hai bàn cùng tên.</p>}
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
        <button className="button primary" type="submit" disabled={busy || uncertain || importLoading
          || (creatingRoom && importMode && !importAreas.length) || (action.kind === "tableCreate" && importMode && !importTables.length)}>
          <BusyLabel busy={busy}>{visibleSubmitLabel}</BusyLabel>
        </button>
      </footer>
    </form>
  </BranchDialog>;
}
