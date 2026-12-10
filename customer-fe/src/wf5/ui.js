import { createElement as h, useState } from "react";

export { h };
export const money = new Intl.NumberFormat("vi-VN", {
  style: "currency", currency: "VND",
}).format;

const configured = (import.meta.env.VITE_APP_API || "http://localhost:3800").replace(/\/$/, "");
const server = import.meta.env.VITE_WF5_DEV_PROXY === "true" ? "" : configured.replace(/\/api$/, "");

export async function api(path, token, method = "GET", body) {
  const headers = { Accept: "application/json" };
  if (token) headers.Authorization = "Bearer " + token;
  if (body !== undefined) headers["Content-Type"] = "application/json";
  const url = new URL(server + path, window.location.origin);
  let result;
  try {
    result = await fetch(url, {
      method, headers, body: body === undefined ? undefined : JSON.stringify(body),
    });
  } catch {
    throw new Error("Không kết nối được API tại " + url.origin + ".");
  }
  const payload = await result.json();
  if (!result.ok || payload.success === false) throw new Error(payload.message || "Yêu cầu thất bại.");
  return payload.data ?? payload;
}

async function runAction(setState, action, ...args) {
  setState({ busy: true, error: "" });
  try {
    await action(...args);
    setState({ busy: false, error: "" });
  } catch (error) {
    setState({ busy: false, error: error.message });
  }
}

export function useAction() {
  const [state, setState] = useState({ busy: false, error: "" });
  return { ...state, run: runAction.bind(null, setState) };
}

export function Field({ label, ...attributes }) {
  const input = h("input", attributes);
  return h("label", null, label, input);
}

function readSelection(onChange, event) {
  onChange(event.target.value);
}

function renderOption(option) {
  return h("option", { key: option.id, value: option.id }, option.name);
}

export function Select({ label, value, onChange, options, empty, disabled }) {
  const items = options.map(renderOption);
  if (empty) items.unshift(renderOption({ id: "", name: empty }));
  const select = h("select", { value, disabled, onChange: readSelection.bind(null, onChange) }, items);
  return h("label", null, label, select);
}

export function Button({ children, onClick, disabled, type = "button" }) {
  return h("button", { onClick, disabled, type }, children);
}

export function ErrorMessage({ message }) {
  return message && h("p", { role: "alert" }, message);
}

function renderHeading(column) {
  return h("th", { key: column, scope: "col" }, column);
}

function renderCell(value, index) {
  return h("td", { key: index }, value);
}

function renderRow({ id, values }) {
  return h("tr", { key: id }, values.map(renderCell));
}

export function DataTable({ columns, rows }) {
  const headings = h("tr", null, columns.map(renderHeading));
  const head = h("thead", null, headings);
  const body = h("tbody", null, rows.map(renderRow));
  return h("table", null, head, body);
}

export function formValues(event) {
  event.preventDefault();
  return Object.fromEntries(new FormData(event.currentTarget));
}
