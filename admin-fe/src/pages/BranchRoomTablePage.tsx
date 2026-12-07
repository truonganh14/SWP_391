import { ArrowLeft, Building2, CalendarDays, ChevronRight, CircleCheck, Ellipsis, LayoutGrid, Plus, Search, UsersRound } from "lucide-react";
import { useEffect, useEffectEvent, useMemo, useRef, useState } from "react";
import type { ReactNode } from "react";
import { Link } from "react-router-dom";
import { BranchApiError, branchErrorMessage, branchService } from "../branch";
import type { Branch } from "../branch";
import Dropdown from "../components/Dropdown";
import RoomTableDialog from "../components/RoomTableDialog";
import type { RoomTableAction } from "../components/RoomTableDialog";
import TableQrDialog from "../components/TableQrDialog";
import { joinRoomTables, moveDestinations, mutationNeedsReload, roomTableService, tableIsFree, tableOperates } from "../roomTable";
import type { RoomWithTables, Table } from "../roomTable";
import { customerQrBase, tableQrEntries } from "../tableQr";
import type { QrRestaurant, QrScope } from "../tableQr";
import "../roomTable.css";

const branchTabs = [
  "Quản lý menu", "Quản lý phòng/bàn", "Quản lý nhân sự", "Báo cáo & thống kê", "Lịch sử hoạt động", "Cài đặt chi nhánh",
];

interface PageData {
  branch: Branch;
  rooms: RoomWithTables[];
}

function Summary({ rooms, active }: { rooms: RoomWithTables[]; active: boolean }) {
  const all = rooms.flatMap(({ tables }) => tables);
  const operating = rooms.reduce((total, room) => total + room.tables.filter((table) => tableOperates(room, table, active)).length, 0);
  const available = rooms.reduce((total, room) => total + room.tables.filter((table) => tableIsFree(room, table, active)).length, 0);
  const stats = [
    { title: "Tổng số bàn", icon: LayoutGrid, value: all.length, note: `${operating} đang hoạt động`, tone: "total" },
    { title: "Đang có khách", icon: UsersRound, note: "Chưa có dữ liệu trạng thái", tone: "occupied" },
    { title: "Đã đặt trước", icon: CalendarDays, note: "Chưa có dữ liệu trạng thái", tone: "reserved" },
    { title: "Đang trống", icon: CircleCheck, value: available, note: "Bàn sẵn sàng phục vụ", tone: "free" },
  ];
  return <div className="branch-summary room-table-summary">
    {stats.map(({ title, icon: Icon, value, note, tone }) => <section className={`surface branch-stat rt-stat-${tone}`} key={title}>
      <span className="branch-symbol"><Icon size={18} aria-hidden="true" /></span>
      <h2>{title}</h2><strong>{value ?? "—"}</strong><small>{note}</small>
    </section>)}
  </div>;
}

function Actions({ name, children }: { name: string; children: (close: () => void) => ReactNode }) {
  return <Dropdown label={`Thao tác ${name}`} trigger={<Ellipsis size={20} aria-hidden="true" />} variant="rt-actions">{children}</Dropdown>;
}

function TableCard({ table, room, branchActive, canMove, onAction, onQr }: {
  table: Table; room: RoomWithTables; branchActive: boolean; canMove: boolean; onAction: (action: RoomTableAction) => void;
  onQr?: (scope: QrScope) => void;
}) {
  const free = tableIsFree(room, table, branchActive);
  const label = table.isActive !== true ? "Đã ẩn" : room.isActive !== true ? "Khu vực đã ẩn"
    : !branchActive ? "Chi nhánh vô hiệu hóa" : free ? "Trống"
      : table.isAvailable === false ? "Đang giữ" : "Chưa có trạng thái";
  return <li className={`rt-table-card ${free ? "rt-table-free" : ""}`}>
    <div className="rt-card-heading">
      <h4>{table.name}</h4>
      <Actions name={table.name}>{(close) => <>
        <button type="button" onClick={() => { close(); onAction({ kind: "tableEdit", room, table }); }}>Chỉnh sửa bàn</button>
        <button type="button" disabled={!canMove} onClick={() => { close(); onAction({ kind: "move", room, table }); }}>Chuyển bàn</button>
        <button type="button" onClick={() => { close(); onAction({ kind: "tableStatus", room, table }); }}>
          {table.isActive === true ? "Vô hiệu hóa bàn" : "Kích hoạt bàn"}
        </button>
        {table.isActive === true && (free || table.isAvailable === false) &&
          <button type="button" onClick={() => { close(); onAction({ kind: "availability", room, table }); }}>
            {free ? "Giữ bàn" : "Giải phóng bàn"}
          </button>}
      </>}</Actions>
    </div>
    <p>{table.capacity == null ? "Chưa có sức chứa" : `${table.capacity} người`}</p>
    <span className={`branch-badge ${free ? "branch-active" : ""}`}>{label}</span>
    {onQr && table.isDeleted !== true && <button type="button" className="button rt-qr"
      onClick={() => onQr({ roomId: room.id, tableId: table.id })}>Xem QR</button>}
  </li>;
}

