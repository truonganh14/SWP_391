import { createElement as h, useState } from "react";
import { authenticatedRequest } from "@/shared/auth";

export { h };
export const money = new Intl.NumberFormat("vi-VN", {
  style: "currency", currency: "VND",
}).format;

// Đọc nội dung JSON từ phản hồi HTTP hoặc trả về null nếu lỗi
async function responseBody(response) {
  try {
    return await response.json();
  } catch {
    return null;
  }
}

// Gọi API có xác thực và giới hạn thời gian chờ cho module thanh toán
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

// Thực thi một tác vụ bất đồng bộ và cập nhật trạng thái đang xử lý cùng thông báo lỗi
async function runAction(setState, action, ...args) {
  setState({ busy: true, error: "" });
  try {
    await action(...args);
    setState({ busy: false, error: "" });
  } catch (error) {
    setState({ busy: false, error: error.message });
  }
}

// Hook quản lý trạng thái busy và error khi thực hiện thao tác thanh toán
export function useAction() {
  const [state, setState] = useState({ busy: false, error: "" });
  return { ...state, run: runAction.bind(null, setState) };
}

// Component ô nhập liệu có nhãn đi kèm cho biểu mẫu thanh toán
export function Field({ label, ...attributes }) {
  const input = h("input", attributes);
  return h("label", null, label, input);
}

// Đọc giá trị được chọn từ sự kiện đổi giá trị của thẻ select
function readSelection(onChange, event) {
  onChange(event.target.value);
}

// Tạo thẻ option cho danh sách lựa chọn
function renderOption(option) {
  return h("option", { key: option.id, value: option.id }, option.name);
}

// Component danh sách chọn có nhãn và lựa chọn rỗng mặc định
export function Select({ label, value, onChange, options, empty, disabled }) {
  const items = options.map(renderOption);
  if (empty) items.unshift(renderOption({ id: "", name: empty }));
  const select = h("select", { value, disabled, onChange: readSelection.bind(null, onChange) }, items);
  return h("label", null, label, select);
}

// Component nút bấm dùng chung trong giao diện thanh toán
export function Button({ children, onClick, disabled, type = "button" }) {
  return h("button", { className: "button", onClick, disabled, type }, children);
}

// Component hiển thị thông báo lỗi khi có nội dung lỗi
export function ErrorMessage({ message }) {
  return message && h("p", { role: "alert" }, message);
}

// Tạo ô tiêu đề cột cho bảng dữ liệu thanh toán
function renderHeading(column) {
  return h("th", { key: column, scope: "col" }, column);
}

// Tạo một ô dữ liệu trong dòng của bảng
function renderCell(value, index) {
  return h("td", { key: index }, value);
}

// Tạo một dòng dữ liệu trong bảng
function renderRow({ id, values }) {
  return h("tr", { key: id }, values.map(renderCell));
}

// Component bảng dữ liệu dùng chung cho cấu hình và báo cáo thanh toán
export function DataTable({ columns, rows }) {
  const headings = h("tr", null, columns.map(renderHeading));
  const head = h("thead", null, headings);
  const body = h("tbody", null, rows.map(renderRow));
  return h("table", null, head, body);
}

// Chặn gửi form mặc định và trích xuất dữ liệu form thành object
export function formValues(event) {
  event.preventDefault();
  return Object.fromEntries(new FormData(event.currentTarget));
}
