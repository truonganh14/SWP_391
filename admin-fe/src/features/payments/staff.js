import { useEffect, useState } from "react";
import { useOrderEvents } from "@/features/orders/orderService";
import { api, Button, DataTable, ErrorMessage, Field, formValues, h, money, Select, useAction } from "./ui.js";

async function loadTables(path, token, setTables) {
  setTables(await api(path + "/tables", token));
}

function startLoadingTables(run, path, token, setTables) {
  void run(loadTables, path, token, setTables);
}

async function loadSessions(path, token, table, setSessions, setSession) {
  const sessions = await api(path + "/tables/" + table + "/sessions", token);
  setSessions(sessions);
  setSession(sessions[0]?.id || "");
}

function selectTable(run, path, token, setTable, setSessions, setSession, table) {
  setTable(table);
  setSession("");
  setSessions([]);
  if (table) return run(loadSessions, path, token, table, setSessions, setSession);
}

function sessionOption(session) {
  const date = new Date(session.createdAt).toLocaleString("vi-VN");
  const status = session.endedAt ? "Đã đóng" : "Đang mở";
  return { id: session.id, name: date + " · " + status };
}

export function StaffCheckout({ token, branch }) {
  const [tables, setTables] = useState([]);
  const [table, setTable] = useState("");
  const [sessions, setSessions] = useState([]);
  const [session, setSession] = useState("");
  const { run, error, busy } = useAction();
  const path = "/api/payments/branches/" + branch;

  useEffect(startLoadingTables.bind(null, run, path, token, setTables), [path, token]);

  const tableSelect = h(Select, { label: "Bàn", value: table, options: tables, empty: "Chọn bàn",
    disabled: busy, onChange: selectTable.bind(null, run, path, token, setTable, setSessions, setSession) });
  const sessionSelect = table && h(Select, { label: "Phiên", value: session, onChange: setSession,
    empty: "Chọn phiên", options: sessions.map(sessionOption) });
  const checkout = session && h(Checkout, { key: session, token, session });
  const filters = h("div", { className: "wf5-filters" }, tableSelect, sessionSelect);
  return h("section", null, h("h2", null, "Hóa đơn bàn"), filters,
    h(ErrorMessage, { message: error }), checkout);
}

async function loadCheckout(request, setView, setTransfers, setTransfer, selected = "") {
  const [view, transfers] = await Promise.all([request("/invoice"), request("/transfers")]);
  const availableIds = transfers.map(paymentId);
  setView(view);
  setTransfers(transfers);
  setTransfer(availableIds.includes(selected) ? selected : availableIds[0] || "");
}

function paymentId(payment) {
  return payment.id;
}

function startLoadingCheckout(run, load) {
  void run(load);
}

function refreshAfterPayment(session, run, load, event, payment) {
  if (event === "order:paid" && payment.sessionId === session && payment.isSuccess) {
    void run(load);
  }
}

async function cashPayment(request, load, received, expectedTotal) {
  await request("/cash", "POST", { received: Number(received), expectedTotal });
  await load();
}

function submitCash(run, request, load, expectedTotal, event) {
  const { received } = formValues(event);
  return run(cashPayment, request, load, received, expectedTotal);
}

async function confirmTransfer(token, transfer, load, amount, bankReference) {
  await api("/api/payments/" + transfer + "/confirm", token, "POST", { amount: Number(amount), bankReference });
  await load();
}

function submitTransfer(run, token, transfer, load, event) {
  const { amount, bankReference } = formValues(event);
  return run(confirmTransfer, token, transfer, load, amount, bankReference);
}

async function createQr(request, load, setQr) {
  const result = await request("/qr", "POST");
  setQr(result.qrUrl ? result : null);
  await load(result.payment.id);
}

function sessionRequest(path, token, name, method, body) {
  return api(path + name, token, method, body);
}

function Checkout({ token, session }) {
  const [view, setView] = useState(null);
  const [transfers, setTransfers] = useState([]);
  const [transfer, setTransfer] = useState("");
  const [qr, setQr] = useState(null);
  const { run, busy, error } = useAction();
  const request = sessionRequest.bind(null, "/api/payments/sessions/" + session, token);
  const load = loadCheckout.bind(null, request, setView, setTransfers, setTransfer);

  useEffect(startLoadingCheckout.bind(null, run, load), [session, token]);
  useOrderEvents(token, refreshAfterPayment.bind(null, session, run, load));

  const reload = h(Button, { onClick: run.bind(null, load, transfer), disabled: busy }, "Tải hóa đơn và giao dịch");
  const feedback = h(ErrorMessage, { message: error });
  if (!view) return h("div", null, reload, feedback, busy && h("p", null, "Đang tải…"));

  const { payment, invoice } = view;
  const receipt = h(Receipt, { invoice, payment });
  const methods = !payment && invoice?.payable && h(PaymentMethods, {
    busy, invoice, qr, transfers, transfer, setTransfer,
    onQr: run.bind(null, createQr, request, load, setQr),
    onCash: submitCash.bind(null, run, request, load, invoice.total),
    onTransfer: submitTransfer.bind(null, run, token, transfer, load),
  });
  const pending = !payment && invoice && !invoice.payable
    && h("p", null, "Cần hoàn tất các món trước khi thanh toán.");
  return h("div", null, reload, feedback, receipt, pending, methods);
}

