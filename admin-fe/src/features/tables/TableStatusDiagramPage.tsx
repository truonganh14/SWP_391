import {
  Building2, ChevronRight, Clock3, QrCode, RefreshCw, Search, UsersRound,
  Wifi, WifiOff, X,
} from "lucide-react";
import { memo, useCallback, useEffect, useEffectEvent, useMemo, useRef, useState } from "react";
import { Link } from "react-router-dom";
import type { AdminProfile } from "@/shared/auth";
import { BranchApiError, branchErrorMessage, branchService } from "@/features/branches/branch";
import type { Branch, BranchManager } from "@/features/branches/branch";
import BranchDialog, { BusyLabel } from "@/shared/BranchDialog";
import TableQrDialog from "./qr/TableQrDialog";
import TableStatusDetailPanel from "./components/TableStatusDetailPanel";
import TransferTableDialog from "./components/TransferTableDialog";
import type { RestaurantProfile } from "@/features/restaurant/restaurant";
import { roomTableService } from "./roomTable";
import type { Room } from "./roomTable";
import { customerQrBase, resolveQrRestaurant } from "./qr/tableQr";
import {
  applyTableStatusEvent, buildRoomTabs, filterTableStatusItems, qrEntryForTableStatus,
  reconcileSnapshot, tableStatusLabels, tableStatusService,
} from "./tableStatus";
import type {
  StatusFilter, TableStatusEvent, TableStatusItem, TableStatusState,
} from "./tableStatus";
import { TableStatusRealtimeClient } from "./tableStatusRealtime";
import type { RealtimeConnectionState } from "./tableStatusRealtime";
import { canAccessTableOrdersAndPayment } from "./tableSessionPayment";
import "../branches/branch.css";
import "./tableStatus.css";

interface Props {
  token: string;
  profile: AdminProfile;
  restaurant?: RestaurantProfile;
  dashboardPath: string;
  onExpired: () => void;
  onNotice: (message: string) => void;
}

const TableStatusCard = memo(function TableStatusCard({
  table, showRoom, selected, canViewQr, onSelect, onOpenQr,
}: {
  table: TableStatusItem;
  showRoom: boolean;
  selected: boolean;
  canViewQr: boolean;
  onSelect: (tableId: string) => void;
  onOpenQr: (table: TableStatusItem) => void;
}) {
  const tone = table.tableStatus.toLowerCase();
  const label = tableStatusLabels[table.tableStatus];

  return (
    <article
      className={`ts-card ts-card-${tone}${selected ? " ts-card-selected" : ""}`}
      aria-label={`${table.tableName}, ${label}`}
    >
      <button
        type="button"
        className="ts-card-select"
        aria-pressed={selected}
        onClick={() => onSelect(table.tableId)}
      >
        <div className="ts-card-top">
          <h3>{table.tableName}</h3>
          <span className={`ts-status-pill ts-pill-${tone}`}>
            <span className="ts-dot" aria-hidden="true" />
            {label}
          </span>
        </div>
        <div className="ts-card-meta">
          {showRoom && table.roomName && <span>{table.roomName}</span>}
          <span>
            <UsersRound size={13} aria-hidden="true" />{" "}
            {table.capacity == null ? "Chưa rõ sức chứa" : `${table.capacity} người`}
          </span>
        </div>
        {table.guestSessionOpen && (
          <span className="ts-session-chip">
            <Clock3 size={12} aria-hidden="true" /> Phiên khách đang mở
          </span>
        )}
      </button>
      {canViewQr && table.tableStatus !== "DISABLED" && (
        <div className="ts-card-actions">
          <button
            type="button"
            className="button button-small ts-card-qr"
            aria-label={`Xem QR ${table.tableName}`}
            onClick={() => onOpenQr(table)}
          >
            <QrCode size={14} aria-hidden="true" /> Xem QR
          </button>
        </div>
      )}
    </article>
  );
});