function RoomSection({ room, tables, branchActive, canMove, onAction, onQr }: {
  room: RoomWithTables; tables: Table[]; branchActive: boolean; canMove: boolean; onAction: (action: RoomTableAction) => void;
  onQr?: (scope: QrScope) => void;
}) {
  const available = room.tables.filter((table) => tableIsFree(room, table, branchActive)).length;
  const canAdd = branchActive && room.isActive === true;
  return <article className="surface rt-room" aria-label={room.name}>
    <header className="rt-room-header">
      <span className="branch-symbol"><Building2 size={20} aria-hidden="true" /></span>
      <div className="rt-room-name">
        <h3>{room.name}</h3>
        <p>{room.numberOfTable} bàn · {available} trống</p>
      </div>
      <span className={`branch-badge ${room.isActive === true ? "branch-active" : ""}`}>{room.isActive === true ? "Hoạt động" : "Đã ẩn"}</span>
      <div className="rt-room-controls">
        {onQr && <button className="button" type="button" onClick={() => onQr({ roomId: room.id })}>In QR khu vực</button>}
        {canAdd && <button className="button" type="button" onClick={() => onAction({ kind: "tableCreate", room })}><Plus size={16} /> Thêm Bàn</button>}
        {room.isActive !== true && <button className="button" type="button" onClick={() => onAction({ kind: "roomStatus", room })}>Kích hoạt khu vực</button>}
        <Actions name={room.name}>{(close) => <>
          <button type="button" onClick={() => { close(); onAction({ kind: "roomEdit", room }); }}>Sửa khu vực</button>
          <button type="button" disabled={!canMove || !room.tables.length}
            onClick={() => { close(); onAction({ kind: "move", room }); }}>Chuyển bàn</button>
          {room.isActive === true && <button type="button" onClick={() => { close(); onAction({ kind: "roomStatus", room }); }}>Ẩn khu vực</button>}
        </>}</Actions>
      </div>
    </header>
    {tables.length ? <ul className="rt-table-grid">
      {tables.map((table) => <TableCard key={table.id} table={table} room={room} branchActive={branchActive} canMove={canMove} onAction={onAction} onQr={onQr} />)}
    </ul> : <div className="rt-room-empty">
      <p>{room.tables.length ? "Không có bàn phù hợp với bộ lọc." : "Khu vực này chưa có bàn nào."}</p>
      {!room.tables.length && canAdd && <button className="button" type="button" onClick={() => onAction({ kind: "tableCreate", room })}>Thêm bàn</button>}
    </div>}
  </article>;
}

