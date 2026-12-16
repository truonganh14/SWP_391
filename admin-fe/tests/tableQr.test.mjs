import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import test from "node:test";
import vm from "node:vm";
import jsQR from "jsqr";
import { PNG } from "pngjs";
import { toBuffer, toString as toQrString } from "qrcode";
import ts from "typescript";

const source = readFileSync(new URL("../src/features/tables/qr/tableQr.ts", import.meta.url), "utf8");
const { outputText } = ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022 },
});
const module = new vm.SourceTextModule(outputText, { context: vm.createContext({ URL, URLSearchParams }) });
await module.link(() => { throw new Error("Unexpected import in QR URL helper"); });
await module.evaluate();
const {
  allowedColumnsForPage,
  analyzeQrScope,
  computePrintMetrics,
  customerQrBase,
  defaultPrintSettings,
  qrFilename,
  resolveQrRestaurant,
  tableQrEntries,
} = module.namespace;

const id = (character) => character.repeat(24);
const restaurant = { id: id("a"), name: "Nhà hàng", logoLink: null, status: "active" };
const branch = { id: id("b"), restaurantId: restaurant.id, name: "CN / Một", isActive: true, isDeleted: false };
const room = { id: id("c"), restaurantId: restaurant.id, branchId: branch.id, name: "Phòng:*", isActive: true };
const table = { id: id("d"), restaurantId: restaurant.id, branchId: branch.id, roomId: room.id, name: "  Bàn?  ", isActive: true };
const admin = "http://localhost:3001";
const customer = "https://customer.example.test/";

test("requires a separate Customer Frontend and refuses insecure production URLs", () => {
  assert.equal(customerQrBase("http://localhost:5173", false, admin), "http://localhost:5173/");
  assert.equal(customerQrBase(undefined, false, admin), "http://localhost:5173/");
  assert.equal(customerQrBase("   ", false, admin), "http://localhost:5173/");
  assert.equal(customerQrBase(undefined, false, "http://localhost:5173"), undefined);
  assert.equal(customerQrBase("/relative", false, admin), undefined);
  assert.equal(customerQrBase("https://customer.example.test/dine", true, admin), `${customer}dine/`);
  for (const url of [undefined, "", "/relative", admin, "http://customer.example.test", "https://localhost./", "https://127.0.0.2", "https://[::1]", "https://user:pass@customer.example.test", `${customer}?tableId=x`]) {
    assert.equal(customerQrBase(url, true, admin), undefined);
  }
});

test("only includes active scoped tables, deduplicates, and uses the WF4 URL and safe PNG/SVG names", () => {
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
  assert.equal(entries[0].svgFilename, "DineAura_CN _ Một_Phòng___Bàn_.svg");
  assert.equal(qrFilename("Branch 1", "Daisy Room", "Table 1", "png"), "DineAura_Branch 1_Daisy Room_Table 1.png");
  assert.equal(qrFilename("Branch 1", "Daisy Room", "Table 1", "svg"), "DineAura_Branch 1_Daisy Room_Table 1.svg");
  assert.equal(tableQrEntries(customer, restaurant, branch, rooms, { roomId: room.id, tableId: table.id }).length, 1);
  assert.equal(tableQrEntries(customer, restaurant, branch, rooms, { tableId: id("9") }).length, 0);
  assert.equal(tableQrEntries(customer, restaurant, { ...branch, isActive: false }, rooms, {}).length, 0);
  assert.equal(tableQrEntries(customer, restaurant, { ...branch, isDeleted: true }, rooms, {}).length, 0);
  assert.equal(tableQrEntries(customer, { ...restaurant, status: "inactive" }, branch, rooms, {}).length, 0);
  assert.equal(tableQrEntries(customer, restaurant, branch, [{ ...rooms[0], isActive: false }], {}).length, 0);
});

