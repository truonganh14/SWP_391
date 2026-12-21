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
  const source = await readFile(new URL("../src/" + file, import.meta.url), "utf8");
  const { outputText } = ts.transpileModule(source, { fileName: file, compilerOptions: {
    module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022, jsx: ts.JsxEmit.ReactJSX } });
  const module = new SourceTextModule(outputText, { context });
  await module.link((key) => modules.get(key));
  await module.evaluate();
  return module;
}

const icon = () => null;
const model = await load("features/notifications/notification.ts");
modules.set("./notification", model);
modules.set("@/app/roleAccess", await load("app/roleAccess.ts"));
provide("react", { useState: react.useState });
provide("react/jsx-runtime", runtime);
provide("lucide-react", { Bell: icon, BellOff: icon, BellRing: icon, ChefHat: icon, ConciergeBell: icon, PackageOpen: icon, ReceiptText: icon });
provide("react-router-dom", { Link: ({ to, ...props }) => react.createElement("a", { href: to, ...props }) });
provide("@/shared/Dropdown", { default: ({ label, trigger }) => react.createElement("button", { "aria-label": label }, trigger) });
provide("./notifications.css", {});
const { NotificationPanel, default: NotificationBell } = (await load("features/notifications/NotificationBell.tsx")).namespace;
const { default: StaffCallAlerts } = (await load("features/notifications/StaffCallAlerts.tsx")).namespace;
const { openCalls } = model.namespace;

const now = Date.parse("2026-12-18T12:00:00Z");
const notif = (id, values = {}) => ({ id, type: "CUSTOMER_CALL", title: "Khách gọi nhân viên", description: "Bàn A1: Cần thêm nước",
  link: null, refId: "t1", branchId: "b1", branchName: "Quận 1", isTaken: false, takenByName: null, createdAt: "2026-12-18T11:55:00Z", ...values });
const cash = (id, values) => notif(id, { description: "Bàn A1: Muốn trả tiền mặt - Lan", link: "/payments", ...values });
const render = (component, items, props = {}) => renderToStaticMarkup(react.createElement(component,
  { notifications: { items, now, error: "", reload() {}, take() {} }, close() {}, ...props }));

test("AC4-10: a cash call names the table and links to the payment page", () => {
  const html = render(StaffCallAlerts, [cash("1")]);
  assert.match(html, /Bàn A1: Muốn trả tiền mặt - Lan/);
  assert.match(html, /5 phút trước/);
  assert.match(html, /href="\/payments"/);
  assert.match(html, /Đã xử lý/);
});

test("BR4-26: only open calls from the last hour show, repeated requests are merged", () => {
  const calls = openCalls([
    cash("3", { description: "Bàn A1: Muốn trả tiền mặt - Nam" }), notif("2"), cash("1"),
    notif("taken", { refId: "t2", isTaken: true }),
    notif("old", { refId: "t3", createdAt: "2026-12-18T11:00:00Z" }),
    notif("order", { type: "NEW_ORDER", refId: "o1" }),
  ], now);
  assert.deepEqual(Array.from(calls, (call) => Array.from(call.ids)), [["3", "1"], ["2"]]);
  assert.match(calls[0].description, /Nam/);
});

test("BR4-27: the bell counts and lists what nobody has taken", () => {
  const items = [notif("1", { type: "NEW_ORDER", title: "Đơn mới", link: "/orders" }), notif("2", { isTaken: true, takenByName: "Bình" })];
  const bell = render(NotificationBell, items);
  assert.match(bell, /Thông báo, 1 mục chờ xử lý/);
  const panel = render(NotificationPanel, items, { role: "STAFF" });
  assert.match(panel, /Đơn mới/);
  assert.match(panel, /href="\/orders"/);
  assert.doesNotMatch(panel, /Bình|Dữ liệu mẫu|Quận 1/);
  assert.doesNotMatch(render(NotificationBell, []), /notification-badge/);
  assert.match(render(NotificationPanel, []), /Không còn thông báo chờ xử lý/);
});

test("BR4-27: owners see the branch but no link to a page they cannot use", () => {
  const panel = render(NotificationPanel, [cash("1")], { role: "OWNER" });
  assert.match(panel, /Quận 1/);
  assert.doesNotMatch(panel, /href=/);
});
