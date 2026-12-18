import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import test from "node:test";
import { createContext, SourceTextModule } from "node:vm";
import ts from "typescript";
import { byFileName, srcUrl } from "./srcFiles.mjs";

const plain = (value) => JSON.parse(JSON.stringify(value));

async function load(fetch = globalThis.fetch) {
  const context = createContext({
    AbortSignal,
    fetch,
    URL,
    URLSearchParams,
    setTimeout,
    clearTimeout,
    setInterval,
    clearInterval,
  });
  const modules = new Map();
  for (const name of ["tableStatusRealtime", "tableStatus", "tableQr", "roomTable", "branch", "auth", "restaurant"]) {
    const source = await readFile(srcUrl(name), "utf8");
    const { outputText } = ts.transpileModule(source, {
      compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022 },
    });
    modules.set(`./${name}`, new SourceTextModule(outputText, {
      context,
      initializeImportMeta(meta) { meta.env = { VITE_API_BASE_URL: "http://test.example:3800" }; },
    }));
  }
  const rt = modules.get("./tableStatusRealtime");
  const statusMod = modules.get("./tableStatus");
  await rt.link(byFileName(modules));
  await rt.evaluate();
  await statusMod.link(byFileName(modules));
  await statusMod.evaluate();
  return {
    ...rt.namespace,
    ...statusMod.namespace,
    ...modules.get("./tableQr").namespace,
  };
}

const TENANT = "6748762d9758a962e4dfbd80";
const BRANCH_1 = "6748762d9758a962e4dfbd81";
const BRANCH_2 = "6748762d9758a962e4dfbd99";
const ROOM_1 = "6748762d9758a962e4dfbd82";
const ROOM_2 = "6748762d9758a962e4dfbd85";
const TABLE_1 = "6748762d9758a962e4dfbd83";
const TABLE_2 = "6748762d9758a962e4dfbd84";
const SESSION_1 = "6748762d9758a962e4dfbd90";

function sampleSnapshot() {
  return {
    restaurantId: TENANT,
    branchId: BRANCH_1,
    branchActive: true,
    branchRevision: 5,
    snapshotAt: "2026-12-08T01:00:00Z",
    summary: { totalTables: 2, available: 1, occupied: 0, unavailable: 0, disabled: 1 },
    tables: [
      {
        restaurantId: TENANT, branchId: BRANCH_1, roomId: ROOM_1, roomName: "Daisy Room", roomActive: true,
        tableId: TABLE_1, tableName: "Bàn 01", capacity: 4, tableStatus: "AVAILABLE",
        isActive: true, isAvailable: true, guestSessionId: null, guestSessionOpen: false,
        guestSessionOpenedAt: null, priority: 0, version: 2, updatedAt: "2026-12-08T01:00:00Z",
      },
      {
        restaurantId: TENANT, branchId: BRANCH_1, roomId: ROOM_2, roomName: "Lily Room", roomActive: true,
        tableId: TABLE_2, tableName: "Bàn 02", capacity: 6, tableStatus: "DISABLED",
        isActive: false, isAvailable: true, guestSessionId: null, guestSessionOpen: false,
        guestSessionOpenedAt: null, priority: 0, version: 1, updatedAt: "2026-12-08T01:00:00Z",
      },
    ],
  };
}

