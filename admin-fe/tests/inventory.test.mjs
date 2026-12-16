import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import test from "node:test";
import { createContext, SourceTextModule } from "node:vm";
import ts from "typescript";

const context = createContext({});
const source = await readFile(new URL("../src/features/inventory/inventory.ts", import.meta.url), "utf8");
const compiled = ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022 },
});
const inventory = new SourceTextModule(compiled.outputText, { context });
const auth = new SourceTextModule("export const authenticatedRequest = null", { context });
await inventory.link(() => auth);
await inventory.evaluate();
const { tabs, action } = inventory.namespace;

test("staff view balances and kitchen can record waste", () => {
  assert.deepEqual([...tabs("STAFF")], ["stocks"]);
  assert.deepEqual([...tabs("KDS")], ["stocks", "wastes"]);
  assert.ok(tabs("OWNER").includes("ingredients"));
  assert.ok(!tabs("MANAGER").includes("ingredients"));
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
