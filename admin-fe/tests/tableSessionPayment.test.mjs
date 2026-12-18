import assert from "node:assert/strict";
import { readFileSync } from "node:fs";
import test from "node:test";
import vm from "node:vm";
import ts from "typescript";

async function loadModule(authenticatedRequest = async () => { throw new Error("unexpected request"); }) {
  const source = readFileSync(new URL("../src/features/tables/tableSessionPayment.ts", import.meta.url), "utf8");
  const { outputText } = ts.transpileModule(source, {
    compilerOptions: { module: ts.ModuleKind.ESNext, target: ts.ScriptTarget.ES2022 },
  });
  const context = vm.createContext({ AbortSignal, URLSearchParams, encodeURIComponent, Math, Set, Map, Error, JSON });
  const mod = new vm.SourceTextModule(outputText, { context });
  const authMod = new vm.SyntheticModule(
    ["authenticatedRequest"],
    function init() {
      this.setExport("authenticatedRequest", authenticatedRequest);
    },
    { context },
  );
  await mod.link(async (specifier) => {
    if (specifier === "@/shared/auth") return authMod;
    throw new Error(`Unexpected import: ${specifier}`);
  });
  await mod.evaluate();
  return mod.namespace;
}

test("enforces OWNER, MANAGER, STAFF access and blocks KDS/ADMIN for table orders and payment", async () => {
  const { canAccessTableOrdersAndPayment } = await loadModule();
  assert.equal(canAccessTableOrdersAndPayment("OWNER"), true);
  assert.equal(canAccessTableOrdersAndPayment("MANAGER"), true);
  assert.equal(canAccessTableOrdersAndPayment("STAFF"), true);
  assert.equal(canAccessTableOrdersAndPayment("KDS"), false);
  assert.equal(canAccessTableOrdersAndPayment("ADMIN"), false);
  assert.equal(canAccessTableOrdersAndPayment(undefined), false);
});

test("merges active table order items with invoice totals and enforces payable guard", async () => {
  const { buildTableOrderSummary } = await loadModule();
  const activeOrders = [
    {
      orderId: "ord-1",
      tableId: "table-1",
      tableName: "Bàn 01",
      createdAt: "2026-12-16T08:00:00Z",
      total: 165000,
      isPaid: false,
      items: [
        { _id: "item-1", nameSnapshot: "Phở bò", priceSnapshot: 60000, quantity: 2, status: "served", note: "Ít hành" },
        { _id: "item-2", nameSnapshot: "Trà đào", priceSnapshot: 30000, quantity: 1, status: "cooking", note: null },
        { _id: "item-3", nameSnapshot: "Bánh mì", priceSnapshot: 25000, quantity: 1, status: "cancelled", note: null },
      ],
    },
    {
      orderId: "ord-other",
      tableId: "table-2",
      tableName: "Bàn 02",
      createdAt: "2026-12-16T08:01:00Z",
      total: 50000,
      isPaid: false,
      items: [{ _id: "item-other", nameSnapshot: "Cà phê", priceSnapshot: 50000, quantity: 1, status: "ready" }],
    },
  ];
  const invoiceView = {
    invoice: {
      tableId: "table-1",
      tableName: "Bàn 01",
      orderIds: ["ord-1"],
      lines: [
        { orderItemId: "item-1", menuItemId: "m1", name: "Phở bò", quantity: 2, subtotal: 120000, tax: 12000, total: 132000 },
        { orderItemId: "item-2", menuItemId: "m2", name: "Trà đào", quantity: 1, subtotal: 30000, tax: 3000, total: 33000 },
      ],
      subtotal: 150000,
      tax: 15000,
      total: 165000,
      payable: false,
    },
    payment: null,
  };

  const summary = buildTableOrderSummary(activeOrders, "table-1", invoiceView);
  assert.equal(summary.items.length, 3);
  assert.equal(summary.activeItemCount, 3);
  assert.equal(summary.pendingItemCount, 1);
  assert.equal(summary.subtotal, 150000);
  assert.equal(summary.tax, 15000);
  assert.equal(summary.total, 165000);
  assert.equal(summary.items[0].lineTotal, 132000);
  assert.equal(summary.items[2].cancelled, true);
  assert.equal(summary.items[2].lineTotal, 0);
  assert.equal(summary.canPay, false);
  assert.equal(summary.canPrintInvoice, true);

  const readySummary = buildTableOrderSummary(
    [{
      ...activeOrders[0],
      items: activeOrders[0].items.map((item) => (item._id === "item-2" ? { ...item, status: "ready" } : item)),
    }],
    "table-1",
    { ...invoiceView, invoice: { ...invoiceView.invoice, payable: true } },
  );
  assert.equal(readySummary.pendingItemCount, 0);
  assert.equal(readySummary.canPay, true);
  assert.equal(readySummary.canPrintInvoice, true);
});

