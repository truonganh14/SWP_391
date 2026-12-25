import { useEffect, useState } from "react";
import { api, Button, ErrorMessage, h, Select, useAction } from "./ui";
import { StaffCheckout } from "./staff";
import { Revenue } from "./revenue";
import { DefaultBankSettings } from "./bank";
import "./payment.css";

const branchLabels = { checkout: "Chọn chi nhánh", revenue: "Toàn chuỗi" };

// Tải danh sách chi nhánh từ context thanh toán và tự chọn chi nhánh đầu tiên nếu không phải owner
async function loadBranches(token, owner, setBranches, setBranch) {
  const { branches } = await api("/api/payments/context", token);
  setBranches(branches);
  if (!owner) setBranch(branches[0]?.id || "");
}

// Kích hoạt tải danh sách chi nhánh thông qua hàm run quản lý trạng thái
function startLoading(run, token, owner, setBranches, setBranch) {
  void run(loadBranches, token, owner, setBranches, setBranch);
}

// Hiển thị thanh tab điều hướng giữa các màn hình cấu hình thanh toán và thu tiền
function PaymentNavigation({ view, setView, owner, canReport }) {
  const checkout = h(Button, { onClick: setView.bind(null, "checkout"), disabled: view === "checkout" }, "Thu tiền");
  const report = h(Button, { onClick: setView.bind(null, "revenue"), disabled: view === "revenue" }, "Doanh thu");
  const bank = h(Button, { onClick: setView.bind(null, "bank"), disabled: view === "bank" }, "Ngân hàng mặc định");
  const branchBank = h(Button, { onClick: setView.bind(null, "branchBank"), disabled: view === "branchBank" }, "Ngân hàng & Casso chi nhánh");
  return h("nav", { className: "wf5-tabs", "aria-label": "Nghiệp vụ thanh toán" },
    !owner && checkout, canReport && report, owner && bank, owner && branchBank);
}

// Chọn và hiển thị màn hình con tương ứng với tab thanh toán đang mở
function PaymentScreen({ view, token, branch, owner }) {
  if (view === "bank") return h(DefaultBankSettings, { token });
  if (view === "branchBank" && branch) return h(DefaultBankSettings, { key: branch, token, branch });
  if (view === "revenue" && (owner || branch)) return h(Revenue, { key: branch, token, branch });
  if (!owner && branch) return h(StaffCheckout, { key: branch, token, branch });
  if (view === "branchBank") return h("p", null, "Chọn chi nhánh để cấu hình tài khoản nhận tiền và Casso.");
  return h("p", null, "Chọn chi nhánh để xem bàn.");
}

// Trang chính cấu hình thanh toán cho owner và thu tiền cho nhân viên
export default function PaymentsPage({ session }) {
  const owner = session.profile.role === "OWNER";
  const [view, setView] = useState(owner ? "bank" : "checkout");
  const [branches, setBranches] = useState([]);
  const [branch, setBranch] = useState("");
  const { busy, run, error } = useAction();
  const token = session.accessToken;

  useEffect(startLoading.bind(null, run, token, owner, setBranches, setBranch), [token, owner]);

  const navigation = h(PaymentNavigation, { view, setView, owner, canReport: owner || session.profile.role === "MANAGER" });
  const branchSelect = view !== "bank" && h(Select, {
    label: "Chi nhánh", value: branch, onChange: setBranch, options: branches,
    empty: owner ? branchLabels[view] ?? branchLabels.checkout : undefined, disabled: busy,
  });
  const feedback = error && view !== "bank" && h("div", null,
    h(ErrorMessage, { message: error }),
    h(Button, { onClick: startLoading.bind(null, run, token, owner, setBranches, setBranch) }, "Tải lại chi nhánh"));
  const screen = (view === "bank" || (!busy && !error)) && h(PaymentScreen, { view, token, branch, owner });
  const heading = h("header", { className: "wf5-header" },
    h("h1", null, owner ? "Cấu hình thanh toán" : "Thanh toán"), branchSelect);
  const loading = busy && view !== "bank" && h("p", { role: "status" }, "Đang tải chi nhánh…");
  return h("section", { className: "surface wf5-payments" },
    heading, navigation, loading, feedback, screen);
}