export default function TableStatusDiagramPage({
  token, profile, restaurant, dashboardPath, onExpired, onNotice,
}: Props) {
  const isOwner = profile.role === "OWNER";
  const isOwnerOrManager = isOwner || profile.role === "MANAGER";
  const canReleaseUnavailable = isOwnerOrManager || profile.role === "STAFF";

  // Branch list (for OWNER / MANAGER) or single assigned branch (for STAFF / KDS)
  const [branches, setBranches] = useState<Branch<BranchManager>[]>();
  const [branchListError, setBranchListError] = useState("");
  const [branchListAttempt, setBranchListAttempt] = useState(0);
  const [selectedBranchId, setSelectedBranchId] = useState<string>(() =>
    !isOwnerOrManager && profile.branchId ? profile.branchId : "");

  // Branch snapshot & rooms
  const [statusState, setStatusState] = useState<TableStatusState>();
  const [rooms, setRooms] = useState<Room[]>([]);
  const [snapshotLoading, setSnapshotLoading] = useState(false);
  const [snapshotError, setSnapshotError] = useState("");
  const [syncing, setSyncing] = useState(false);

  // Filters & selection
  const [selectedRoomId, setSelectedRoomId] = useState("ALL");
  const [statusFilter, setStatusFilter] = useState<StatusFilter>("ALL");
  const [searchInput, setSearchInput] = useState("");
  const [debouncedSearch, setDebouncedSearch] = useState("");
  const [selectedTableId, setSelectedTableId] = useState<string>();

  // Realtime state
  const [realtimeState, setRealtimeState] = useState<RealtimeConnectionState>("disconnected");
  const [realtimeAccessError, setRealtimeAccessError] = useState("");

  // QR dialog & release confirmation dialog
  const [qrTable, setQrTable] = useState<TableStatusItem>();
  const [releaseTarget, setReleaseTarget] = useState<TableStatusItem>();
  const [transferSource, setTransferSource] = useState<TableStatusItem>();
  const [releaseBusy, setReleaseBusy] = useState(false);
  const [releaseError, setReleaseError] = useState("");

  const currentStatus = useRef<TableStatusState>(undefined);
  const snapshotRequest = useRef<{ branchId: string; controller: AbortController; events: TableStatusEvent[] }>(null);
  const roomRequest = useRef<AbortController>(null);
  const releaseRequest = useRef<AbortController>(null);
  const realtimeClient = useRef<TableStatusRealtimeClient | null>(null);
  const activeBranchRef = useRef(selectedBranchId);
  activeBranchRef.current = selectedBranchId;

  const expire = useEffectEvent(() => {
    realtimeClient.current?.disconnect();
    realtimeClient.current = null;
    onExpired();
  });

  // Debounce search input (200ms)
  useEffect(() => {
    const timer = window.setTimeout(() => setDebouncedSearch(searchInput), 200);
    return () => window.clearTimeout(timer);
  }, [searchInput]);

  // Cleanup on unmount
  useEffect(() => () => {
    releaseRequest.current?.abort();
    realtimeClient.current?.disconnect();
    realtimeClient.current = null;
  }, []);

  // Load accessible branches for OWNER / MANAGER
  useEffect(() => {
    if (!isOwnerOrManager) {
      setBranches([]);
      setSelectedBranchId(profile.branchId ?? "");
      return;
    }
    const controller = new AbortController();
    setBranchListError("");
    void branchService.list(token, controller.signal).then((items) => {
      if (controller.signal.aborted) return;
      if (!Array.isArray(items)) throw new BranchApiError(502);
      setBranches(items);
      setSelectedBranchId((current) => {
        if (current && items.some((b) => b.id === current)) return current;
        const firstActive = items.find((b) => b.isActive === true);
        return firstActive?.id ?? items[0]?.id ?? "";
      });
    }).catch((failure: unknown) => {
      if (controller.signal.aborted) return;
      if (failure instanceof BranchApiError && failure.status === 401) {
        expire();
        return;
      }
      setBranchListError(branchErrorMessage(failure));
    });
    return () => controller.abort();
  }, [token, isOwnerOrManager, profile.branchId, branchListAttempt]);

  const loadRooms = useCallback(async (branchId: string) => {
    if (!isOwnerOrManager || !branchId || activeBranchRef.current !== branchId || roomRequest.current) return;
    const controller = new AbortController();
    roomRequest.current = controller;
    try {
      const rooms = await roomTableService(token, controller.signal).rooms(branchId);
      if (!controller.signal.aborted && activeBranchRef.current === branchId) setRooms(rooms);
    } catch {
      // The snapshot still supplies rooms that contain tables.
      if (!controller.signal.aborted && activeBranchRef.current === branchId) setRooms([]);
    } finally {
      if (roomRequest.current === controller) roomRequest.current = null;
    }
  }, [token, isOwnerOrManager]);

  const loadSnapshot = useCallback(async (
    branchId: string, background = false, triggeringEvent?: TableStatusEvent,
  ) => {
    if (!branchId || activeBranchRef.current !== branchId) return;
    const previousRequest = snapshotRequest.current;
    previousRequest?.controller.abort();
    const controller = new AbortController();
    const events = previousRequest?.branchId === branchId ? previousRequest.events : [];
    if (triggeringEvent) events.push(triggeringEvent);
    const request = { branchId, controller, events };
    snapshotRequest.current = request;
    setSnapshotError("");
    if (background) setSyncing(true);
    else setSnapshotLoading(true);

    try {
      let snapshot = await tableStatusService.snapshot(token, controller.signal, branchId);
      if (controller.signal.aborted || activeBranchRef.current !== branchId) return;
      let result = reconcileSnapshot(currentStatus.current, snapshot, events);
      if (result.needsReconciliation) {
        // The first snapshot can predate a gap that arrived while it was in flight.
        snapshot = await tableStatusService.snapshot(token, controller.signal, branchId);
        if (controller.signal.aborted || activeBranchRef.current !== branchId) return;
        result = reconcileSnapshot(currentStatus.current, snapshot, events);
      }
      currentStatus.current = result.state;
      setStatusState(result.state);
      setRealtimeAccessError("");
    } catch (failure) {
      if (controller.signal.aborted || activeBranchRef.current !== branchId) return;
      if (failure instanceof BranchApiError && failure.status === 401) {
        expire();
        return;
      }
      setSnapshotError(branchErrorMessage(failure));
    } finally {
      if (snapshotRequest.current === request) {
        snapshotRequest.current = null;
        setSnapshotLoading(false);
        setSyncing(false);
      }
    }
  }, [token]);

  const refreshBranch = useCallback((branchId: string, background: boolean) => {
    void loadSnapshot(branchId, background);
    void loadRooms(branchId);
  }, [loadSnapshot, loadRooms]);

  const handleIncomingEvent = useEffectEvent((event: TableStatusEvent) => {
    if (event.branchId !== activeBranchRef.current) return;
    const request = snapshotRequest.current;
    if (request?.branchId === event.branchId) {
      request.events.push(event);
      return;
    }
    const current = currentStatus.current;
    if (!current || current.branchId !== event.branchId) return;
    const result = applyTableStatusEvent(current, event);
    currentStatus.current = result.state;
    setStatusState(result.state);
    if (result.needsReconciliation) {
      void loadSnapshot(event.branchId, true, event);
    }
  });

  const handleReconnected = useEffectEvent((branchId: string) => {
    if (branchId === activeBranchRef.current) {
      // Empty room changes have no table event, so refresh rooms after reconnect.
      refreshBranch(branchId, true);
    }
  });

  // Maintain single WebSocket/STOMP client per token lifecycle
  useEffect(() => {
    if (!token) return;
    const client = new TableStatusRealtimeClient({
      token,
      onStatusChange: setRealtimeState,
      onEvent: handleIncomingEvent,
      onReconnected: handleReconnected,
      onAuthError: () => expire(),
      onAccessError: (message) => setRealtimeAccessError(message),
    });
    realtimeClient.current = client;
    if (activeBranchRef.current) {
      client.subscribeBranch(activeBranchRef.current);
    }
    return () => {
      client.disconnect();
      if (realtimeClient.current === client) realtimeClient.current = null;
    };
  }, [token]);

  // Switch branch: clear old selection & room filter, load new snapshot, switch STOMP subscription cleanly
  useEffect(() => {
    setSelectedTableId(undefined);
    setSelectedRoomId("ALL");
    setStatusFilter("ALL");
    setQrTable(undefined);
    setReleaseTarget(undefined);
    setTransferSource(undefined);
    setRealtimeAccessError("");
    currentStatus.current = undefined;
    setStatusState(undefined);
    setRooms([]);
    setSnapshotLoading(false);
    setSyncing(false);
    if (!selectedBranchId) {
      realtimeClient.current?.unsubscribeAll();
      return;
    }
    refreshBranch(selectedBranchId, false);
    realtimeClient.current?.subscribeBranch(selectedBranchId);
    return () => {
      snapshotRequest.current?.controller.abort();
      snapshotRequest.current = null;
      roomRequest.current?.abort();
      roomRequest.current = null;
    };
  }, [selectedBranchId, refreshBranch]);

  const selectedBranch = useMemo(
    () => branches?.find((item) => item.id === selectedBranchId),
    [branches, selectedBranchId],
  );

  const selectedBranchName = selectedBranch?.name ?? (selectedBranchId ? "Chi nhánh được phân công" : "");

  const branchStatus = statusState?.branchId === selectedBranchId ? statusState : undefined;
  const tables = branchStatus?.tables ?? [];
  const summary = branchStatus?.summary ?? {
    totalTables: 0, available: 0, occupied: 0, unavailable: 0, disabled: 0,
  };

  const roomTabs = useMemo(
    () => buildRoomTabs(tables, rooms, selectedBranchId),
    [tables, rooms, selectedBranchId],
  );

  // Reset selectedRoomId if room disappears after refresh
  useEffect(() => {
    if (selectedRoomId !== "ALL" && !roomTabs.some((room) => room.id === selectedRoomId)) {
      setSelectedRoomId("ALL");
    }
  }, [selectedRoomId, roomTabs]);

  const filteredTables = useMemo(
    () => filterTableStatusItems(tables, { roomId: selectedRoomId, status: statusFilter, query: debouncedSearch }),
    [tables, selectedRoomId, statusFilter, debouncedSearch],
  );

  const selectedTable = useMemo(
    () => (selectedTableId ? tables.find((item) => item.tableId === selectedTableId) : undefined),
    [tables, selectedTableId],
  );

  // QR Integration (reusing WF2-09 TableQrDialog & tableQrEntries for Owner and assigned Manager)
  const qrBase = customerQrBase(import.meta.env.VITE_CUSTOMER_BASE_URL, import.meta.env.PROD, window.location.origin);
  const qrRestaurant = useMemo(
    () => resolveQrRestaurant(profile.role, restaurant, selectedBranch, profile.restaurantId),
    [profile.role, restaurant, selectedBranch, profile.restaurantId],
  );
  const canViewQr = Boolean(qrRestaurant && selectedBranch && selectedBranch.restaurantId === qrRestaurant.id);

  const selectedTableQrUrl = useMemo(() => {
    if (!canViewQr || !qrBase || !qrRestaurant || !selectedBranch || !selectedTable) return undefined;
    return qrEntryForTableStatus(qrBase, qrRestaurant, selectedBranch, selectedTable)[0]?.url;
  }, [canViewQr, qrBase, qrRestaurant, selectedBranch, selectedTable]);

  const qrDialogEntries = useMemo(() => {
    if (!canViewQr || !qrBase || !qrRestaurant || !selectedBranch || !qrTable) return [];
    return qrEntryForTableStatus(qrBase, qrRestaurant, selectedBranch, qrTable);
  }, [canViewQr, qrBase, qrRestaurant, selectedBranch, qrTable]);

  const qrUnavailable = !qrBase
    ? "Chưa cấu hình địa chỉ Customer Frontend hợp lệ để tạo mã QR."
    : qrDialogEntries.length ? "" : "Bàn này hiện chưa đủ điều kiện tạo mã QR gọi món.";

  const handleSelectTable = useCallback((tableId: string) => {
    setSelectedTableId(tableId);
  }, []);

  const handleOpenQr = useCallback((item: TableStatusItem) => {
    setQrTable(item);
  }, []);

  const handleCloseDetail = useCallback(() => {
    setSelectedTableId(undefined);
  }, []);

  async function confirmReleaseTable() {
    if (!releaseTarget || releaseBusy || releaseRequest.current) return;
    const controller = new AbortController();
    releaseRequest.current = controller;
    setReleaseBusy(true);
    setReleaseError("");
    try {
      await roomTableService(token, controller.signal).availability(releaseTarget.tableId, true);
      if (controller.signal.aborted) return;
      const targetName = releaseTarget.tableName;
      setReleaseTarget(undefined);
      onNotice(`Đã giải phóng ${targetName}.`);
      void loadSnapshot(selectedBranchId, true);
    } catch (failure) {
      if (controller.signal.aborted) return;
      if (failure instanceof BranchApiError && failure.status === 401) expire();
      else setReleaseError(branchErrorMessage(failure));
    } finally {
      releaseRequest.current = null;
      if (!controller.signal.aborted) setReleaseBusy(false);
    }
  }

  const connectionBadge = syncing
    ? { tone: "syncing", label: "Đang đồng bộ", icon: RefreshCw }
    : realtimeState === "connected"
      ? { tone: "connected", label: "Đang hoạt động", icon: Wifi }
      : realtimeState === "reconnecting"
        ? { tone: "reconnecting", label: "Đang kết nối lại", icon: WifiOff }
        : realtimeState === "connecting"
          ? { tone: "connecting", label: "Đang kết nối", icon: Wifi }
          : { tone: "disconnected", label: "Mất kết nối", icon: WifiOff };
  const ConnectionIcon = connectionBadge.icon;

  const summaryCards: { key: StatusFilter; label: string; count: number; tone: string }[] = [
    { key: "ALL", label: "Tất cả", count: summary.totalTables, tone: "all" },
    { key: "OCCUPIED", label: "Có khách", count: summary.occupied, tone: "occupied" },
    { key: "AVAILABLE", label: "Trống", count: summary.available, tone: "available" },
    { key: "UNAVAILABLE", label: "Không khả dụng", count: summary.unavailable, tone: "unavailable" },
    { key: "DISABLED", label: "Vô hiệu hóa", count: summary.disabled, tone: "disabled" },
  ];

  const isFiltered = selectedRoomId !== "ALL" || statusFilter !== "ALL" || debouncedSearch.trim().length > 0;
  const noBranches = isOwnerOrManager
    ? Boolean(branches && branches.length === 0)
    : !selectedBranchId;

  return (
    <section className="branch-page ts-page">
      <nav className="branch-breadcrumb" aria-label="Đường dẫn">
        <Link to={dashboardPath}>Dashboard</Link>
        <ChevronRight size={14} aria-hidden="true" />
        <span aria-current="page">Bàn &amp; Đơn Hàng</span>
      </nav>

      <header className="ts-page-header">
        <div>
          <p className="branch-eyebrow">Vận hành thời gian thực</p>
          <h1>Sơ Đồ Trạng Thái Bàn</h1>
        </div>
        <div
          className={`ts-conn-badge ts-conn-${connectionBadge.tone}`}
          role="status"
          aria-live="polite"
        >
          <ConnectionIcon size={15} className={syncing ? "restaurant-spin" : undefined} aria-hidden="true" />
          <span>{connectionBadge.label}</span>
        </div>
      </header>

      {(realtimeState === "reconnecting" || realtimeState === "error") && selectedBranchId && (
        <div className="ts-banner" role="status">
          <WifiOff size={16} aria-hidden="true" />
          <span>
            {realtimeAccessError || "Đang mất kết nối realtime. Đang đồng bộ lại dữ liệu..."}
          </span>
        </div>
      )}

      {/* Top Toolbar */}
      <div className="ts-toolbar">
        <div className="branch-search ts-search">
          <Search size={17} aria-hidden="true" />
          <input
            type="search"
            aria-label="Tìm bàn"
            placeholder="Tìm bàn..."
            value={searchInput}
            onChange={(event) => setSearchInput(event.target.value)}
          />
          {searchInput && (
            <button
              type="button"
              className="branch-icon-button"
              aria-label="Xóa tìm kiếm"
              onClick={() => setSearchInput("")}
            >
              <X size={15} />
            </button>
          )}
        </div>

        {isOwnerOrManager ? (
          <label className="ts-branch-select">
            <Building2 size={16} aria-hidden="true" />
            <select
              aria-label="Chọn chi nhánh"
              value={selectedBranchId}
              disabled={!branches?.length}
              onChange={(event) => setSelectedBranchId(event.target.value)}
            >
              {!branches?.length && <option value="">Chưa có chi nhánh</option>}
              {branches?.map((branch) => (
                <option key={branch.id} value={branch.id}>
                  {branch.name}{branch.isActive === true ? "" : " (Vô hiệu hóa)"}
                </option>
              ))}
            </select>
          </label>
        ) : (
          <div className="ts-branch-static">
            <Building2 size={16} aria-hidden="true" />
            <span>{selectedBranchName || "Chưa được phân công chi nhánh"}</span>
          </div>
        )}

        <button
          type="button"
          className="button ts-refresh-btn"
          disabled={!selectedBranchId || snapshotLoading || syncing}
          onClick={() => refreshBranch(selectedBranchId, true)}
        >
          <RefreshCw size={15} className={syncing || snapshotLoading ? "restaurant-spin" : undefined} aria-hidden="true" />
          Làm mới
        </button>
      </div>

      {/* Main Content */}
      {branchListError ? (
        <div className="surface branch-empty">
          <p role="alert">{branchListError}</p>
          <button
            type="button"
            className="button primary"
            onClick={() => setBranchListAttempt((value) => value + 1)}
          >
            Thử lại
          </button>
        </div>
      ) : isOwnerOrManager && !branches ? (
        <div className="ts-skeleton-wrap" role="status" aria-label="Đang tải danh sách chi nhánh">
          <div className="surface branch-skeleton ts-skeleton-bar" aria-hidden="true" />
          <div className="ts-skeleton-grid" aria-hidden="true">
            {[1, 2, 3, 4].map((item) => <div key={item} className="surface branch-skeleton" />)}
          </div>
        </div>
      ) : noBranches ? (
        <div className="surface branch-empty">
          <p>Chưa có chi nhánh.</p>
          {isOwner && (
            <Link className="button primary" to={`${dashboardPath}/branches`}>
              Đi tới Quản Lý Chi Nhánh
            </Link>
          )}
        </div>
      ) : (
        <div className="ts-workspace">
          {/* LEFT: Room Tabs, Summary Cards, Table Grid */}
          <div className="ts-left-pane">
            {snapshotError ? (
              <div className="surface branch-empty">
                <p role="alert">Không thể tải trạng thái bàn. {snapshotError}</p>
                <button
                  type="button"
                  className="button primary"
                  onClick={() => refreshBranch(selectedBranchId, false)}
                >
                  Thử lại
                </button>
              </div>
            ) : snapshotLoading && !branchStatus ? (
              <div className="ts-skeleton-wrap" role="status" aria-label="Đang tải sơ đồ trạng thái bàn">
                <div className="surface branch-skeleton ts-skeleton-bar" aria-hidden="true" />
                <div className="ts-skeleton-grid" aria-hidden="true">
                  {[1, 2, 3, 4, 5, 6].map((item) => <div key={item} className="surface branch-skeleton" />)}
                </div>
              </div>
            ) : (
              <>
                {branchStatus && !branchStatus.branchActive && (
                  <p className="ts-inactive-note">
                    Chi nhánh đang ở trạng thái vô hiệu hóa — toàn bộ bàn hiển thị trạng thái Vô hiệu hóa.
                  </p>
                )}

                {/* Room Navigation */}
                <nav className="ts-room-tabs" aria-label="Lọc theo phòng">
                  <button
                    type="button"
                    aria-pressed={selectedRoomId === "ALL"}
                    className={`ts-room-tab${selectedRoomId === "ALL" ? " ts-room-active" : ""}`}
                    onClick={() => setSelectedRoomId("ALL")}
                  >
                    <span>Tất cả</span>
                    <small>{summary.totalTables}</small>
                  </button>
                  {roomTabs.map((room) => (
                    <button
                      type="button"
                      key={room.id}
                      aria-pressed={selectedRoomId === room.id}
                      className={`ts-room-tab${selectedRoomId === room.id ? " ts-room-active" : ""}`}
                      onClick={() => setSelectedRoomId(room.id)}
                    >
                      <span>{room.name}</span>
                      <small>{room.occupiedTables}/{room.totalTables}</small>
                    </button>
                  ))}
                </nav>

                {/* Status Summary Cards (Branch-wide counts, clickable to filter) */}
                <div className="ts-summary-grid" role="group" aria-label="Thống kê trạng thái bàn toàn chi nhánh">
                  {summaryCards.map(({ key, label, count, tone }) => (
                    <button
                      type="button"
                      key={key}
                      aria-pressed={statusFilter === key}
                      className={`surface ts-stat-card ts-stat-${tone}${statusFilter === key ? " ts-stat-selected" : ""}`}
                      onClick={() => setStatusFilter((current) => (current === key && key !== "ALL" ? "ALL" : key))}
                    >
                      <strong>{count}</strong>
                      <span>{label}</span>
                    </button>
                  ))}
                </div>

                {/* Filter Counter Caption */}
                <div className="ts-grid-meta">
                  <span>
                    {isFiltered
                      ? `Đang hiển thị ${filteredTables.length} / ${summary.totalTables} bàn`
                      : `Tổng cộng ${summary.totalTables} bàn trong chi nhánh`}
                  </span>
                  {isFiltered && (
                    <button
                      type="button"
                      className="ts-clear-filter"
                      onClick={() => { setSelectedRoomId("ALL"); setStatusFilter("ALL"); setSearchInput(""); }}
                    >
                      Xóa bộ lọc
                    </button>
                  )}
                </div>

                {/* Table Cards Grid */}
                {tables.length === 0 ? (
                  <div className="surface branch-empty">
                    <p>Chưa có phòng hoặc bàn.</p>
                  </div>
                ) : filteredTables.length === 0 ? (
                  <div className="surface branch-empty">
                    <p>Không tìm thấy bàn phù hợp.</p>
                  </div>
                ) : (
                  <div className="ts-card-grid">
                    {filteredTables.map((table) => (
                      <TableStatusCard
                        key={table.tableId}
                        table={table}
                        showRoom={selectedRoomId === "ALL"}
                        selected={selectedTableId === table.tableId}
                        canViewQr={canViewQr}
                        onSelect={handleSelectTable}
                        onOpenQr={handleOpenQr}
                      />
                    ))}
                  </div>
                )}
              </>
            )}
          </div>

          {/* RIGHT: Sticky Detail Panel on Desktop; Drawer Overlay on <= 1024px when table selected */}
          <div className={`ts-right-pane${selectedTable ? " ts-right-open" : ""}`}>
            <TableStatusDetailPanel
              token={token}
              branchId={selectedBranchId}
              restaurantName={restaurant?.name}
              table={selectedTable}
              branchName={selectedBranchName}
              branchActive={statusState?.branchActive ?? true}
              canViewQr={canViewQr}
              canManageOrdersAndPayment={canAccessTableOrdersAndPayment(profile.role)}
              qrUrl={selectedTableQrUrl}
              canReleaseUnavailable={canReleaseUnavailable}
              onClose={handleCloseDetail}
              onOpenQr={handleOpenQr}
              onRequestRelease={(item) => { setReleaseError(""); setReleaseTarget(item); }}
              onRequestTransfer={setTransferSource}
              onPaymentCompleted={() => { if (selectedBranchId) void loadSnapshot(selectedBranchId, true); }}
              onNotice={onNotice}
            />
          </div>
        </div>
      )}

      {/* WF2-09 QR Modal */}
      {qrTable && canViewQr && qrRestaurant && selectedBranch && (
        <TableQrDialog
          mode="table"
          title={`QR – ${qrTable.tableName}`}
          entries={qrDialogEntries}
          unavailable={qrUnavailable}
          restaurant={qrRestaurant}
          branchName={selectedBranch.name}
          onNotice={onNotice}
          onClose={() => setQrTable(undefined)}
        />
      )}

      {transferSource && (
        <TransferTableDialog
          token={token}
          source={transferSource}
          tables={tables}
          onClose={() => setTransferSource(undefined)}
          onExpired={onExpired}
          onTransferred={(targetTableId, targetName) => {
            onNotice(`Đã chuyển khách từ ${transferSource.tableName} sang ${targetName}.`);
            setTransferSource(undefined);
            setSelectedTableId(targetTableId);
            void loadSnapshot(selectedBranchId, true);
          }}
        />
      )}

      {/* Confirmation Dialog for releasing a held table or an open session without orders (BR2-22) */}
      {releaseTarget && (
        <BranchDialog
          title={releaseTarget.guestSessionOpen ? "Giải phóng bàn" : "Đánh dấu bàn trống"}
          busy={releaseBusy}
          onClose={() => { if (!releaseBusy) setReleaseTarget(undefined); }}
        >
          <div className="branch-dialog-body">
            <p><strong>{releaseTarget.tableName}</strong></p>
            <p>
              {releaseTarget.guestSessionOpen
                ? "Phiên khách sẽ đóng và giỏ món chưa đặt sẽ bỏ. Khách còn ngồi tại bàn phải nhập tên lại."
                : "Bàn sẽ chuyển sang trạng thái Trống."}
            </p>
            {releaseError && <p className="branch-issue" role="alert">{releaseError}</p>}
          </div>
          <footer className="branch-dialog-footer">
            <button type="button" className="button" disabled={releaseBusy} onClick={() => setReleaseTarget(undefined)}>
              Hủy
            </button>
            <button type="button" className="button primary" disabled={releaseBusy} onClick={() => void confirmReleaseTable()}>
              <BusyLabel busy={releaseBusy}>Xác nhận</BusyLabel>
            </button>
          </footer>
        </BranchDialog>
      )}
    </section>
  );
}
