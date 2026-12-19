import { zipSync, strToU8 } from "fflate";
import { readSheet } from "read-excel-file/node";
import test from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import { createContext, SourceTextModule, SyntheticModule } from "node:vm";
import { createElement } from "react";
import * as runtime from "react/jsx-runtime";
import { renderToStaticMarkup } from "react-dom/server";
import ts from "typescript";

const context = createContext({});
const modules = new Map();

function provide(name, values) {
  const module = new SyntheticModule(Object.keys(values), function () {
    for (const [key, value] of Object.entries(values)) this.setExport(key, value);
  }, { context });
  modules.set(name, module);
}

async function load(file, name) {
  const source = await readFile(new URL("../src/features/inventory/" + file, import.meta.url), "utf8");
  const output = ts.transpileModule(source, {
    fileName: file,
    compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022, jsx: ts.JsxEmit.ReactJSX },
  });
  const module = new SourceTextModule(output.outputText, { context });
  modules.set(name, module);
  await module.link(key => modules.get(key));
  await module.evaluate();
  return module.namespace;
}

provide("react/jsx-runtime", runtime);
const replies = new Map();
provide("@/shared/auth", { authenticatedRequest: async path => {
  assert.ok(replies.has(path), path);
  return { ok: true, json: async () => ({ data: replies.get(path) }) };
} });
provide("fflate", { zipSync, strToU8 });
provide("./inventory.css", {});
provide("./useInventory", { useInventory: state => state });
const { tabs, labels, blank } = await load("inventory.ts", "./inventory");
const excel = await load("inventoryExcel.ts", "./inventoryExcel");
const { workbook } = await load("inventoryWorkbook.ts", "./inventoryWorkbook");
const { exportTable } = await load("inventoryExport.ts", "./inventoryExport");
await load("InventoryForms.tsx", "./InventoryForms");
const { default: InventoryPage } = await load("InventoryPage.tsx", "./InventoryPage");

function exportContext(tab) {
  const items = [{ id: "a", name: "Bột & gạo", baseUnit: "g", purchaseUnit: "kg", purchaseFactor: 1000, minStock: 12.5 }];
  const suppliers = [{ id: "s", name: "=1+1", phone: "0900000000", address: "A < B" }];
  const stocks = { rows: [{ ingredientId: "a", quantity: 2, avgCost: 11, low: true }], portions: { d: 3 } };
  const dishes = [{ id: "d", name: "Bánh", cost: 20, price: 50, margin: 30 }];
  const locations = [{ id: "b", name: "No 2", accessible: true }, { id: "c", name: "No 3", accessible: true },
    { id: "x", name: "Private", accessible: false }];
  return { tab, branch: "b", role: "OWNER", locations, data: { items, suppliers, stocks, dishes, tickets: [] },
    names: new Map([["a", "Bột & gạo (g)"]]), search: "", low: false };
}

async function roundTrip(ctx, mode = "current") {
  const table = await exportTable(ctx, mode);
  return readSheet(Buffer.from(workbook(table)));
}

test("catalog workbook preserves numbers, leading zeroes, XML and formula-like names", async () => {
  for (const tab of ["ingredients", "suppliers"]) {
    const ctx = exportContext(tab);
    const rows = await roundTrip(ctx);
    const actual = excel.parseRows(rows, tab, ctx.data, {}, true);
    const original = tab === "ingredients" ? ctx.data.items[0] : ctx.data.suppliers[0];
    assert.deepEqual({ ...actual.records[0], id: original.id }, original);
  }
});

test("recipes export imports again and costs include branch quantities", async () => {
  const ctx = exportContext("recipes");
  replies.set("/api/default-menu-items/d/recipe", { lines: [{ ingredientId: "a", quantity: 1.5 }] });
  const rows = await roundTrip(ctx, "formulas");
  const batch = excel.previewRows(rows, "menuRecipes");
  assert.equal(excel.groupRecipes(batch, ctx.data)[0].lines[0].quantity, 1.5);
  assert.deepEqual((await roundTrip(ctx))[1], ["No 2", "Bánh", 3, 50, 20, 30]);
  ctx.allBranches = true;
  ctx.data.availability = ctx.locations.slice(0, 2).map(location => ({ location, portions: { d: 3 } }));
  assert.deepEqual((await roundTrip(ctx))[1], ["Bánh", 3, 3, 6]);
});

