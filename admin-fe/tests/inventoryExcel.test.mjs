import test from "node:test";
import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import { fileURLToPath } from "node:url";
import { createContext, SourceTextModule } from "node:vm";
import { readSheet } from "read-excel-file/node";
import ts from "typescript";

const source = await readFile(new URL("../src/features/inventory/inventoryExcel.ts", import.meta.url), "utf8");
const compiled = ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022 },
});
const mod = new SourceTextModule(compiled.outputText, { context: createContext({ Date }) });
await mod.link(() => assert.fail("Unexpected import"));
await mod.evaluate();
const { columns, parseRows, sheetFor, readInventory } = mod.namespace;
const samples = {};
for (const sheet of Object.keys(columns)) {
  const file = fileURLToPath(new URL("../public/templates/wf6-" + sheet + ".xlsx", import.meta.url));
  samples[sheet] = await readSheet(file);
}
const empty = { items: [], suppliers: [] };
const items = parseRows(samples.ingredients, "ingredients", empty, {}).records.map((row, i) => ({ ...row, id: String(i) }));
const data = { ...empty, items, tickets: [], stocks: { rows: items.map(i => ({ ingredientId: i.id, quantity: 1000000 })) } };
const { previewRows, validateBatch, editCell } = mod.namespace;

test("overwrite matches existing IDs and keeps new ingredients separate", () => {
  const batch = { ...previewRows(samples.ingredients, "ingredients"), overwrite: true };
  const mixed = { ...data, items: [items[0]] };
  const result = validateBatch(editCell(batch, 0, 4, "850"), mixed, {});
  assert.equal(result.targets[0].id, items[0].id);
  assert.equal(result.records[0].minStock, 850);
  assert.equal(result.targets[1], undefined);
  assert.throws(() => validateBatch(editCell(batch, 0, 1, "other"), mixed, {}), /đơn vị gốc/);
  assert.throws(() => validateBatch(editCell(batch, 1, 0, items[0].name), mixed, {}), /Trùng tên/);
});

test("supplier overwrite refuses ambiguous names", () => {
  const batch = { ...previewRows(samples.suppliers, "suppliers"), overwrite: true };
  const supplier = { id: "s1", name: batch.rows[0][0] };
  const input = { ...data, suppliers: [supplier] };
  assert.equal(validateBatch(batch, input, {}).targets[0].id, "s1");
  input.suppliers.push({ ...supplier, id: "s2" });
  assert.throws(() => validateBatch(batch, input, {}), /Nhiều bản ghi/);
});

test("editing preview replaces only the selected value and sends validated values", () => {
  const original = previewRows(samples.ingredients, "ingredients");
  const edited = editCell(original, 0, 4, "2,5");
  assert.notEqual(original.rows[0][4], edited.rows[0][4]);
  assert.equal(validateBatch(edited, { ...empty, tickets: [] }, {}).records[0].minStock, 2.5);
  const supplier = editCell(previewRows(samples.suppliers, "suppliers"), 0, 1, "0012");
  assert.equal(validateBatch(supplier, data, {}).records[0].phone, "0012");
  assert.throws(() => validateBatch(editCell(edited, 1, 0, edited.rows[0][0]), data, {}), /Đã có/);
});

test("retry after a partial save keeps edits without resending completed records", () => {
  const batch = editCell(previewRows(samples.suppliers, "suppliers"), 1, 1, "01234");
  const pending = mod.namespace.remainingRows(batch, 1);
  const retry = validateBatch(pending, data, {});
  assert.equal(retry.records.length, 1);
  assert.equal(retry.records[0].phone, "01234");
  assert.equal(retry.records[0].name, samples.suppliers[2][0]);
});