function PaymentMethods({ busy, invoice, qr, transfers, transfer, setTransfer, onQr, onCash, onTransfer }) {
  const title = h("h3", null, "Chuyển khoản qua VietQR");
  const instruction = h("p", null, "Sau khi khách chuyển khoản, kiểm tra sao kê rồi xác nhận giao dịch tại đây.");
  const generate = h(Button, { disabled: busy, onClick: onQr }, "Tạo VietQR");
  const transferForm = transfers.length > 0 && h(TransferForm, { busy, transfers, transfer, setTransfer, onTransfer });
  const transferPanel = h("section", { className: "wf5-card" }, title, instruction, generate,
    qr && h(QrCode, { qr }), transferForm);
  return h("div", { className: "wf5-methods" }, transferPanel, h(CashForm, { busy, total: invoice.total, onCash }));
}

function QrCode({ qr }) {
  const image = h("img", { src: qr.qrUrl, width: 220, alt: "Mã VietQR thanh toán" });
  const caption = h("figcaption", null, money(qr.payment.amount) + " · " + qr.payment.onlineBankingDescription);
  return h("figure", null, image, caption);
}

function transferOption(payment) {
  const status = payment.lastFailure ? " · Cần đối soát" : "";
  const name = payment.onlineBankingDescription + " · " + money(payment.amount) + status;
  return { id: payment.id, name };
}

function TransferForm({ busy, transfers, transfer, setTransfer, onTransfer }) {
  const select = h(Select, { label: "Yêu cầu chuyển khoản", value: transfer,
    onChange: setTransfer, options: transfers.map(transferOption) });
  const amount = h(Field, { key: transfer, label: "Số tiền thực nhận", name: "amount", type: "number",
    min: 1, step: 1, required: true });
  const reference = h(Field, { label: "Mã giao dịch ngân hàng", name: "bankReference", maxLength: 120, required: true });
  const submit = h(Button, { type: "submit", disabled: busy || !transfer }, "Xác nhận đã nhận tiền");
  return h("form", { onSubmit: onTransfer }, select, amount, reference, submit);
}

function CashForm({ busy, total, onCash }) {
  const amount = h(Field, { label: "Tiền khách đưa (VND)", type: "number", name: "received",
    min: total, step: 1, required: true });
  const submit = h(Button, { type: "submit", disabled: busy }, "Xác nhận tiền mặt");
  const form = h("form", { onSubmit: onCash }, amount, submit);
  return h("section", { className: "wf5-card" }, h("h3", null, "Tiền mặt"), form);
}

function invoiceRow(line) {
  return { id: line.orderItemId, values: [line.name, line.quantity, money(line.total)] };
}

function Receipt({ invoice, payment }) {
  const change = payment?.method === "cash" ? " · Tiền thừa " + money(payment.change ?? 0) : "";
  const status = payment && h("p", { role: "status" }, "Đã thanh toán " + money(payment.amount) + change);
  if (!invoice) return h("div", null, h("p", null, "Giao dịch cũ không có dữ liệu chi tiết hóa đơn."), status);
  const print = h(Button, { onClick: printReceipt }, "In hóa đơn 80 mm");
  return h("div", null, h(InvoiceDetails, { invoice, payment }), status, print);
}

function InvoiceDetails({ invoice, payment }) {
  const title = h("h3", null, payment ? "Hóa đơn đã thanh toán" : "Hóa đơn tạm tính");
  const table = h("p", null, "Bàn " + (invoice.tableName || invoice.tableId));
  const info = payment && h("p", null, payment.id + " · " + new Date(payment.paidAt).toLocaleString("vi-VN"));
  const items = h(DataTable, { columns: ["Món", "SL", "Thành tiền"], rows: invoice.lines.map(invoiceRow) });
  const subtotal = h("p", null, "Tiền món " + money(invoice.subtotal) + " · Thuế " + money(invoice.tax));
  const total = h("p", null, h("strong", null, "Tổng " + money(invoice.total)));
  return h("article", { id: "payment-receipt" }, title, table, info, items, subtotal, total);
}

function clearPrintStyle() {
  document.body.classList.remove("payment-print");
}

function printReceipt() {
  document.body.classList.add("payment-print");
  window.addEventListener("afterprint", clearPrintStyle, { once: true });
  window.print();
}
