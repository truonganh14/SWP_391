import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import test from "node:test";
import { createContext, SourceTextModule } from "node:vm";
import ts from "typescript";

const source = await readFile(new URL("../src/app/roleAccess.ts", import.meta.url), "utf8");
const { outputText } = ts.transpileModule(source, {
  compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022 },
});
const module = new SourceTextModule(outputText, { context: createContext({}) });
await module.link(() => assert.fail("roleAccess.ts should not import dependencies"));
await module.evaluate();
const { canAccessPage, homePathFor } = module.namespace;

const menu = ["/dashboard", "/branches", "/dashboard/tables", "/orders", "/kds", "/order-history", "/menu", "/payment-settings",
  "/reports", "/subscriptions", "/settings", "/change-password", "/seed"];
const visible = (role) => menu.filter((path) => canAccessPage(path, role));

test("owner sees the whole restaurant menu", () => {
  assert.deepEqual(visible("OWNER"), menu);
});

test("manager sees branches, tables, orders, kitchen, history and change password only", () => {
  assert.deepEqual(visible("MANAGER"), ["/branches", "/dashboard/tables", "/orders", "/kds", "/order-history", "/change-password"]);
});

test("staff sees tables, orders, history and change password only", () => {
  assert.deepEqual(visible("STAFF"), ["/dashboard/tables", "/orders", "/order-history", "/change-password"]);
});

test("kitchen sees tables, kitchen screen and change password only", () => {
  assert.deepEqual(visible("KDS"), ["/dashboard/tables", "/kds", "/change-password"]);
});

test("unknown pages are owner-only", () => {
  assert.equal(canAccessPage("/something-new", "OWNER"), true);
  assert.equal(canAccessPage("/something-new", "STAFF"), false);
});

test("home page depends on role", () => {
  assert.equal(homePathFor("OWNER"), "/dashboard");
  assert.equal(homePathFor("ADMIN"), "/admin/dashboard");
  assert.equal(homePathFor("MANAGER"), "/branches");
  assert.equal(homePathFor("STAFF"), "/orders");
  assert.equal(homePathFor("KDS"), "/kds");
  assert.equal(homePathFor(undefined), "/dashboard");
});