test("PNG has a white border, is square, and decodes to the exact guest URL; SVG is crisp vector markup", async () => {
  const [entry] = tableQrEntries(customer, restaurant, branch, [{ ...room, tables: [table] }], {});
  const png = PNG.sync.read(await toBuffer(entry.url, { width: 768, margin: 4, errorCorrectionLevel: "M", color: { dark: "#000000", light: "#ffffff" } }));
  assert.equal(png.width, 768);
  assert.equal(png.height, png.width);
  assert.ok(png.data.subarray(0, png.width * 4).every((channel) => channel === 255));
  assert.equal(jsQR(new Uint8ClampedArray(png.data), png.width, png.height)?.data, entry.url);

  const svg = await toQrString(entry.url, { type: "svg", margin: 4, errorCorrectionLevel: "M", color: { dark: "#000000", light: "#ffffff" } });
  assert.match(svg, /^<svg\b/);
  assert.match(svg, /viewBox="0 0 (\d+) \1"/);
  assert.match(svg, /#ffffff/i);
  assert.match(svg, /#000000/i);
  assert.ok(!entry.url.includes("token") && !entry.url.includes("Bearer"));
});

test("analyzeQrScope reports accurate exclusion counts and reasons for deleted, inactive, and empty scopes", () => {
  const room2 = { id: id("7"), restaurantId: restaurant.id, branchId: branch.id, name: "Lily Room", isActive: true, tables: [] };
  const rooms = [
    {
      ...room,
      tables: [
        table,
        { ...table, id: id("e"), name: "Deleted", isDeleted: true },
        { ...table, id: id("f"), name: "Inactive", isActive: false },
        { ...table, id: id("1"), name: "WrongTenant", restaurantId: id("2") },
      ],
    },
    room2,
  ];

  const branchResult = analyzeQrScope(customer, restaurant, branch, rooms, {});
  assert.equal(branchResult.mode, "branch");
  assert.equal(branchResult.entries.length, 1);
  assert.equal(branchResult.totalInScope, 4);
  assert.equal(branchResult.excludedDeleted, 1);
  assert.equal(branchResult.excludedInactive, 1);
  assert.equal(branchResult.excludedInvalid, 1);
  assert.equal(branchResult.unavailableReason, "");

  const deletedTable = analyzeQrScope(customer, restaurant, branch, rooms, { roomId: room.id, tableId: id("e") });
  assert.equal(deletedTable.entries.length, 0);
  assert.match(deletedTable.unavailableReason, /xóa mềm/);

  const inactiveTable = analyzeQrScope(customer, restaurant, branch, rooms, { roomId: room.id, tableId: id("f") });
  assert.equal(inactiveTable.entries.length, 0);
  assert.equal(inactiveTable.unavailableReason, "Bàn này hiện chưa đủ điều kiện tạo mã QR.");

  const emptyRoom = analyzeQrScope(customer, restaurant, branch, rooms, { roomId: room2.id });
  assert.equal(emptyRoom.entries.length, 0);
  assert.match(emptyRoom.unavailableReason, /chưa có bàn nào/);

  const missingBase = analyzeQrScope(undefined, restaurant, branch, rooms, {});
  assert.match(missingBase.unavailableReason, /Customer Frontend/);

  // Table moved to room2 keeps stable tableId and updates roomId in generated URL
  const movedRooms = [{ ...room2, tables: [{ ...table, roomId: room2.id }] }];
  const moved = analyzeQrScope(customer, restaurant, branch, movedRooms, { roomId: room2.id, tableId: table.id });
  assert.equal(moved.entries.length, 1);
  const movedUrl = new URL(moved.entries[0].url);
  assert.equal(movedUrl.searchParams.get("tableId"), table.id);
  assert.equal(movedUrl.searchParams.get("roomId"), room2.id);
});

test("resolveQrRestaurant enforces RBAC and tenant isolation for Owner, Manager, and Staff", () => {
  assert.equal(resolveQrRestaurant("OWNER", restaurant, branch)?.id, restaurant.id);
  assert.equal(resolveQrRestaurant("OWNER", restaurant, { ...branch, restaurantId: id("9") }), undefined);
  assert.equal(resolveQrRestaurant("OWNER", undefined, branch), undefined);

  const managerRest = resolveQrRestaurant("MANAGER", undefined, branch, restaurant.id);
  assert.equal(managerRest?.id, restaurant.id);
  assert.equal(resolveQrRestaurant("MANAGER", undefined, branch, id("9")), undefined);
  assert.equal(resolveQrRestaurant("MANAGER", undefined, { ...branch, isDeleted: true }, restaurant.id), undefined);

  assert.equal(resolveQrRestaurant("STAFF", restaurant, branch, restaurant.id), undefined);
  assert.equal(resolveQrRestaurant("KDS", restaurant, branch, restaurant.id), undefined);
});

test("computePrintMetrics supports A4/A5/A6, portrait/landscape, clamps unsafe columns, and keeps QR scannable", () => {
  const a4Default = computePrintMetrics(defaultPrintSettings("branch"), "branch");
  assert.equal(a4Default.pageSize, "A4");
  assert.equal(a4Default.orientation, "portrait");
  assert.equal(a4Default.columns, 2);
  assert.equal(a4Default.pageCssRule, "@page tableQr { size: A4 portrait; margin: 12mm; }");

  // Clamping: 4 columns requested on A6 portrait must clamp to 1 column
  const a6Clamped = computePrintMetrics({
    ...defaultPrintSettings("branch"),
    pageSize: "A6",
    orientation: "portrait",
    columns: 4,
  }, "branch");
  assert.deepEqual(Array.from(allowedColumnsForPage("A6", "portrait", "branch")), [1]);
  assert.equal(a6Clamped.columns, 1);
  assert.equal(a6Clamped.pageCssRule, "@page tableQr { size: 105mm 148mm; margin: 8mm; }");

  // Every valid combination produces QR >= 27mm and respects small < medium < large
  for (const mode of ["table", "room", "branch"]) {
    for (const pageSize of ["A4", "A5", "A6"]) {
      for (const orientation of ["portrait", "landscape"]) {
        for (const columns of allowedColumnsForPage(pageSize, orientation, mode)) {
          const small = computePrintMetrics({ ...defaultPrintSettings(mode), pageSize, orientation, columns, qrSize: "small" }, mode);
          const medium = computePrintMetrics({ ...defaultPrintSettings(mode), pageSize, orientation, columns, qrSize: "medium" }, mode);
          const large = computePrintMetrics({ ...defaultPrintSettings(mode), pageSize, orientation, columns, qrSize: "large" }, mode);
          assert.ok(small.qrMm >= 27, `Too small QR for ${mode}/${pageSize}/${orientation}/${columns}: ${small.qrMm}mm`);
          assert.ok(small.qrMm < medium.qrMm && medium.qrMm < large.qrMm);
          const expectedSpec = pageSize === "A6"
            ? (orientation === "landscape" ? "148mm 105mm" : "105mm 148mm")
            : `${pageSize} ${orientation}`;
          assert.match(medium.pageCssRule, new RegExp(`size: ${expectedSpec}`));
        }
      }
    }
  }
});
