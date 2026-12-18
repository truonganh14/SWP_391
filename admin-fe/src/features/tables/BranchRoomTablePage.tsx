import { Building2, CircleCheck, CircleX, Ellipsis, LayoutGrid, Plus, QrCode, Search, UsersRound } from "lucide-react";
import { useEffect, useEffectEvent, useMemo, useRef, useState } from "react";
import type { ReactNode } from "react";
import { BranchApiError, branchErrorMessage } from "@/features/branches/branch";
import { useBranchDetail } from "@/features/branches/useBranchDetail";
import Dropdown from "@/shared/Dropdown";
import RoomTableDialog from "./components/RoomTableDialog";
import type { RoomTableAction } from "./components/RoomTableDialog";
import TableQrDialog from "./qr/TableQrDialog";
import { joinRoomTables, moveDestinations, mutationNeedsReload, roomTableService, tableIsFree, tableOperates } from "./roomTable";
import type { RoomWithTables, Table } from "./roomTable";
import { copyTextToClipboard, downloadTableQrPng } from "./qr/tableQrService";
import { analyzeQrScope, customerQrBase, resolveQrRestaurant, tableQrEntries } from "./qr/tableQr";
import type { QrScope, TableQrEntry } from "./qr/tableQr";
import { applyTableStatusEvent, reconcileSnapshot, tableStatusService } from "./tableStatus";
import type { TableStatusEvent, TableStatusItem, TableStatusState } from "./tableStatus";
import { TableStatusRealtimeClient } from "./tableStatusRealtime";
import "./roomTable.css";

function Summary({ rooms, active, statuses }: { rooms: RoomWithTables[]; active: boolean; statuses?: TableStatusState }) {
  const all = rooms.flatMap(({ tables }) => tables);
  const operating = rooms.reduce((total, room) => total + room.tables.filter((table) => tableOperates(room, table, active)).length, 0);
  const available = statuses?.summary.available ?? rooms.reduce((total, room) => total + room.tables.filter((table) => tableIsFree(room, table, active)).length, 0);
  const occupied = statuses?.summary.occupied;
  const unavailable = statuses?.summary.unavailable;
  const stats = [
    { title: "Tổng số bàn", icon: LayoutGrid, value: all.length, note: `${operating} đang hoạt động`, tone: "total" },
    { title: "Đang có khách", icon: UsersRound, value: occupied, note: occupied == null ? "Đang tải trạng thái bàn" : "Bàn đang phục vụ", tone: "occupied" },
    { title: "Đang trống", icon: CircleCheck, value: available, note: "Bàn sẵn sàng phục vụ", tone: "free" },
    { title: "Không khả dụng", icon: CircleX, value: unavailable, note: unavailable == null ? "Đang tải trạng thái bàn" : "Bàn đang giữ", tone: "unavailable" },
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

function TableCard({ table, room, branchActive, canMove, onAction, onQr, qrEntry, status, onQuickCopyQr, onQuickDownloadQr }: {
  table: Table; room: RoomWithTables; branchActive: boolean; canMove: boolean; onAction: (action: RoomTableAction) => void;
  onQr?: (scope: QrScope) => void;
  qrEntry?: TableQrEntry;
  status?: TableStatusItem;
  onQuickCopyQr?: (entry: TableQrEntry) => void;
  onQuickDownloadQr?: (entry: TableQrEntry) => void;
}) {
  const free = status ? status.tableStatus === "AVAILABLE" : tableIsFree(room, table, branchActive);
  const label = table.isActive !== true ? "Đã ẩn" : room.isActive !== true ? "Khu vực đã ẩn"
    : !branchActive ? "Chi nhánh vô hiệu hóa" : status?.tableStatus === "OCCUPIED" ? "Đang có khách"
      : status?.tableStatus === "UNAVAILABLE" ? "Đang giữ" : status?.tableStatus === "DISABLED" ? "Vô hiệu hóa"
        : status ? "Trống" : table.isAvailable === false ? "Đang giữ" : "Chưa có trạng thái";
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
        {onQr && qrEntry && <>
          <button type="button" onClick={() => { close(); onQuickCopyQr?.(qrEntry); }}>Sao chép link QR</button>
          <button type="button" onClick={() => { close(); onQuickDownloadQr?.(qrEntry); }}>Tải QR (PNG)</button>
          <button type="button" onClick={() => { close(); onQr({ roomId: room.id, tableId: table.id }); }}>In QR bàn</button>
        </>}
      </>}</Actions>
    </div>
    <p>{table.capacity == null ? "Chưa có sức chứa" : `${table.capacity} người`}</p>
    <span className={`branch-badge ${free ? "branch-active" : ""}`}>{label}</span>
    {onQr && table.isDeleted !== true && <button type="button" className="button rt-qr"
      onClick={() => onQr({ roomId: room.id, tableId: table.id })}>
      <QrCode size={14} aria-hidden="true" /> Xem QR
    </button>}
  </li>;
}

function RoomSection({ room, tables, branchActive, canMove, onAction, onQr, qrByTableId, statusByTableId, onQuickCopyQr, onQuickDownloadQr }: {
  room: RoomWithTables; tables: Table[]; branchActive: boolean; canMove: boolean; onAction: (action: RoomTableAction) => void;
  onQr?: (scope: QrScope) => void;
  qrByTableId?: Map<string, TableQrEntry>;
  statusByTableId?: Map<string, TableStatusItem>;
  onQuickCopyQr?: (entry: TableQrEntry) => void;
  onQuickDownloadQr?: (entry: TableQrEntry) => void;
}) {
  const available = room.tables.filter((table) => statusByTableId?.get(table.id)?.tableStatus === "AVAILABLE"
    || (!statusByTableId?.has(table.id) && tableIsFree(room, table, branchActive))).length;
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
      {tables.map((table) => <TableCard key={table.id} table={table} room={room} branchActive={branchActive} canMove={canMove}
        status={statusByTableId?.get(table.id)}
        onAction={onAction} onQr={onQr} qrEntry={qrByTableId?.get(table.id)}
        onQuickCopyQr={onQuickCopyQr} onQuickDownloadQr={onQuickDownloadQr} />)}
    </ul> : <div className="rt-room-empty">
      <p>{room.tables.length ? "Không có bàn phù hợp với bộ lọc." : "Khu vực này chưa có bàn nào."}</p>
      {!room.tables.length && canAdd && <button className="button" type="button" onClick={() => onAction({ kind: "tableCreate", room })}>Thêm bàn</button>}
    </div>}
  </article>;
}