test("keeps paid invoice lines printable after active orders are closed", async () => {
  const { buildTableOrderSummary } = await loadModule();
  const paidView = {
    invoice: {
      tableId: "table-1",
      tableName: "Bàn 01",
      orderIds: ["ord-1"],
      lines: [
        { orderItemId: "item-1", menuItemId: "m1", name: "Phở bò", quantity: 2, subtotal: 120000, tax: 12000, total: 132000 },
      ],
      subtotal: 120000,
      tax: 12000,
      total: 132000,
      payable: true,
    },
    payment: {
      id: "pay-1",
      sessionId: "sess-1",
      method: "cash",
      paymentSuccess: true,
      amount: 132000,
      cashReceived: 150000,
      change: 18000,
      paidAt: "2026-12-16T08:30:00Z",
    },
  };

  const summary = buildTableOrderSummary([], "table-1", paidView);
  assert.equal(summary.isPaid, true);
  assert.equal(summary.items.length, 1);
  assert.equal(summary.items[0].name, "Phở bò");
  assert.equal(summary.canPay, false);
  assert.equal(summary.canPrintInvoice, true);
});

test("calls exact WF5 endpoints and request payloads for invoice, cash, qr, and transfer confirm", async () => {
  const calls = [];
  const { tableSessionPaymentService } = await loadModule(async (path, token, options) => {
    calls.push({ path, token, method: options?.method, body: options?.body ? JSON.parse(options.body) : undefined });
    return { ok: true, json: async () => ({ success: true, data: { ok: true } }) };
  });

  await tableSessionPaymentService.invoice("tok", "sess-1");
  await tableSessionPaymentService.transfers("tok", "sess-1");
  await tableSessionPaymentService.payCash("tok", "sess-1", 200000, 185000);
  await tableSessionPaymentService.createQr("tok", "sess-1");
  await tableSessionPaymentService.confirmTransfer("tok", "pay-9", 185000, "FT12345");

  assert.deepEqual(calls, [
    { path: "/api/payments/sessions/sess-1/invoice", token: "tok", method: "GET", body: undefined },
    { path: "/api/payments/sessions/sess-1/transfers", token: "tok", method: "GET", body: undefined },
    { path: "/api/payments/sessions/sess-1/cash", token: "tok", method: "POST", body: { received: 200000, expectedTotal: 185000 } },
    { path: "/api/payments/sessions/sess-1/qr", token: "tok", method: "POST", body: undefined },
    { path: "/api/payments/pay-9/confirm", token: "tok", method: "POST", body: { amount: 185000, bankReference: "FT12345" } },
  ]);
});

test("treats a session without orders as an empty invoice but keeps other errors (BR2-22)", async () => {
  const failing = (errorCode) => async () => ({ ok: false, json: async () => ({ message: errorCode, errorCode }) });
  const empty = await loadModule(failing("NO_ACTIVE_BILL"));
  const view = await empty.tableSessionPaymentService.invoice("tok", "sess-1");
  assert.equal(view.invoice, null);
  assert.equal(view.payment, null);
  assert.equal(empty.buildTableOrderSummary([], "table-1", view).activeItemCount, 0);
  const broken = await loadModule(failing("SESSION_NOT_FOUND"));
  await assert.rejects(broken.tableSessionPaymentService.invoice("tok", "sess-1"), /SESSION_NOT_FOUND/);
});
