import { useState } from "react";
import { api, Button, DataTable, ErrorMessage, Field, formValues, h, money, useAction } from "./ui.js";

const date = new Intl.DateTimeFormat("sv-SE", { timeZone: "Asia/Ho_Chi_Minh" });
const amountHeaders = ["Giao dịch", "Doanh thu", "Tiền mặt", "Chuyển khoản"];

function amounts(totals) {
  return [totals.payments, money(totals.revenue), money(totals.cash), money(totals.online)];
}

async function loadReport(token, query, setData) {
  setData(await api("/api/payments/reports?" + query, token));
}

function submitReport(run, token, branch, setData, event) {
  const query = new URLSearchParams(formValues(event));
  if (branch) query.set("branchId", branch);
  return run(loadReport, token, query, setData);
}

function branchRow(row) {
  return { id: row.branchId, values: [row.name, ...amounts(row.totals)] };
}

function compareRevenue(left, right) {
  return right.totals.revenue - left.totals.revenue;
}

function dayRow([id, totals]) {
  return { id, values: [id, ...amounts(totals)] };
}

function productRow(product, index) {
  return { id: index, values: [product.name, product.quantity, money(product.revenue)] };
}

function ReportTable({ title, columns, rows }) {
  const table = h(DataTable, { columns, rows });
  return h("section", { className: "wf5-card" }, h("h3", null, title), table);
}

function ReportResults({ data }) {
  const total = h("p", null, "Tổng doanh thu " + money(data.totals.revenue) + " · " + data.totals.payments + " giao dịch");
  const branches = h(ReportTable, { title: "Doanh thu theo chi nhánh",
    columns: ["Chi nhánh", ...amountHeaders], rows: [...data.branches].sort(compareRevenue).map(branchRow) });
  const days = h(ReportTable, { title: "Doanh thu theo ngày",
    columns: ["Ngày", ...amountHeaders], rows: Object.entries(data.daily).map(dayRow) });
  const products = h(ReportTable, { title: "Món bán chạy", columns: ["Món", "Số lượng", "Doanh thu"],
    rows: data.topProducts.map(productRow) });
  return h("div", null, total, branches, days, products);
}

export function Revenue({ token, branch }) {
  const [data, setData] = useState(null);
  const { busy, error, run } = useAction();
  const today = date.format(new Date());
  const from = h(Field, { label: "Từ ngày", name: "from", type: "date", required: true, defaultValue: today.slice(0, 8) + "01" });
  const to = h(Field, { label: "Đến ngày", name: "to", type: "date", required: true, defaultValue: today });
  const submit = h(Button, { type: "submit", disabled: busy }, "Xem báo cáo");
  const form = h("form", { onSubmit: submitReport.bind(null, run, token, branch, setData) }, from, to, submit);
  return h("section", null, h("h2", null, "Báo cáo doanh thu"), form,
    h(ErrorMessage, { message: error }), data && h(ReportResults, { data }));
}
