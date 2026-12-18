import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import test from "node:test";
import { createContext, SourceTextModule } from "node:vm";
import ts from "typescript";

const context = createContext({ URLSearchParams });
const source = await readFile(new URL("../src/features/inventory/inventory.ts", import.meta.url), "utf8");
const compiled = ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022 },
});
const inventory = new SourceTextModule(compiled.outputText, { context });
const auth = new SourceTextModule("export const authenticatedRequest = null", { context });
await inventory.link(() => auth);
await inventory.evaluate();
const { tabs, action, inventoryRoute, inventoryParams } = inventory.namespace;

test("reloading an inventory URL keeps the selected tab and accessible branch", () => {
  const locations = [{ id: "b2", accessible: true }, { id: "b3", accessible: true }];
  for (const role of ["OWNER", "MANAGER", "KDS", "STAFF"]) {
    for (const tab of tabs(role)) {
      const params = inventoryParams(new URLSearchParams("lang=vi"), tab, "b3");
      const restored = inventoryRoute(new URLSearchParams(params.toString()), role, "b3", locations);
      assert.equal(restored.tab, tab);
      assert.equal(restored.branch, "b3");
      assert.equal(params.get("lang"), "vi");
    }
  }
});

test("inventory URL cannot select another tenant or restricted tab", () => {
  const params = new URLSearchParams("tab=ingredients&branch=private");
  const locations = [{ id: "private", accessible: false }, { id: "b2", accessible: true }];
  assert.equal(inventoryRoute(params, "MANAGER", "", locations).branch, "b2");
  assert.equal(inventoryRoute(params, "MANAGER", "", locations).tab, "stocks");
  assert.equal(inventoryRoute(params, "STAFF", "assigned", locations).branch, "assigned");
  assert.equal(inventoryRoute(params, "OWNER", "", []).branch, "");
});

test("staff view balances and kitchen can record waste", () => {
  assert.deepEqual([...tabs("STAFF")], ["stocks"]);
  assert.deepEqual([...tabs("KDS")], ["stocks", "wastes"]);
  assert.ok(tabs("OWNER").includes("ingredients"));
  assert.ok(!tabs("MANAGER").includes("ingredients"));
});

test("blank counts use the original book quantity while an explicit zero stays zero", () => {
  const draft = { id: "c", lines: [
    { ingredientId: "a", bookQty: 4.125 },
    { ingredientId: "b", bookQty: 7, quantity: 0 },
    { ingredientId: "c", bookQty: 5, quantity: 6 },
  ] };
  const result = action("counts", "b", draft, new FormData());
  assert.equal(result.path, "/branches/b/stock-counts/c");
  assert.equal(result.method, "PUT");
  assert.deepEqual([...result.body.lines.map(l => l.quantity)], [4.125, 0, 6]);
  assert.equal(draft.lines[0].quantity, undefined);
});

test("receiving a transfer uses the transfer endpoint and actual quantity", () => {
  const input = { id: "ticket", lines: [{ ingredientId: "a", quantity: 2 }] };
  const result = action("transfers", "branch", input, new FormData());
  assert.equal(result.path, "/stock-transfers/ticket/receive");
  assert.equal(result.method, "POST");
  assert.equal(result.body.lines[0].quantity, 2);
});

test("editing a receipt preserves its id and uses the selected supplier", () => {
  const form = new FormData();
  form.set("supplierId", "new");
  const result = action("receipts", "b", { id: "r", supplierId: "old", lines: [] }, form);
  assert.equal(result.method, "PUT");
  assert.equal(result.path, "/branches/b/stock-receipts/r");
  assert.equal(result.body.supplierId, "new");
});