test("bad numbers and dates can be corrected without reloading the file", () => {
  let batch = previewRows([columns.receipts, ["Thịt bò", -2, 15000, "2027-02-29"]], "receipts");
  assert.throws(() => validateBatch(batch, data, {}), /Dòng 2/);
  batch = editCell(batch, 0, 1, "2.5");
  assert.throws(() => validateBatch(batch, data, {}), /Hạn dùng/);
  batch = editCell(batch, 0, 3, "2028-02-29");
  const parsed = validateBatch(batch, data, {});
  assert.equal(parsed.lines[0].quantity, 2.5);
  assert.equal(parsed.lines[0].expiryDate, "2028-02-29");
});

test("manual changes to imported transfer quantities still respect original amounts", () => {
  const draft = { id: "x", lines: [{ ingredientId: "0", quantity: 10 }] };
  const batch = previewRows([columns.receive, ["Thịt bò", 12]], "receive");
  assert.throws(() => validateBatch(batch, data, draft), /vượt/);
  assert.equal(validateBatch(editCell(batch, 0, 1, "0"), data, draft).lines[0].quantity, 0);
});

test("shared recipes group non-adjacent rows and retry only unsaved dishes", () => {
  const { groupRecipes, unsavedRecipes } = mod.namespace;
  const sheet = sheetFor("recipes", {});
  assert.equal(sheet, "menuRecipes");
  assert.equal(sheetFor("recipes", { id: "a" }), "recipes");
  const batch = previewRows(samples.menuRecipes, sheet);
  const dishes = [...new Set(batch.rows.map(row => row[0]))].map((name, i) => ({ id: String(i), name, cost: i ? null : 0 }));
  const ingredients = [...new Set(batch.rows.map(row => row[1]))].map((name, i) => ({ id: String(i), name }));
  const input = { dishes, items: ingredients };
  batch.rows.push(batch.rows.shift());
  const groups = groupRecipes(batch, input);
  assert.equal(groups.length, 10);
  assert.equal(groups[0].existing, true);
  assert.equal(groups[1].existing, false);
  assert.equal(groupRecipes(unsavedRecipes(batch, groups.slice(0, 2)), input).length, 8);
  assert.throws(() => groupRecipes(editCell(batch, 0, 0, "???"), input), /Dòng 2/);
  assert.throws(() => groupRecipes(editCell(batch, 0, 2, "0"), input), /Dòng 2/);
  assert.throws(() => groupRecipes({ ...batch, rows: [...batch.rows, batch.rows[0]] }, input), /Trùng nguyên liệu/);
});

test("all ten real templates parse, including the existing opening workbook", () => {
  assert.equal(Object.keys(samples).length, 10);
  assert.equal(items.length, 30);
  const suppliers = parseRows(samples.suppliers, "suppliers", data, {});
  assert.equal(suppliers.records[0].phone, "0900000001");
  for (const tab of ["recipes", "opening", "receipts", "wastes", "transfers"]) {
    const result = parseRows(samples[tab], tab, data, {});
    assert.equal(result.lines.length, samples[tab].length - 1);
    assert.ok(result.lines.every(line => line.ingredientId && line.quantity > 0));
  }
  const ticket = { id: "transfer", lines: parseRows(samples.transfers, "transfers", data, {}).lines };
  assert.equal(sheetFor("transfers", ticket), "receive");
  const received = parseRows(samples.receive, "receive", data, ticket);
  assert.equal(received.lines[0].quantity, 490);
  const count = { id: "count", lines: items.map(i => ({ ingredientId: i.id, bookQty: 42 })) };
  const counted = parseRows(samples.counts, "counts", data, count);
  assert.equal(counted.lines[0].bookQty, 42);
  assert.equal(counted.lines.length, 30);
});

test("invalid and duplicate catalog rows report the offending row", () => {
  assert.throws(() => parseRows(samples.ingredients, "ingredients", data, {}), /Dòng 2/);
  assert.throws(() => parseRows([columns.suppliers, ["ABC"], [" abc "]], "suppliers", empty, {}), /Dòng 3/);
  assert.throws(() => parseRows([columns.ingredients, ["Bột", "g", "kg", 0, 5]], "ingredients", empty, {}), /Hệ số/);
  assert.throws(() => parseRows(samples.opening, "receipts", data, {}), /Sai mẫu/);
});

