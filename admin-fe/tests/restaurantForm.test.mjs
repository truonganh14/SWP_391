import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import test from "node:test";
import ts from "typescript";

const source = await readFile(new URL("../src/features/restaurant/restaurantForm.ts", import.meta.url), "utf8");
const { outputText } = ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022 },
});
const { changedDraftFields, sampleInvoiceTax, settingsChanges, settingsDraft, validateRestaurantName, validateTaxRate } =
  await import(`data:text/javascript;base64,${Buffer.from(outputText).toString("base64")}`);

test("validates restaurant name after trimming against the 2–100 character limits", () => {
  for (const name of ["", "   ", " A ", "x".repeat(101)]) assert.notEqual(validateRestaurantName(name), "");
  for (const name of ["  Bếp Nhà  ", "AB", "x".repeat(100)]) assert.equal(validateRestaurantName(name), "");
});

test("handles localized decimal VAT, half-point steps and invoice amounts", () => {
  for (const rate of ["0", "8,5", "8.5", "100"]) assert.equal(validateTaxRate(rate), "");
  for (const rate of ["", "-0.5", "100.5", "8.25", "1e1", "10abc"]) assert.notEqual(validateTaxRate(rate), "");
  assert.equal(sampleInvoiceTax(10), 20_000);
  assert.equal(sampleInvoiceTax(8.5), 17_000);
});

test("builds a partial PUT and preserves values already stored by the backend", () => {
  const saved = settingsDraft({
    name: "Bếp Nhà",
    settings: { currency: "EUR", timezone: "Europe/Paris", taxRate: 10.25 },
  });
  assert.deepEqual(settingsChanges(saved, saved), {});
  assert.deepEqual(settingsChanges(saved, { ...saved, name: " Bếp Bên Sông " }), { name: "Bếp Bên Sông" });
  assert.deepEqual(settingsChanges(saved, { ...saved, currency: "USD", taxRate: "8,5" }), {
    settings: { currency: "USD", taxRate: 8.5 },
  });
  assert.deepEqual(settingsChanges(saved, { ...saved, taxRate: "10,25" }), {});
});

test("leaves absent legacy settings untouched and allows explicitly saving zero VAT", () => {
  const saved = settingsDraft({ name: "Bếp Nhà", settings: null });
  assert.deepEqual(saved, { name: "Bếp Nhà", taxRate: "", currency: "", timezone: "" });
  assert.deepEqual(settingsChanges(saved, { ...saved, taxRate: "0" }), { settings: { taxRate: 0 } });
});

test("restoring edits after reauthentication preserves newly loaded untouched settings", () => {
  const saved = { name: "Bếp Nhà", taxRate: "10", currency: "VND", timezone: "Asia/Bangkok" };
  const draft = { ...saved, name: "  Bếp Mới ", taxRate: "8,5" };
  const fresh = { ...saved, currency: "USD" };
  assert.deepEqual({ ...fresh, ...changedDraftFields(saved, draft) }, {
    name: "  Bếp Mới ", taxRate: "8,5", currency: "USD", timezone: "Asia/Bangkok",
  });
});
