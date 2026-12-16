import { createElement as h, useState } from "react";
import { authenticatedRequest } from "@/shared/auth";

export { h };
export const money = new Intl.NumberFormat("vi-VN", {
  style: "currency", currency: "VND",
}).format;

async function responseBody(response) {
  try {
    return await response.json();
  } catch {
    return null;
  }
}

export async function api(path, token, method = "GET", body, signal) {
  const response = await authenticatedRequest(path, token, {
    method,
    body: body === undefined ? undefined : JSON.stringify(body),
    signal: signal ? AbortSignal.any([signal, AbortSignal.timeout(15_000)]) : AbortSignal.timeout(15_000),
  });
  const payload = await responseBody(response);
  if (!response.ok) {
    const error = new Error(payload?.message || "Không thể xử lý yêu cầu thanh toán.");
    error.code = payload?.errorCode;
    throw error;
  }
  return payload?.data;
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
  return h("button", { className: "button", onClick, disabled, type }, children);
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
