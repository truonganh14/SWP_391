import { useEffect, useState } from "react";
import { createRoot } from "react-dom/client";
import { api, Button, formValues, h, Select, useAction } from "./ui.js";
import { StaffCheckout } from "./staff.js";
import { BankSettings } from "./bank.js";
import { Revenue } from "./revenue.js";

async function signIn(credentials, setAuth, setBranch) {
  const { accessToken } = await api("/auth/login", null, "POST", credentials);
  const context = await api("/api/payments/context", accessToken);
  const defaultBranch = context.role === "OWNER" ? "" : context.branches[0]?.id || "";
  setBranch(defaultBranch);
  setAuth({ accessToken, ...context });
}

function submitLogin(run, setAuth, setBranch, event) {
  return run(signIn, formValues(event), setAuth, setBranch);
}

function bindLoginForm(run, setAuth, setBranch) {
  const form = document.getElementById("payment-login-form");
  const submit = submitLogin.bind(null, run, setAuth, setBranch);
  form.addEventListener("submit", submit);
  return form.removeEventListener.bind(form, "submit", submit);
}

function updateLoginForm(auth, busy, error) {
  const panel = document.getElementById("payment-login");
  const message = document.getElementById("payment-login-error");
  const button = panel.querySelector('button[type="submit"]');
  panel.hidden = Boolean(auth);
  button.disabled = busy;
  message.hidden = !error;
  message.textContent = error;
  if (auth) document.getElementById("payment-login-form").reset();
}

function signOut(setAuth, setView) {
  setAuth(null);
  setView("checkout");
}

function Navigation({ view, canManage, setView, onSignOut }) {
  const checkout = h(Button, { onClick: setView.bind(null, "checkout"), disabled: view === "checkout" }, "Thanh toán");
  const bank = h(Button, { onClick: setView.bind(null, "bank"), disabled: view === "bank" }, "Ngân hàng");
  const revenue = h(Button, { onClick: setView.bind(null, "revenue"), disabled: view === "revenue" }, "Doanh thu");
  const logout = h(Button, { onClick: onSignOut }, "Đăng xuất");
  return h("nav", { "aria-label": "Nghiệp vụ thanh toán" }, checkout, canManage && bank, canManage && revenue, logout);
}

const branchLabels = {
  checkout: "Chọn chi nhánh",
  bank: "Tài khoản mặc định",
  revenue: "Toàn chuỗi",
};

function PaymentScreen({ view, token, branch }) {
  const props = { token, branch, key: branch };
  if (view === "bank") return h(BankSettings, props);
  if (view === "revenue") return h(Revenue, props);
  if (branch) return h(StaffCheckout, props);
  return h("p", null, "Chọn chi nhánh để xem bàn.");
}

function App() {
  const [auth, setAuth] = useState(null);
  const [view, setView] = useState("checkout");
  const [branch, setBranch] = useState("");
  const { run, busy, error } = useAction();

  useEffect(bindLoginForm.bind(null, run, setAuth, setBranch), []);
  useEffect(updateLoginForm.bind(null, auth, busy, error), [auth, busy, error]);
  if (!auth) return null;

  const owner = auth.role === "OWNER";
  const navigation = h(Navigation, {
    view, canManage: owner || auth.role === "MANAGER", setView, onSignOut: signOut.bind(null, setAuth, setView),
  });
  const branchSelect = h(Select, {
    label: "Chi nhánh", value: branch, onChange: setBranch,
    options: auth.branches, empty: owner ? branchLabels[view] : undefined,
  });
  return h("div", null, navigation, branchSelect, h(PaymentScreen, { view, token: auth.accessToken, branch }));
}

createRoot(document.getElementById("payment-app")).render(h(App));