test("applies realtime events with deduplication, version ordering, cross-branch guard, and gap detection", async () => {
  const { reconcileSnapshot, applyTableStatusEvent } = await load();
  const { state: base } = reconcileSnapshot(undefined, sampleSnapshot());
  assert.deepEqual(plain(base.summary), { totalTables: 2, available: 1, occupied: 0, unavailable: 0, disabled: 1 });

  const unchangedRefBefore = base.tables[1];

  // Valid newer event updates only TABLE_1
  const occupiedEvent = {
    eventId: "evt-1", eventType: "TABLE_OCCUPIED", restaurantId: TENANT, branchId: BRANCH_1,
    roomId: ROOM_1, roomName: "Daisy Room", roomActive: true, branchActive: true,
    tableId: TABLE_1, tableName: "Bàn 01", capacity: 4, tableStatus: "OCCUPIED", previousStatus: "AVAILABLE",
    isActive: true, isAvailable: false, guestSessionId: SESSION_1, guestSessionOpen: true,
    priority: 1, version: 3, branchRevision: 6, trigger: "GUEST_SESSION_OPENED", occurredAt: "2026-12-08T01:05:00Z",
  };
  const step1 = applyTableStatusEvent(base, occupiedEvent);
  assert.equal(step1.applied, true);
  assert.equal(step1.needsReconciliation, false);
  assert.equal(step1.state.tables[0].tableStatus, "OCCUPIED");
  assert.equal(step1.state.tables[0].guestSessionId, SESSION_1);
  assert.equal(step1.state.tables[1], unchangedRefBefore, "Unchanged table reference must stay intact for React.memo");
  assert.deepEqual(plain(step1.state.summary), { totalTables: 2, available: 0, occupied: 1, unavailable: 0, disabled: 1 });

  // Duplicate eventId ignored
  const dup = applyTableStatusEvent(step1.state, occupiedEvent);
  assert.equal(dup.applied, false);
  assert.equal(dup.reason, "duplicate");

  // Out-of-order / stale version ignored
  const stale = applyTableStatusEvent(step1.state, {
    ...occupiedEvent, eventId: "evt-stale", version: 2, tableStatus: "AVAILABLE", guestSessionOpen: false,
  });
  assert.equal(stale.applied, false);
  assert.equal(stale.reason, "stale");
  assert.equal(stale.state.tables[0].tableStatus, "OCCUPIED");

  // Cross-branch event rejected
  const foreign = applyTableStatusEvent(step1.state, { ...occupiedEvent, eventId: "evt-other", branchId: BRANCH_2, version: 99 });
  assert.equal(foreign.applied, false);
  assert.equal(foreign.reason, "wrong-branch");

  // Branch revision gap flags reconciliation
  const gap = applyTableStatusEvent(step1.state, {
    ...occupiedEvent, eventId: "evt-gap", version: 5, branchRevision: 10, tableStatus: "AVAILABLE",
    guestSessionOpen: false, guestSessionId: null, isAvailable: true,
  });
  assert.equal(gap.applied, true);
  assert.equal(gap.needsReconciliation, true);
});

test("reconciles snapshot with buffered realtime events and computes rooms, search, filters, and QR", async () => {
  const { reconcileSnapshot, buildRoomTabs, filterTableStatusItems, qrEntryForTableStatus } = await load();
  const newerEvent = {
    eventId: "evt-buffered", eventType: "TABLE_OCCUPIED", restaurantId: TENANT, branchId: BRANCH_1,
    roomId: ROOM_1, roomName: "Daisy Room", roomActive: true, branchActive: true,
    tableId: TABLE_1, tableName: "Bàn 01", capacity: 4, tableStatus: "OCCUPIED", previousStatus: "AVAILABLE",
    isActive: true, isAvailable: false, guestSessionId: SESSION_1, guestSessionOpen: true,
    priority: 0, version: 4, branchRevision: 7, trigger: "GUEST_SESSION_OPENED", occurredAt: "2026-12-08T01:10:00Z",
  };
  const { state, needsReconciliation } = reconcileSnapshot(undefined, sampleSnapshot(), [newerEvent]);
  assert.equal(needsReconciliation, true);
  assert.equal(state.tables[0].tableStatus, "OCCUPIED");
  assert.equal(state.tables[0].version, 4);

  const emptyRoomId = "6748762d9758a962e4dfbd88";
  const rooms = buildRoomTabs(state.tables, [
    { id: emptyRoomId, _id: emptyRoomId, restaurantId: TENANT, branchId: BRANCH_1, name: "VIP Room", numberOfTable: 0, isActive: true, isSeed: false, createdAt: null, updatedAt: null },
    { id: ROOM_1, _id: ROOM_1, restaurantId: TENANT, branchId: BRANCH_1, name: "Stale room name", numberOfTable: 1, isActive: false, isSeed: false, createdAt: null, updatedAt: null },
  ], BRANCH_1);
  assert.deepEqual(plain(rooms.map((r) => [r.name, r.occupiedTables, r.totalTables])), [
    ["Daisy Room", 1, 1],
    ["Lily Room", 0, 1],
    ["VIP Room", 0, 0],
  ]);

  assert.equal(filterTableStatusItems(state.tables, { roomId: "ALL", status: "OCCUPIED", query: "ban 01" }).length, 1);
  assert.equal(filterTableStatusItems(state.tables, { roomId: ROOM_2, status: "ALL", query: "" }).length, 1);
  assert.equal(filterTableStatusItems(state.tables, { roomId: "ALL", status: "ALL", query: "daisy" }).length, 1);

  const qr = qrEntryForTableStatus(
    "http://localhost:5173/",
    { id: TENANT, name: "Pho VN", logoLink: null, status: "active" },
    { id: BRANCH_1, _id: BRANCH_1, restaurantId: TENANT, name: "No 1", address: null, phone: null, managerIds: [], isActive: true, isDeleted: false, isSeed: false, openningHours: null, customBankAccount: null, createdAt: null, updatedAt: null },
    state.tables[0],
  );
  assert.equal(qr.length, 1);
  assert.equal(qr[0].url, `http://localhost:5173/?restaurantId=${TENANT}&branchId=${BRANCH_1}&roomId=${ROOM_1}&tableId=${TABLE_1}`);
  assert.equal(qr[0].url.includes("guestToken"), false);
});

