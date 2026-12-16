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
provide("@/shared/auth", { authenticatedRequest: assert.fail });
provide("./inventory.css", {});
provide("./useInventory", { useInventory: state => state });
const { tabs, labels, blank } = await load("inventory.ts", "./inventory");
await load("InventoryForms.tsx", "./InventoryForms");
const { default: InventoryPage } = await load("InventoryPage.tsx", "./InventoryPage");

function render(tab, role) {
  const items = [{ id: "a", name: "Bột", purchaseUnit: "kg", baseUnit: "g", purchaseFactor: 1000, minStock: 10 }];
  const rows = [{ ingredientId: "a", quantity: 5, avgCost: 12, low: true }];
  const dishes = [{ id: "d", name: "Bánh", cost: 60, price: 65000, margin: 64940 }];
  const locations = [{ id: "b", name: "Bếp chính", accessible: true }];
  const data = { items, stocks: { rows, portions: { d: 1 } }, suppliers: [], tickets: [], dishes };
  const session = { role, owner: role === "OWNER", tab, data, locations, items, branch: "b", rows,
    draft: blank(), names: new Map([["a", "Bột (g)"]]), alerts: 1 };
  return renderToStaticMarkup(createElement(InventoryPage, { session }));
}

test("owner inventory views render populated content for every tab", () => {
  for (const tab of tabs("OWNER")) {
    const heading = renderToStaticMarkup(createElement("h2", null, labels[tab]));
    assert.ok(render(tab, "OWNER").includes(heading), tab);
  }
  assert.match(render("recipes", "OWNER"), /64\.940/);
  assert.match(render("opening", "OWNER"), /\.xlsx/);
});

test("staff can see low stock but not purchase costs or receipt controls", () => {
  const html = render("stocks", "STAFF");
  assert.match(html, /Bột \(g\)/);
  assert.match(html, /Tồn thấp/);
  assert.doesNotMatch(html, /Giá vốn|Nhập hàng|Hủy hàng/);
});