test("stock export follows filters, costs and access", async () => {
  const ctx = exportContext("stocks");
  assert.equal((await roundTrip(ctx))[1].at(-1), 22);
  ctx.role = "KDS";
  assert.equal((await roundTrip(ctx))[1].length, 5);
  await assert.rejects(exportTable(ctx, "chain"), /quyền/);
  ctx.search = "khác";
  assert.equal((await exportTable(ctx, "current")).rows.length, 0);
  ctx.tab = "wastes";
  await assert.rejects(exportTable(ctx, "current"), /quyền/);
});

test("ticket details and deduplicated transfers exclude inaccessible locations", async () => {
  const ctx = exportContext("transfers");
  ctx.data.tickets.push({ id: "t", branchId: "b", toBranchId: "c", status: "RECEIVED", startedAt: "2026-01-01",
    lines: [{ ingredientId: "a", bookQty: 2, quantity: 5, receivedQty: 4, unitPrice: 12 }] });
  replies.set("/api/branches/c/stock-transfers", ctx.data.tickets);
  const transfer = await roundTrip(ctx, "chain");
  assert.equal(transfer.length, 2);
  assert.deepEqual(transfer[1].slice(-4), ["No 2", "No 3", 5, 4]);
  ctx.tab = "counts";
  assert.equal((await roundTrip(ctx))[1][7], 3);
  ctx.tab = "receipts";
  assert.equal((await roundTrip(ctx))[1][7], 12);
});

test("ledger exports only relevant movements, reports retain the queried period", async () => {
  const ctx = exportContext("opening");
  const entries = ["OPENING", "WASTE"].map((type, i) => ({ type, id: type, quantity: i ? -2 : 10,
    createdAt: "2026-01-01", unitCost: 11 }));
  replies.set("/api/branches/b/stocks/a/movements?from=1970-01-01&to=" +
    new Date().toLocaleDateString("sv-SE", { timeZone: "Asia/Ho_Chi_Minh" }), entries);
  assert.equal((await roundTrip(ctx))[1][4], 10);
  ctx.tab = "wastes";
  assert.equal((await roundTrip(ctx))[1][4], 2);
  ctx.tab = "history";
  ctx.filter = { dates: "?from=2026-01-01&to=2026-01-02", ingredient: "a", chain: false };
  ctx.history = entries;
  assert.equal((await roundTrip(ctx))[2][4], -2);
  ctx.tab = "report";
  ctx.report = { a: { end: 8 } };
  assert.equal((await roundTrip(ctx))[1].at(-1), 88);
});

test("chain report estimates closing value with each branch cost", async () => {
  const ctx = exportContext("report");
  ctx.filter = { chain: true, dates: "?from=2026-02-01&to=2026-02-28" };
  ctx.report = { a: { end: 6 } };
  for (const id of ["b", "c"]) {
    replies.set("/api/branches/" + id + "/inventory/report" + ctx.filter.dates, { a: { end: 3 } });
  }
  replies.set("/api/branches/c/stocks", { rows: [{ ingredientId: "a", avgCost: 20 }] });
  assert.equal((await roundTrip(ctx))[1].at(-1), 93);
});

