import { useEffect, useState } from "react";
import { api, Button, ErrorMessage, Field, formValues, h, useAction } from "./ui.js";

const bankPath = "/api/restaurants/bank-account";

async function loadBank(token, setAccount) {
  const account = await api(bankPath, token);
  setAccount({ account });
}

function startLoading(run, token, setAccount) {
  void run(loadBank, token, setAccount);
}

async function saveAccount(token, fields, setAccount, form) {
  if (!fields.bankPin) delete fields.bankPin;
  if (!fields.cassoSecretToken) delete fields.cassoSecretToken;
  const account = await api(bankPath, token, "PUT", fields);
  form.reset();
  setAccount({ account, saved: true });
}

function submitAccount(run, token, setAccount, event) {
  const fields = formValues(event);
  return run(saveAccount, token, fields, setAccount, event.currentTarget);
}

function BankForm({ account, busy, onSave }) {
  const bin = h(Field, { label: "Mã BIN ngân hàng", name: "bankPin", pattern: "[0-9]{6}", defaultValue: account?.bankPin });
  const bank = h(Field, { label: "Ngân hàng", name: "bankName", required: true, maxLength: 120, defaultValue: account?.bankName });
  const name = h(Field, { label: "Chủ tài khoản", name: "accountName", required: true, minLength: 2, maxLength: 120,
    defaultValue: account?.accountName });
  const number = h(Field, { label: "Số tài khoản", name: "accountNumber", required: true,
    pattern: "[0-9]{6,20}", inputMode: "numeric" });
  const secret = h(Field, { label: "Khóa ký Casso (tùy chọn)", name: "cassoSecretToken", type: "password",
    maxLength: 4096, autoComplete: "new-password" });
  const submit = h(Button, { type: "submit", disabled: busy }, "Lưu tài khoản");
  return h("form", { onSubmit: onSave }, bin, bank, name, number, secret, submit);
}

export function DefaultBankSettings({ token }) {
  const [data, setAccount] = useState(null);
  const { busy, error, run } = useAction();
  useEffect(startLoading.bind(null, run, token, setAccount), [token]);

  const account = data?.account;
  const summary = account
    ? [account.bankName, account.maskedAccountNumber].filter(Boolean).join(" · ")
    : "Chưa có tài khoản mặc định.";
  const form = data && h(BankForm, { account, busy, onSave: submitAccount.bind(null, run, token, setAccount) });
  return h("section", { className: "wf5-card" }, h("h2", null, "Tài khoản mặc định"), h("p", null, summary),
    h("p", null, "Để trống khóa ký Casso nếu muốn giữ khóa hiện tại."),
    data?.saved && h("p", { role: "status" }, "Đã lưu tài khoản."),
    h(ErrorMessage, { message: error }), form);
}
