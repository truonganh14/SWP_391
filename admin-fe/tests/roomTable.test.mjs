import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import test from "node:test";
import { createContext, SourceTextModule } from "node:vm";
import ts from "typescript";
import { byFileName, srcUrl } from "./srcFiles.mjs";

async function load(fetch = globalThis.fetch) {
  const context = createContext({ AbortSignal, fetch });
  const modules = new Map();
  for (const name of ["roomTable", "branch", "auth", "restaurant"]) {
    const source = await readFile(srcUrl(name), "utf8");
    const { outputText } = ts.transpileModule(source, {
      compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022 },
    });
    modules.set(`./${name}`, new SourceTextModule(outputText, {
      context, initializeImportMeta(meta) { meta.env = { VITE_API_BASE_URL: "http://test.example" }; },
    }));
  }
  const module = modules.get("./roomTable");
  await module.link(byFileName(modules));
  await module.evaluate();
  return module.namespace;
}

test("validates trim, ObjectIds and Java Integer capacity bounds", async () => {
  const { validateRoomTableName, validateCapacity, validBranchId } = await load();
  assert.ok(validateRoomTableName(" \t "));
  assert.equal(validateRoomTableName(" Khu A "), "");
  for (const value of ["", "0", "-1", "3.5", "1e2", "2147483648"]) assert.ok(validateCapacity(value), value);
  for (const value of [" 4 ", "2147483647"]) assert.equal(validateCapacity(value), "");
  assert.equal(validBranchId("6748762d9758A962e4dfbd81"), true);
  assert.equal(validBranchId("foreign"), false);
});

test("joins grouped tables by verified tenant, branch and room, retaining empty rooms and server counts", async () => {
  const { joinRoomTables, moveDestinations } = await load();
  const branch = { id: "branch", restaurantId: "tenant" };
  const room = { id: "room", branchId: "branch", restaurantId: "tenant", numberOfTable: 1, isActive: true };
  const empty = { ...room, id: "empty", numberOfTable: 0 };
  const table = { id: "table", branchId: "branch", restaurantId: "tenant", roomId: "room", isActive: false };
  const hidden = { ...room, id: "hidden", isActive: false };
  const outside = { ...room, id: "outside", branchId: "external" };
  const groups = [{ id: "room", tables: [table, { ...table, branchId: "external" }, { ...table, roomId: "empty" }] }];
  const joined = joinRoomTables(branch, [room, empty, outside, hidden], groups);
  assert.equal(joined.length, 3);
  assert.equal(joined[0].tables.length, 1);
  assert.equal(joined[0].numberOfTable, 1);
  assert.equal(joined[1].tables.length, 0);
  assert.equal(moveDestinations([room, empty, outside, hidden], room)[0], empty);
  assert.equal(moveDestinations([room, empty, outside, hidden], room).length, 1);
});

test("free count requires availability and active flags at every level", async () => {
  const { tableIsFree, tableOperates } = await load();
  const room = { isActive: true };
  const held = { isActive: true, isAvailable: false, priority: 11 };
  const free = { ...held, isAvailable: true };
  assert.equal(tableOperates(room, held, true), true);
  assert.equal(tableIsFree(room, held, true), false);
  assert.equal(tableIsFree(room, free, true), true);
  assert.equal(tableIsFree(room, { ...free, isActive: false }, true), false);
  assert.equal(tableIsFree({ isActive: false }, free, true), false);
  assert.equal(tableIsFree(room, free, false), false);
});

test("sends authenticated Room/Table API requests with the ID 7 payloads", async () => {
  const calls = [];
  const { roomTableService } = await load(async (url, { method, headers, body }) => {
    assert.equal(headers.Authorization, "Bearer unit-only");
    calls.push([method, url.replace("http://test.example", ""), body && JSON.parse(body)]);
    return { ok: true, json: async () => ({ success: true, data: [] }) };
  });
  const api = roomTableService("unit-only", new AbortController().signal);
  await api.rooms("branch");
  await api.tables("branch");
  await api.createRoom("branch", "Khu A");
  await api.renameRoom("room", "Khu B");
  await api.roomStatus("room", false);
  await api.roomStatus("room", true);
  await api.createTable("branch", "room", "Bàn 01", 4);
  await api.updateTable("table", "Bàn 02", 6);
  await api.tableStatus("table", false);
  await api.tableStatus("table", true);
  await api.availability("table", false);
  await api.move("other-room", ["table", "second-table"]);
  assert.deepEqual(calls, [
    ["GET", "/api/rooms/branch", undefined],
    ["GET", "/api/tables/?branchId=branch", undefined],
    ["POST", "/api/rooms/", { branchId: "branch", name: "Khu A" }],
    ["PUT", "/api/rooms/room", { name: "Khu B" }],
    ["PUT", "/api/rooms/room/deactive", undefined],
    ["PUT", "/api/rooms/room/active", undefined],
    ["POST", "/api/tables/", { branchId: "branch", roomId: "room", name: "Bàn 01", capacity: 4 }],
    ["PUT", "/api/tables/table", { name: "Bàn 02", capacity: 6 }],
    ["PUT", "/api/tables/table/deactive", undefined],
    ["PUT", "/api/tables/table/active", undefined],
    ["PUT", "/api/tables/change-availability", { tableId: "table", isAvailable: false }],
    ["PUT", "/api/tables/change-room", { roomId: "other-room", tableIds: ["table", "second-table"] }],
  ]);
});

test("preserves scoped errors and reports a blocked release without replaying the mutation", async () => {
  let calls = 0;
  const { roomTableService } = await load(async () => {
    calls++;
    return { ok: false, status: 409, json: async () => ({ errorCode: "NOT_PAYMENT_YET" }) };
  });
  const api = roomTableService("unit-only", new AbortController().signal);
  await assert.rejects(api.availability("table", true), (error) =>
    error.status === 409 && error.code === "NOT_PAYMENT_YET" && error.message.includes("chưa được hủy"));
  assert.equal(calls, 1);
});

test("requires reconciliation after a lost lease without blocking a rejected write", async () => {
  const { RoomTableApiError, mutationNeedsReload } = await load();
  assert.equal(mutationNeedsReload(new RoomTableApiError(409, "BRANCH_MUTATION_BUSY")), true);
  assert.equal(mutationNeedsReload(new RoomTableApiError(409, "NOT_PAYMENT_YET")), false);
  assert.equal(mutationNeedsReload(new RoomTableApiError(503, "DATABASE_UNAVAILABLE")), true);
  assert.equal(mutationNeedsReload(new TypeError("Network request failed")), true);
});