test("BR5-27: stock and ingredients paginate after filtering and clamp the last page", async () => {
  const items = Array.from({ length: 21 }, (_, i) => ({
    id: String(i), name: "NL-" + (i + 1), purchaseUnit: "kg", baseUnit: "g", purchaseFactor: 1000, minStock: 10,
  }));
  const rows = items.map(item => ({ ingredientId: item.id, quantity: 3, low: true }));
  const names = new Map(items.map(item => [item.id, item.name]));
  for (const tab of ["stocks", "ingredients"]) {
    const show = (page, count) => render(tab, "OWNER", {
      page, items: items.slice(0, count), rows: rows.slice(0, count), names,
    });
    const pages = [1, 2, 3].map(page => show(page, 21));
    const values = pages.map(html => html.match(/NL-\d+/g));
    assert.deepEqual(values.map(list => list.length), [10, 10, 1]);
    assert.deepEqual(values.flat(), items.map(item => item.name));
    assert.match(pages[1], /aria-label="Trang 2" aria-current="page"/);
    assert.match(show(3, 20), /Trang 2\/2/);
    assert.doesNotMatch(show(1, 10), /Phân trang nguyên liệu/);
    const ctx = exportContext(tab);
    ctx.data.items = items;
    ctx.data.stocks.rows = rows;
    ctx.names = names;
    assert.equal((await exportTable(ctx, "current")).rows.length, 21);
  }
});

test("transfer receiving uses the original ticket limit after editing", () => {
  const { data } = exportContext("transfers");
  const ticket = { id: "tr", status: "IN_TRANSIT", branchId: "c", toBranchId: "b",
    startedAt: "2026-01-01", lines: [{ ingredientId: "a", quantity: 8 }] };
  data.tickets = [ticket];
  const draft = { ...ticket, lines: [{ ingredientId: "a", quantity: 9 }] };
  const html = render("transfers", "OWNER", { data, draft });
  assert.match(html, /max="8"/);
  assert.match(html, /Thực nhận vượt số đã gửi/);
});

test("cancelled transfers identify returned quantities and missing references", () => {
  const { data } = exportContext("transfers");
  data.tickets = [{ id: "tr", status: "CANCELLED", branchId: "b", toBranchId: "old-branch",
    startedAt: "2026-01-01", lines: [{ ingredientId: "old-item", quantity: 8, receivedQty: 8 }] }];
  const html = render("transfers", "OWNER", { data });
  assert.match(html, /hoàn 8/);
  assert.doesNotMatch(html, /nhận 8|undefined/);
  assert.match(html, /old-branch/);
  assert.match(html, /old-item/);
});

test("receipt conversion matches the three-decimal stock limit", () => {
  assert.equal(excel.validConversion(1.111, 0.5), false);
  assert.equal(excel.validConversion(1.112, 0.5), true);
  assert.equal(excel.validConversion(0.1, 0.1), true);
});

function render(tab, role, overrides = {}) {
  const items = [{ id: "a", name: "Bột", purchaseUnit: "kg", baseUnit: "g", purchaseFactor: 1000, minStock: 10 }];
  const rows = [{ ingredientId: "a", quantity: 5, avgCost: 12, low: true }];
  const dishes = [{ id: "d", name: "Bánh", cost: 60, price: 65000, margin: 64940 }];
  const locations = [{ id: "b", name: "Bếp chính", accessible: true }];
  const data = { items, stocks: { rows, portions: { d: 1 } }, suppliers: [], tickets: [], dishes };
  const session = { role, owner: role === "OWNER", tab, data, locations, items, branch: "b", rows,
    draft: blank(), names: new Map([["a", "Bột (g)"]]), alerts: 1 };
  return renderToStaticMarkup(createElement(InventoryPage, { session: { ...session, ...overrides } }));
}

test("transfer labels show current balance and reject amounts over stock", () => {
  const draft = { lines: [{ ingredientId: "a", quantity: 6 }] };
  const html = render("transfers", "MANAGER", { draft });
  assert.match(html, /Hiện có: 5 g/);
  assert.match(html, /max="5"/);
  assert.match(html, /vượt tồn kho/);
});