test("replays buffered revisions in order and replays a gap event over an older snapshot", async () => {
  const { applyTableStatusEvent, reconcileSnapshot } = await load();
  const snapshot = sampleSnapshot();
  const { state } = reconcileSnapshot(undefined, snapshot);
  const event = (table, revision) => ({
    ...table, eventId: `evt-${revision}`, branchRevision: revision, branchActive: true,
    version: table.version + 1, tableName: `Updated ${revision}`,
  });
  const first = event(snapshot.tables[0], 6);
  const second = event(snapshot.tables[1], 7);
  const afterGap = applyTableStatusEvent(state, second);
  assert.equal(afterGap.needsReconciliation, true);
  const pending = reconcileSnapshot(afterGap.state, snapshot, [second]);
  assert.equal(pending.needsReconciliation, true);
  assert.equal(pending.state.tables.find((table) => table.tableId === TABLE_2).tableName, "Updated 7");

  const complete = reconcileSnapshot(afterGap.state, snapshot, [second, first]);
  assert.equal(complete.needsReconciliation, false);
  assert.equal(complete.state.branchRevision, 7);
  assert.equal(complete.state.tables.find((table) => table.tableId === TABLE_1).tableName, "Updated 6");
  assert.equal(applyTableStatusEvent({ ...state, branchRevision: 0 }, first).needsReconciliation, true);
});

test("calls WF2-10 snapshot and single-table REST endpoints with Bearer token", async () => {
  const calls = [];
  const { tableStatusService } = await load(async (url, { method, headers }) => {
    calls.push([method, url.replace("http://test.example:3800", ""), headers.Authorization]);
    return { ok: true, json: async () => ({ success: true, data: sampleSnapshot() }) };
  });
  const signal = new AbortController().signal;
  await tableStatusService.snapshot("jwt-123", signal, BRANCH_1);
  await tableStatusService.singleTable("jwt-123", signal, BRANCH_1, TABLE_1);
  assert.deepEqual(calls, [
    ["GET", `/api/branches/${BRANCH_1}/table-status`, "Bearer jwt-123"],
    ["GET", `/api/branches/${BRANCH_1}/table-status/${TABLE_1}`, "Bearer jwt-123"],
  ]);
});