export default function BranchRoomTablePage() {
  const { branch, token, role, userRestaurantId, restaurant, onExpired, onNotice } = useBranchDetail();
  const qrRestaurant = useMemo(
    () => resolveQrRestaurant(role, restaurant, branch, userRestaurantId),
    [role, restaurant, branch, userRestaurantId],
  );
  const [rooms, setRooms] = useState<RoomWithTables[]>();
  const [statuses, setStatuses] = useState<TableStatusState>();
  const [statusError, setStatusError] = useState("");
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
  const realtimeClient = useRef<TableStatusRealtimeClient | null>(null);
  const realtimeConnected = useRef(false);
  const snapshotInFlight = useRef(false);
  const bufferedEvents = useRef<TableStatusEvent[]>([]);
  const currentStatus = useRef<TableStatusState>(undefined);
  const snapshotRequest = useRef<AbortController | null>(null);
  const expire = useEffectEvent(() => onExpired());

  const showStatus = (state: TableStatusState | undefined) => {
    currentStatus.current = state;
    setStatuses(state);
  };

  /** Snapshot doc truoc khi mat su kien thi van thieu: con khoang trong revision thi tai lai them mot lan. */
  const loadReconciled = async (signal: AbortSignal) => {
    let snapshot = await tableStatusService.snapshot(token, signal, branch.id);
    signal.throwIfAborted();
    let result = reconcileSnapshot(currentStatus.current, snapshot, bufferedEvents.current);
    if (result.needsReconciliation) {
      snapshot = await tableStatusService.snapshot(token, signal, branch.id);
      signal.throwIfAborted();
      result = reconcileSnapshot(currentStatus.current, snapshot, bufferedEvents.current);
    }
    showStatus(result.state);
    setStatusError("");
  };

  const refreshStatusSnapshot = useEffectEvent(async (triggeringEvent?: TableStatusEvent) => {
    snapshotRequest.current?.abort();
    const controller = new AbortController();
    snapshotRequest.current = controller;
    snapshotInFlight.current = true;
    bufferedEvents.current = triggeringEvent ? [triggeringEvent] : [];
    try {
      await loadReconciled(controller.signal);
    } catch (failure) {
      if (!controller.signal.aborted) {
        if (failure instanceof BranchApiError && failure.status === 401) expire();
        else setStatusError(branchErrorMessage(failure));
        const pending = bufferedEvents.current;
        bufferedEvents.current = [];
        if (pending.length) showStatus(pending.reduce((state, event) =>
          state ? applyTableStatusEvent(state, event).state : state, currentStatus.current));
      }
    } finally {
      if (snapshotRequest.current === controller) {
        snapshotRequest.current = null;
        snapshotInFlight.current = false;
        bufferedEvents.current = [];
      }
    }
  });

  const handleStatusEvent = useEffectEvent((event: TableStatusEvent) => {
    if (event.branchId !== branch.id) return;
    if (snapshotInFlight.current) {
      bufferedEvents.current.push(event);
      return;
    }
    const current = currentStatus.current;
    if (!current || current.branchId !== event.branchId) return;
    const result = applyTableStatusEvent(current, event);
    showStatus(result.state);
    if (result.needsReconciliation) void refreshStatusSnapshot(event);
  });

  const loadInitialStatus = useEffectEvent((signal: AbortSignal) => loadReconciled(signal));

  useEffect(() => {
    const controller = new AbortController();
    const { signal } = controller;
    const statusController = new AbortController();
    snapshotRequest.current?.abort();
    snapshotRequest.current = statusController;
    setRooms(undefined);
    currentStatus.current = undefined;
    setStatuses(undefined);
    setLoadError("");
    setStatusError("");
    snapshotInFlight.current = true;
    bufferedEvents.current = [];
    void (async () => {
      try {
        const api = roomTableService(token, signal);
        const [roomList, tableGroups] = await Promise.all([api.rooms(branch.id), api.tables(branch.id)]);
        if (!signal.aborted) {
          setRooms(joinRoomTables(branch, roomList, tableGroups));
        }
        try {
          await loadInitialStatus(statusController.signal);
        } catch (failure) {
          if (!signal.aborted && !statusController.signal.aborted) {
            if (failure instanceof BranchApiError && failure.status === 401) expire();
            else setStatusError(branchErrorMessage(failure));
          }
        }
      } catch (failure) {
        if (signal.aborted) return;
        statusController.abort();
        if (failure instanceof BranchApiError && failure.status === 401) expire();
        else setLoadError(branchErrorMessage(failure));
        controller.abort();
      } finally {
        if (snapshotRequest.current === statusController) {
          snapshotRequest.current = null;
          snapshotInFlight.current = false;
          bufferedEvents.current = [];
        }
      }
    })();
    return () => {
      controller.abort();
      statusController.abort();
      if (snapshotRequest.current === statusController) snapshotRequest.current = null;
      snapshotInFlight.current = false;
    };
  }, [token, branch.id, branch.restaurantId, attempt]);

  useEffect(() => {
    const client = new TableStatusRealtimeClient({
      token,
      onStatusChange: (status) => {
        if (status === "connected" && !realtimeConnected.current) {
          realtimeConnected.current = true;
          void refreshStatusSnapshot();
        }
      },
      onEvent: (event) => handleStatusEvent(event),
      onReconnected: () => void refreshStatusSnapshot(),
      onAuthError: () => expire(),
      onAccessError: (message) => setStatusError(message),
    });
    realtimeClient.current = client;
    client.subscribeBranch(branch.id);
    return () => {
      client.disconnect();
      realtimeConnected.current = false;
      if (realtimeClient.current === client) realtimeClient.current = null;
    };
  }, [token, branch.id]);

  useEffect(() => () => write.current?.abort(), []);

  function refresh() {
    setRooms(undefined);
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

  const branchActive = statuses?.branchActive ?? branch.isActive === true;
  const loadedRooms = rooms ?? [];
  const statusByTableId = useMemo(() => new Map((statuses?.tables ?? []).map((status) => [status.tableId, status])), [statuses]);
  const canViewQr = Boolean(rooms && qrRestaurant && branch.restaurantId === qrRestaurant.id);
  const qrBase = customerQrBase(import.meta.env.VITE_CUSTOMER_BASE_URL, import.meta.env.PROD, window.location.origin);
  const qrByTableId = useMemo(() => {
    if (!qrBase || !qrRestaurant || !rooms) return new Map<string, TableQrEntry>();
    return new Map(tableQrEntries(qrBase, qrRestaurant, branch, rooms, {}).map((entry) => [entry.table.id, entry]));
  }, [qrBase, qrRestaurant, branch, rooms]);
  const qrAnalysis = useMemo(
    () => (qrScope && rooms ? analyzeQrScope(qrBase, qrRestaurant, branch, rooms, qrScope) : undefined),
    [qrBase, qrRestaurant, branch, rooms, qrScope],
  );
  const qrSelectedRoom = useMemo(
    () => (qrScope?.roomId ? loadedRooms.find((room) => room.id === qrScope.roomId) : undefined),
    [loadedRooms, qrScope],
  );
  const qrSelectedTable = useMemo(
    () => (qrScope?.tableId
      ? loadedRooms.flatMap((room) => room.tables).find((table) => table.id === qrScope.tableId)
      : undefined),
    [loadedRooms, qrScope],
  );

  async function handleQuickCopyQr(entry: TableQrEntry) {
    const ok = await copyTextToClipboard(entry.url);
    onNotice(ok ? "Đã sao chép đường link QR." : "Không thể tự động sao chép đường link QR.");
  }

  async function handleQuickDownloadQr(entry: TableQrEntry) {
    const ok = await downloadTableQrPng(entry);
    onNotice(ok ? `Đã tải mã QR của ${entry.table.name}.` : "Không thể tạo ảnh PNG mã QR. Vui lòng thử lại.");
  }

  const normalize = (value: string) => value.normalize("NFD").replace(/\p{M}/gu, "").toLowerCase().replaceAll("đ", "d");
  const queryKey = normalize(query.trim());
  const visible = loadedRooms.filter((room) => showHidden || room.isActive === true).map((room) => ({
    room,
    matchesName: normalize(room.name).includes(queryKey),
    tables: room.tables.filter((table) => (showHidden || table.isActive === true)
      && (filter === "all" || (statusByTableId.has(table.id)
        ? statusByTableId.get(table.id)?.tableStatus === "AVAILABLE"
        : tableIsFree(room, table, branchActive)))
      && (normalize(room.name).includes(queryKey) || normalize(table.name).includes(queryKey))),
  })).filter(({ matchesName, tables }) => (filter === "all" && matchesName) || tables.length > 0);

  function sections(active: boolean) {
    return visible.filter(({ room }) => (room.isActive === true) === active).map(({ room, tables }) =>
      <RoomSection key={room.id} room={room} tables={tables} branchActive={branchActive}
        canMove={branchActive && moveDestinations(loadedRooms, room).length > 0} onAction={setAction}
        onQr={canViewQr ? setQrScope : undefined} qrByTableId={qrByTableId} statusByTableId={statusByTableId}
        onQuickCopyQr={(entry) => void handleQuickCopyQr(entry)}
        onQuickDownloadQr={(entry) => void handleQuickDownloadQr(entry)} />);
  }

  return <div className="room-table-page bd-content">
    {loadError ? <div className="surface branch-empty"><p role="alert">{loadError}</p>
      <button type="button" className="button" onClick={refresh}>Thử lại</button>
    </div> : !rooms ? <div className="surface rt-room" role="status" aria-label="Đang tải khu vực và bàn">
      <div className="branch-skeleton" aria-hidden="true" />
      <div className="rt-table-grid" aria-hidden="true">{[1, 2, 3].map((item) => <div className="branch-skeleton" key={item} />)}</div>
    </div> : <>
      <Summary rooms={rooms} active={branchActive} statuses={statuses} />
      {statusError && <p className="rt-inactive-note" role="status">Không thể đồng bộ trạng thái bàn: {statusError}{" "}
        <button type="button" className="button" onClick={() => void refreshStatusSnapshot()}>Thử đồng bộ lại</button>
      </p>}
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
    {action && rooms && <RoomTableDialog action={action} rooms={rooms} branchId={branch.id} busy={busy}
      error={actionError} uncertain={uncertain} onClose={close} onSubmit={(request, message) => void mutate(request, message)} />}
    {qrScope && qrAnalysis && canViewQr && qrRestaurant && rooms && <TableQrDialog
      mode={qrAnalysis.mode}
      title={qrAnalysis.mode === "table"
        ? (qrSelectedTable ? `QR – ${qrSelectedTable.name}` : "QR gọi món theo bàn")
        : qrAnalysis.mode === "room"
          ? `In QR khu vực – ${qrSelectedRoom?.name ?? "Khu vực"}`
          : `In toàn bộ QR chi nhánh – ${branch.name}`}
      roomName={qrSelectedRoom?.name}
      entries={qrAnalysis.entries}
      excludedCount={qrAnalysis.excludedInactive + qrAnalysis.excludedDeleted + qrAnalysis.excludedInvalid}
      unavailable={qrAnalysis.unavailableReason}
      restaurant={qrRestaurant}
      branchName={branch.name}
      onNotice={onNotice}
      onClose={() => setQrScope(undefined)} />}
  </div>;
}