test("stock count inputs allow blanks for nonnegative balances only", () => {
  const draft = { id: "c", lines: [{ ingredientId: "a", bookQty: 5 }] };
  const html = render("counts", "MANAGER", { draft });
  assert.match(html, /placeholder="Giữ 5"/);
  assert.doesNotMatch(html, /<input[^>]*type="number"[^>]*required/);
  draft.lines[0].bookQty = -2;
  assert.match(render("counts", "MANAGER", { draft }), /Cần nhập số đếm thực tế/);
});

test("owner inventory views render populated content for every tab", () => {
  for (const tab of tabs("OWNER")) {
    const heading = renderToStaticMarkup(createElement("h2", null, labels[tab]));
    assert.ok(render(tab, "OWNER").includes(heading), tab);
  }
  const shared = render("recipes", "OWNER");
  assert.match(shared, /Áp dụng cho tất cả chi nhánh/);
  assert.match(shared, /wf6-menuRecipes.xlsx/);
  assert.match(shared, /Chi nhánh xem tồn và giá vốn/);
  assert.match(render("recipes", "OWNER"), /64\.940/);
  assert.match(render("opening", "OWNER"), /\.xlsx/);
});

test("all branches displays comparable portions and avoids incomplete totals", () => {
  const availability = [{ location: { id: "2", name: "No 2" }, portions: { d: 40 } },
    { location: { id: "3", name: "No 3" }, portions: { d: 35 } }];
  const data = { dishes: [{ id: "d", name: "Gỏi", cost: 0 }], availability };
  const view = () => render("recipes", "OWNER", { allBranches: true, data });
  assert.match(view(), /Tất cả chi nhánh/);
  assert.match(view(), /No 2.*No 3.*40.*35.*75/);
  availability[1].portions = null;
  assert.match(view(), /Lỗi tải kho.*Thiếu dữ liệu/);
});

test("Excel controls follow catalog permissions and the currently open ticket", () => {
  const draft = { id: "x", lines: [{ ingredientId: "a", quantity: 1 }] };
  assert.doesNotMatch(render("suppliers", "MANAGER"), /Nhập Excel/);
  assert.doesNotMatch(render("recipes", "MANAGER"), /Nhập Excel/);
  assert.match(render("wastes", "KDS"), /wf6-wastes.xlsx/);
  assert.match(render("transfers", "MANAGER", { draft }), /wf6-receive.xlsx/);
  assert.match(render("counts", "MANAGER", { draft }), /wf6-counts.xlsx/);
  assert.match(render("recipes", "OWNER", { draft }), /wf6-recipes.xlsx/);
  assert.match(render("receipts", "MANAGER"), /wf6-receipts.xlsx/);
  assert.match(render("transfers", "MANAGER"), /wf6-transfers.xlsx/);
  const batch = { sheet: "suppliers", rows: [["ABC", "0123", "Hà Nội"]] };
  const preview = render("suppliers", "OWNER", { batch });
  assert.match(preview, /Xác nhận thêm 1 dòng/);
  assert.match(preview, /aria-label="Điện thoại dòng 2" value="0123"/);
  assert.doesNotMatch(preview, /Thêm mới/);
});

test("invalid Excel cells remain editable and disable saving until corrected", () => {
  const batch = { sheet: "opening", rows: [["Bột", "12", "-5"]] };
  const html = render("opening", "OWNER", { batch, batchError: "Dòng 2: Đơn giá sai" });
  assert.match(html, /inv-invalid/);
  assert.match(html, /Đơn giá gốc \(₫\) dòng 2" value="-5"/);
  assert.match(html, /disabled="">Ghi tồn đầu kỳ/);
  assert.match(render("stocks", "MANAGER"), /Tạo phiếu kiểm kê/);
  assert.doesNotMatch(render("stocks", "STAFF"), /Tạo phiếu kiểm kê/);
});

test("staff can see low stock but not purchase costs or receipt controls", () => {
  const html = render("stocks", "STAFF");
  assert.match(html, /Bột \(g\)/);
  assert.match(html, /Tồn thấp/);
  assert.doesNotMatch(html, /Giá vốn|Nhập hàng|Hủy hàng/);
});