test("STOMP client authenticates CONNECT, switches branches cleanly without duplicates, reconnects, and handles auth errors", async () => {
  const { TableStatusRealtimeClient, tableStatusWsUrl, encodeStompFrame, parseStompFrames } = await load();
  assert.equal(tableStatusWsUrl("http://localhost:3800"), "ws://localhost:3800/ws/table-status");
  assert.equal(tableStatusWsUrl("https://api.dineaura.vn/"), "wss://api.dineaura.vn/ws/table-status");

  // Chunked frame parsing
  const raw = `${encodeStompFrame("MESSAGE", { destination: "/topic/test" }, "{\"a\":1}")}\n`;
  const part1 = parseStompFrames(raw.slice(0, 12));
  assert.equal(part1.frames.length, 0);
  const part2 = parseStompFrames(raw.slice(12), part1.remaining);
  assert.equal(part2.frames.length, 1);
  assert.equal(part2.frames[0].command, "MESSAGE");
  assert.equal(part2.frames[0].body, "{\"a\":1}");

  const sockets = [];
  const statuses = [];
  const events = [];
  let reconnectedBranch = "";
  let authErrors = 0;

  class FakeSocket {
    readyState = 1;
    sent = [];
    closed = false;
    onopen = null;
    onmessage = null;
    onerror = null;
    onclose = null;
    constructor(url) {
      this.url = url;
      sockets.push(this);
    }
    send(data) { this.sent.push(data); }
    close() { this.readyState = 3; this.closed = true; }
  }

  const client = new TableStatusRealtimeClient({
    token: "secret-jwt",
    wsUrl: "ws://test.example:3800/ws/table-status",
    webSocketFactory: (url) => new FakeSocket(url),
    onStatusChange: (s) => statuses.push(s),
    onEvent: (e) => events.push(e),
    onReconnected: (b) => { reconnectedBranch = b; },
    onAuthError: () => { authErrors++; },
    onAccessError: () => {},
  });

  client.subscribeBranch(BRANCH_1);
  assert.equal(sockets.length, 1);
  const sock1 = sockets[0];
  sock1.onopen({});
  assert.match(sock1.sent[0], /^CONNECT\n/);
  assert.match(sock1.sent[0], /Authorization:Bearer secret-jwt/);

  // Server sends CONNECTED -> subscribes BRANCH_1
  sock1.onmessage({ data: encodeStompFrame("CONNECTED", { version: "1.2" }) });
  assert.equal(statuses.at(-1), "connected");
  assert.match(sock1.sent[1], new RegExp(`^SUBSCRIBE[\\s\\S]*destination:/topic/branches/${BRANCH_1}/table-status`));

  // Calling subscribeBranch for same branch does NOT send duplicate SUBSCRIBE
  client.subscribeBranch(BRANCH_1);
  assert.equal(sock1.sent.length, 2);

  // Switching to BRANCH_2 sends UNSUBSCRIBE for old branch then SUBSCRIBE for BRANCH_2
  client.subscribeBranch(BRANCH_2);
  assert.match(sock1.sent[2], /^UNSUBSCRIBE\n/);
  assert.match(sock1.sent[3], new RegExp(`^SUBSCRIBE[\\s\\S]*destination:/topic/branches/${BRANCH_2}/table-status`));

  // Old branch event is ignored; new branch event is delivered
  sock1.onmessage({
    data: encodeStompFrame("MESSAGE", {}, JSON.stringify({ eventId: "old", branchId: BRANCH_1, tableId: TABLE_1 })),
  });
  assert.equal(events.length, 0);
  sock1.onmessage({
    data: encodeStompFrame("MESSAGE", {}, JSON.stringify({ eventId: "new", branchId: BRANCH_2, tableId: TABLE_1 })),
  });
  assert.equal(events.length, 1);
  assert.equal(events[0].eventId, "new");

  // STOMP ERROR with TOKEN_EXPIRED disconnects and calls onAuthError
  sock1.onmessage({
    data: encodeStompFrame("ERROR", { message: "UNAUTHORIZED:TOKEN_EXPIRED: Access token expired." }),
  });
  assert.equal(authErrors, 1);
  assert.equal(sock1.closed, true);
  assert.equal(reconnectedBranch, "");
});

test("offers only tables without orders as transfer targets, free tables first (BR2-23)", async () => {
  const { transferTargets } = await load();
  const item = (tableId, tableName, tableStatus, extra = {}) =>
    ({ tableId, tableName, tableStatus, isAvailable: true, guestSessionOpen: false, ...extra });
  const tables = [
    item("1", "Bàn 01", "OCCUPIED", { isAvailable: false, guestSessionOpen: true }),
    item("2", "Bàn 02", "UNAVAILABLE", { isAvailable: false, guestSessionOpen: true }),
    item("3", "Bàn 10", "AVAILABLE"),
    item("4", "Bàn 4", "AVAILABLE"),
    item("5", "Bàn 05", "DISABLED"),
    item("6", "Bàn 06", "OCCUPIED", { isAvailable: false, guestSessionOpen: true }),
  ];
  assert.deepEqual([...transferTargets(tables, "1")].map((table) => table.tableId), ["4", "3", "2"]);
  assert.deepEqual([...transferTargets(tables, "4")].map((table) => table.tableId), ["3", "2"]);
});

test("only releases an open session once orders are loaded and no active item remains (BR2-22)", async () => {
  const { canReleaseTable } = await load();
  const held = { tableStatus: "UNAVAILABLE", guestSessionOpen: true };
  const empty = { loaded: true, activeItemCount: 0 };
  assert.equal(canReleaseTable(held, empty), true);
  assert.equal(canReleaseTable({ ...held, tableStatus: "AVAILABLE" }, empty), true);
  assert.equal(canReleaseTable({ ...held, tableStatus: "OCCUPIED" }, empty), true);
  assert.equal(canReleaseTable(held, { loaded: true, activeItemCount: 1 }), false);
  assert.equal(canReleaseTable(held, { loaded: false, activeItemCount: 0 }), false);
  assert.equal(canReleaseTable({ tableStatus: "UNAVAILABLE", guestSessionOpen: false }, { loaded: false, activeItemCount: 0 }), true);
  assert.equal(canReleaseTable({ tableStatus: "AVAILABLE", guestSessionOpen: false }, empty), false);
  assert.equal(canReleaseTable({ ...held, tableStatus: "DISABLED" }, empty), false);
});
