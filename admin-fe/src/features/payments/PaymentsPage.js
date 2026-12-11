import { useEffect, useState } from "react";
import { api, Button, ErrorMessage, h, Select, useAction } from "../api/ui";
import { StaffCheckout } from "../api/staff";
import { Revenue } from "../api/revenue";
import { DefaultBankSettings } from "../api/bank";
import "../payment.css";

const branchLabels = { checkout: "Chọn chi nhánh", revenue: "Toàn chuỗi" };

async function loadBranches(token, owner, setBranches, setBranch) {
  const { branches } = await api("/api/payments/context", token);
  setBranches(branches);
  if (!owner) setBranch(branches[0]?.id || "");
}

function startLoading(run, token, owner, setBranches, setBranch) {
  void run(loadBranches, token, owner, setBranches, setBranch);
}

function PaymentNavigation({ view, setView, owner, canReport }) {
  const checkout = h(Button, { onClick: setView.bind(null, "checkout"), disabled: view === "checkout" }, "Thu tiền");
  const report = h(Button, { onClick: setView.bind(null, "revenue"), disabled: view === "revenue" }, "Doanh thu");
  const bank = h(Button, { onClick: setView.bind(null, "bank"), disabled: view === "bank" }, "Ngân hàng mặc định");
  return h("nav", { className: "wf5-tabs", "aria-label": "Nghiệp vụ thanh toán" }, checkout, canReport && report, owner && bank);
}

function PaymentScreen({ view, token, branch, owner }) {
  if (view === "bank") return h(DefaultBankSettings, { token });
  if (view === "revenue" && (owner || branch)) return h(Revenue, { key: branch, token, branch });
  if (branch) return h(StaffCheckout, { key: branch, token, branch });
  return h("p", null, "Chọn chi nhánh để xem bàn.");
}

export default function PaymentsPage({ session }) {
  const [view, setView] = useState("checkout");
  const [branches, setBranches] = useState([]);
  const [branch, setBranch] = useState("");
  const { busy, run, error } = useAction();
  const token = session.accessToken;
  const owner = session.profile.role === "OWNER";

  useEffect(startLoading.bind(null, run, token, owner, setBranches, setBranch), [token, owner]);

  const navigation = h(PaymentNavigation, { view, setView, owner, canReport: owner || session.profile.role === "MANAGER" });
  const branchSelect = view !== "bank" && h(Select, {
    label: "Chi nhánh", value: branch, onChange: setBranch, options: branches,
    empty: owner ? branchLabels[view] : undefined, disabled: busy,
  });
  const feedback = h(ErrorMessage, { message: error });
  const screen = !busy && !error && h(PaymentScreen, { view, token, branch, owner });
  const heading = h("header", { className: "wf5-header" }, h("h1", null, "Thanh toán"), branchSelect);
  const loading = busy && h("p", { role: "status" }, "Đang tải chi nhánh…");
  return h("section", { className: "surface wf5-payments" },
    heading, navigation, loading, feedback, screen);
}
