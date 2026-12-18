import assert from "node:assert/strict";
import { readFile } from "node:fs/promises";
import test from "node:test";
import { createContext, SourceTextModule, SyntheticModule } from "node:vm";
import * as react from "react";
import * as runtime from "react/jsx-runtime";
import { renderToStaticMarkup } from "react-dom/server";
import ts from "typescript";

const context = createContext({});
const modules = new Map();

function provide(name, values) {
  modules.set(name, new SyntheticModule(Object.keys(values), function () {
    for (const [key, value] of Object.entries(values)) this.setExport(key, value);
  }, { context }));
}

async function load(file) {
  const source = await readFile(new URL("../src/features/orders/" + file, import.meta.url), "utf8");
  const { outputText } = ts.transpileModule(source, { fileName: file, compilerOptions: {
    module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022, jsx: ts.JsxEmit.ReactJSX } });
  const module = new SourceTextModule(outputText, { context });
  await module.link((key) => modules.get(key));
  await module.evaluate();
  return module;
}

const callModule = await load("staffCall.ts");
modules.set("../staffCall", callModule);
provide("react", { useEffect: react.useEffect, useState: react.useState });
provide("react/jsx-runtime", runtime);
provide("lucide-react", { BellRing: () => null });
provide("react-router-dom", { Link: ({ to, ...props }) => react.createElement("a", { href: to, ...props }) });
provide("socket.io-client", { io: () => { throw new Error("unexpected socket"); } });
provide("@/shared/auth", { apiBase: "" });
provide("../orderService", { playBell() {}, time: () => "14:30" });
provide("../orders.css", {});
const { StaffCallList } = (await load("components/StaffCallAlerts.tsx")).namespace;
const { addStaffCall } = callModule.namespace;

const table = { id: "t1", name: "A1" };
const render = (calls) => renderToStaticMarkup(react.createElement(StaffCallList, { calls, onDone() {} }));

test("AC4-10: a cash request names the table and links to the payment page", () => {
  const html = render(addStaffCall([], { table, requestType: "CASH_PAYMENT", note: "Lan" }, "now"));
  assert.match(html, /Bàn A1: Muốn trả tiền mặt/);
  assert.match(html, /14:30 · Lan/);
  assert.match(html, /href="\/payments"/);
  assert.match(html, /Đã xử lý/);
});

test("BR4-26: a wrong-item report shows its note and has no payment link", () => {
  const html = render(addStaffCall([], { table, requestType: "GENERAL_ASSISTANCE", note: "Món sai: Phở bò" }, "now"));
  assert.match(html, /Cần hỗ trợ/);
  assert.match(html, /Món sai: Phở bò/);
  assert.doesNotMatch(html, /\/payments/);
});

test("BR4-26: repeating a request refreshes its time, other requests stay", () => {
  let calls = addStaffCall([], { table, requestType: "CASH_PAYMENT", note: "Lan" }, "1");
  calls = addStaffCall(calls, { table, requestType: "REFILL_WATER" }, "2");
  calls = addStaffCall(calls, { table, requestType: "CASH_PAYMENT", note: "Nam" }, "3");
  assert.deepEqual(Array.from(calls, (call) => [call.request, call.calledAt]),
    [["Muốn trả tiền mặt", "3"], ["Cần thêm nước", "2"]]);
  calls = addStaffCall(calls, { table: { id: "t2", name: "A2" }, requestType: "CASH_PAYMENT" }, "4");
  assert.equal(calls.length, 3);
});