test("orders reject unknown ingredients, invalid quantities, prices and expiry dates", () => {
  const receipt = row => parseRows([columns.receipts, row], "receipts", data, {});
  assert.throws(() => receipt(["missing", 1, 10]), /Chưa có/);
  assert.throws(() => receipt(["Thịt bò", 0.0001, 10]), /Số lượng/);
  assert.throws(() => receipt(["Thịt bò", 1, -1]), /Đơn giá/);
  assert.throws(() => receipt(["Thịt bò", 1, 10, "2027-02-29"]), /Hạn dùng/);
  assert.equal(receipt(["Thịt bò", "1,5", 10, new Date("2028-02-29")]).lines[0].expiryDate, "2028-02-29");
});

test("count and transfer lines follow ticket order, include zeros and reject over-receipt", () => {
  const ticket = { id: "x", lines: [{ ingredientId: "1", quantity: 20 }, { ingredientId: "0", quantity: 30 }] };
  const rows = [columns.receive, ["Thịt bò", 0], ["Ức gà", 15]];
  const result = parseRows(rows, "receive", data, ticket);
  assert.equal(result.lines[0].quantity, 15);
  assert.equal(result.lines[1].quantity, 0);
  assert.throws(() => parseRows(rows.slice(0, 2), "receive", data, ticket), /đúng và đủ/);
  assert.throws(() => parseRows(rows, "receive", data, { ...ticket, lines: ticket.lines.map(l => ({ ...l, quantity: 10 })) }), /vượt/);
  assert.equal(ticket.lines[0].quantity, 20);
});

test("negative numeric cells cannot be saved from inventory workbooks", () => {
  const numeric = { ingredients: [3, 4], recipes: [1], opening: [1, 2], receipts: [1, 2],
    wastes: [1], counts: [1], transfers: [1], receive: [1] };
  for (const [sheet, indexes] of Object.entries(numeric)) {
    for (const index of indexes) {
      const row = [...samples[sheet][1]];
      row[index] = "-0.5";
      assert.throws(() => parseRows([columns[sheet], row], sheet, data, {}, true), /Dòng 2/, sheet);
    }
  }
});

test("count spreadsheet accepts blanks only for known nonnegative book balances", () => {
  const draft = { id: "c", lines: [{ ingredientId: "0", bookQty: 9 }, { ingredientId: "1", bookQty: 4 }] };
  const rows = [columns.counts, ["Thịt bò", ""], ["Ức gà", 0]];
  const result = parseRows(rows, "counts", data, draft);
  assert.equal(result.lines[0].quantity, 9);
  assert.equal(result.lines[1].quantity, 0);
  draft.lines[0].bookQty = -1;
  assert.throws(() => parseRows(rows, "counts", data, draft), /thực tế/);
  rows[1][1] = -1;
  assert.throws(() => parseRows(rows, "counts", data, draft), /Dòng 2/);
});

test("imported transfers cannot exceed source stock, even after editing", () => {
  const stock = { ...data, stocks: { rows: [{ ingredientId: "0", quantity: 3.25 }] } };
  const batch = previewRows([columns.transfers, ["Thịt bò", 3.25]], "transfers");
  assert.equal(validateBatch(batch, stock, {}).lines[0].quantity, 3.25);
  assert.throws(() => validateBatch(editCell(batch, 0, 1, "3.251"), stock, {}), /chỉ còn/);
  assert.throws(() => validateBatch(editCell(batch, 0, 1, "-1"), stock, {}), /Dòng 2/);
});

test("rejects large files, unsupported extensions and empty worksheets", async () => {
  await assert.rejects(readInventory({ name: "x.xls", size: 5 }, "opening", data, {}), /xlsx/);
  await assert.rejects(readInventory({ name: "x.xlsx", size: 6000000 }, "opening", data, {}), /5 MB/);
  assert.throws(() => parseRows([columns.opening], "opening", data, {}), /Không có dữ liệu/);
});