export default function BranchRoomTablePage({ branchId, token, dashboardPath, branchesPath, qrRestaurant, onExpired, onNotice }: {
  branchId: string; token: string; dashboardPath: string; branchesPath: string; qrRestaurant?: QrRestaurant;
  onExpired: () => void; onNotice: (message: string) => void;
}) {
  const [data, setData] = useState<PageData>();
  const [loadError, setLoadError] = useState("");
  const [attempt, setAttempt] = useState(0);
  const [showHidden, setShowHidden] = useState(false);
  const [filter, setFilter] = useState<"all" | "free">("all");
  const [query, setQuery] = useState("");
  const [action, setAction] = useState<RoomTableAction>();
  const [qrScope, setQrScope] = useState<QrScope>();
  const [busy, setBusy] = useState(false);
  const [actionError, setActionError] = useState("");
  const [uncertain, setUncertain] = useState(false);
  const write = useRef<AbortController>(null);
  const expire = useEffectEvent(onExpired);

  useEffect(() => {
    const controller = new AbortController();
    const { signal } = controller;
    void (async () => {
      try {
        const branch = await branchService.detail(token, signal, branchId);
        if (branch?.id !== branchId || branch.isDeleted === true) throw new BranchApiError(404, "BRANCH_NOT_FOUND");
        const api = roomTableService(token, signal);
        const [rooms, tables] = await Promise.all([api.rooms(branch.id), api.tables(branch.id)]);
        if (!signal.aborted) setData({ branch, rooms: joinRoomTables(branch, rooms, tables) });
      } catch (failure) {
        if (signal.aborted) return;
        if (failure instanceof BranchApiError && failure.status === 401) expire();
        else setLoadError(branchErrorMessage(failure));
        controller.abort();
      }
    })();
    return () => controller.abort();
  }, [token, branchId, attempt]);

  useEffect(() => () => write.current?.abort(), []);

  function refresh() {
    setData(undefined);
    setLoadError("");
    setAttempt((value) => value + 1);
  }

  function close() {
    if (write.current) return;
    setAction(undefined);
    setActionError("");
    if (uncertain) refresh();
    setUncertain(false);
  }

  async function mutate(request: (api: ReturnType<typeof roomTableService>) => Promise<unknown>, message: string) {
    if (write.current || uncertain) return;
    const controller = new AbortController();
    write.current = controller;
    setBusy(true);
    setActionError("");
    try {
      await request(roomTableService(token, controller.signal));
      if (controller.signal.aborted) return;
      setAction(undefined);
      refresh();
      onNotice(message);
    } catch (failure) {
      if (controller.signal.aborted) return;
      if (failure instanceof BranchApiError && failure.status === 401) onExpired();
      else {
        setActionError(branchErrorMessage(failure));
        setUncertain(mutationNeedsReload(failure));
      }
    } finally {
      write.current = null;
      if (!controller.signal.aborted) setBusy(false);
    }
  }

  const branchActive = data?.branch.isActive === true;
  const rooms = data?.rooms ?? [];
  const canViewQr = !!data && !!qrRestaurant && data.branch.restaurantId === qrRestaurant.id;
  const qrBase = customerQrBase(import.meta.env.VITE_CUSTOMER_BASE_URL, import.meta.env.PROD, window.location.origin);
  const qrEntries = useMemo(() => qrBase && qrRestaurant && data && qrScope
    ? tableQrEntries(qrBase, qrRestaurant, data.branch, data.rooms, qrScope) : [], [qrBase, qrRestaurant, data, qrScope]);
  const qrMode = qrScope?.tableId ? "table" : qrScope?.roomId ? "room" : "branch";
  const qrUnavailable = !qrBase ? "Chưa cấu hình địa chỉ Customer Frontend hợp lệ để tạo mã QR."
    : qrEntries.length ? "" : qrMode === "table" ? "Bàn này hiện chưa đủ điều kiện tạo mã QR."
      : "Không có bàn đang hoạt động đủ điều kiện tạo mã QR.";
  const normalize = (value: string) => value.normalize("NFD").replace(/\p{M}/gu, "").toLowerCase().replaceAll("đ", "d");
  const queryKey = normalize(query.trim());
  const visible = rooms.filter((room) => showHidden || room.isActive === true).map((room) => ({
    room,
    matchesName: normalize(room.name).includes(queryKey),
    tables: room.tables.filter((table) => (showHidden || table.isActive === true)
      && (filter === "all" || tableIsFree(room, table, branchActive))
      && (normalize(room.name).includes(queryKey) || normalize(table.name).includes(queryKey))),
  })).filter(({ matchesName, tables }) => (filter === "all" && matchesName) || tables.length > 0);

  function sections(active: boolean) {
    return visible.filter(({ room }) => (room.isActive === true) === active).map(({ room, tables }) =>
      <RoomSection key={room.id} room={room} tables={tables} branchActive={branchActive}
        canMove={branchActive && moveDestinations(rooms, room).length > 0} onAction={setAction}
        onQr={canViewQr ? setQrScope : undefined} />);
  }

  return <section className="branch-page room-table-page">
    <nav className="branch-breadcrumb" aria-label="Đường dẫn">
      <Link to={dashboardPath}>Dashboard</Link><ChevronRight size={14} aria-hidden="true" />
      <Link to={branchesPath}>Chi Nhánh</Link><ChevronRight size={14} aria-hidden="true" />
      <span aria-current="page">{data?.branch.name ?? "Quản lý phòng/bàn"}</span>
    </nav>
    <header className="rt-page-header">
      <Link className="button" to={branchesPath}><ArrowLeft size={16} /> Quay lại danh sách chi nhánh</Link>
      <h1>{data?.branch.name ?? "Quản lý phòng/bàn"}</h1>
    </header>
    <nav aria-label="Chức năng chi nhánh" className="rt-tabs">
      {branchTabs.map((tab) => tab === "Quản lý phòng/bàn"
        ? <span aria-current="page" key={tab}>{tab}</span>
        : <span aria-disabled="true" title="Chưa triển khai" key={tab}>{tab}</span>)}
    </nav>
    {loadError ? <div className="surface branch-empty"><p role="alert">{loadError}</p>
      <button type="button" className="button" onClick={refresh}>Thử lại</button>
    </div> : !data ? <div className="surface rt-room" role="status" aria-label="Đang tải khu vực và bàn">
      <div className="branch-skeleton" aria-hidden="true" />
      <div className="rt-table-grid" aria-hidden="true">{[1, 2, 3].map((item) => <div className="branch-skeleton" key={item} />)}</div>
    </div> : <>
      <Summary rooms={rooms} active={branchActive} />
      <div className="rt-toolbar">
        <div className="branch-search"><Search size={18} aria-hidden="true" />
          <input type="search" aria-label="Tìm khu vực hoặc bàn" placeholder="Tìm khu vực hoặc bàn…" value={query} onChange={(event) => setQuery(event.target.value)} />
        </div>
        <div className="branch-filters" role="group" aria-label="Lọc trạng thái bàn">
          <button type="button" aria-pressed={filter === "all"} onClick={() => setFilter("all")}>Tất cả</button>
          <button type="button" aria-pressed={filter === "free"} onClick={() => setFilter("free")}>Trống</button>
        </div>
        <label className="branch-check"><input type="checkbox" checked={showHidden} onChange={(event) => setShowHidden(event.target.checked)} />
          Hiển thị khu vực / bàn đã ẩn
        </label>
        {canViewQr && <button className="button" type="button" onClick={() => setQrScope({})}>In toàn bộ QR chi nhánh</button>}
        <button className="button primary" type="button" disabled={!branchActive} onClick={() => setAction({ kind: "roomCreate" })}>
          <Plus size={17} /> Thêm Khu Vực
        </button>
      </div>
      {!branchActive && <p className="rt-inactive-note">Chi nhánh đang vô hiệu hóa. Kích hoạt chi nhánh để thêm khu vực, thêm bàn hoặc chuyển bàn.</p>}
      {!visible.length && <div className="surface branch-empty">
        <p>{!rooms.length ? "Chi nhánh chưa có khu vực nào." : "Không tìm thấy khu vực hoặc bàn phù hợp."}</p>
        {!rooms.length && branchActive && <button className="button primary" type="button" onClick={() => setAction({ kind: "roomCreate" })}>Thêm khu vực đầu tiên</button>}
      </div>}
      {sections(true)}
      {visible.some(({ room }) => room.isActive !== true) && <section className="rt-hidden" aria-labelledby="rt-hidden-title">
        <h2 id="rt-hidden-title">Đã ẩn</h2>{sections(false)}
      </section>}
    </>}
    {action && data && <RoomTableDialog action={action} rooms={rooms} branchId={data.branch.id} busy={busy}
      error={actionError} uncertain={uncertain} onClose={close} onSubmit={(request, message) => void mutate(request, message)} />}
    {qrScope && canViewQr && qrRestaurant && data && <TableQrDialog mode={qrMode}
      title={qrMode === "table" ? "QR gọi món theo bàn" : qrMode === "room" ? "QR khu vực" : "QR chi nhánh"}
      entries={qrEntries} unavailable={qrUnavailable} restaurant={qrRestaurant} branchName={data.branch.name}
      onClose={() => setQrScope(undefined)} />}
  </section>;
}
