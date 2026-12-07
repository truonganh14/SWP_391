import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import test from "node:test";
import vm from "node:vm";
import jsQR from "jsqr";
import { PNG } from "pngjs";
import { toBuffer } from "qrcode";
import ts from "typescript";

const source = readFileSync(new URL("../src/tableQr.ts", import.meta.url), "utf8");
const { outputText } = ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022 },
});
const module = new vm.SourceTextModule(outputText, { context: vm.createContext({ URL, URLSearchParams }) });
await module.link(() => { throw new Error("Unexpected import in QR URL helper"); });
await module.evaluate();
const { customerQrBase, tableQrEntries } = module.namespace;

const id = (character) => character.repeat(24);
const restaurant = { id: id("a"), name: "Nhà hàng", status: "active" };
const branch = { id: id("b"), restaurantId: restaurant.id, name: "CN / Một", isActive: true };
const room = { id: id("c"), restaurantId: restaurant.id, branchId: branch.id, name: "Phòng:*", isActive: true };
const table = { id: id("d"), restaurantId: restaurant.id, branchId: branch.id, roomId: room.id, name: "  Bàn?  ", isActive: true };
const admin = "http://localhost:3001";
const customer = "https://customer.example.test/";

test("requires a separate Customer Frontend and refuses insecure production URLs", () => {
  assert.equal(customerQrBase("http://localhost:5173", false, admin), "http://localhost:5173/");
  assert.equal(customerQrBase("https://customer.example.test/dine", true, admin), `${customer}dine/`);
  for (const url of [undefined, "/relative", admin, "http://customer.example.test", "https://localhost./", "https://127.0.0.2", "https://[::1]", "https://user:pass@customer.example.test", `${customer}?tableId=x`]) {
    assert.equal(customerQrBase(url, true, admin), undefined);
  }
});

test("only includes active scoped tables, deduplicates, and uses the WF4 URL and safe PNG name", () => {
  const rooms = [{ ...room, tables: [table, { ...table }, { ...table, id: id("e"), isDeleted: true },
    { ...table, id: id("f"), isActive: false }, { ...table, id: id("1"), restaurantId: id("2") },
    { ...table, id: id("3"), branchId: id("2") }, { ...table, id: id("4"), roomId: id("2") },
    { ...table, id: id("5"), name: "Bàn 5", isAvailable: false }] }];
  const entries = tableQrEntries(customer, restaurant, branch, rooms, {});
  assert.deepEqual(Array.from(entries, ({ table: item }) => item.id), [table.id, id("5")]);
  assert.notEqual(entries[0].url, entries[1].url);
  const url = new URL(entries[0].url);
  assert.equal(url.origin, new URL(customer).origin);
  assert.deepEqual(Object.fromEntries(url.searchParams), {
    restaurantId: restaurant.id, branchId: branch.id, roomId: room.id, tableId: table.id,
  });
  assert.equal(entries[0].filename, "DineAura_CN _ Một_Phòng___Bàn_.png");
  assert.equal(tableQrEntries(customer, restaurant, branch, rooms, { roomId: room.id, tableId: table.id }).length, 1);
  assert.equal(tableQrEntries(customer, restaurant, branch, rooms, { tableId: id("9") }).length, 0);
  assert.equal(tableQrEntries(customer, restaurant, { ...branch, isActive: false }, rooms, {}).length, 0);
  assert.equal(tableQrEntries(customer, restaurant, { ...branch, isDeleted: true }, rooms, {}).length, 0);
  assert.equal(tableQrEntries(customer, { ...restaurant, status: "inactive" }, branch, rooms, {}).length, 0);
  assert.equal(tableQrEntries(customer, restaurant, branch, [{ ...rooms[0], isActive: false }], {}).length, 0);
});

test("PNG has a white border, is square, and decodes to the exact guest URL", async () => {
  const [entry] = tableQrEntries(customer, restaurant, branch, [{ ...room, tables: [table] }], {});
  const png = PNG.sync.read(await toBuffer(entry.url, { width: 768, margin: 4, errorCorrectionLevel: "M" }));
  assert.equal(png.width, 768);
  assert.equal(png.height, png.width);
  assert.ok(png.data.subarray(0, png.width * 4).every((channel) => channel === 255));
  assert.equal(jsQR(new Uint8ClampedArray(png.data), png.width, png.height)?.data, entry.url);
});
