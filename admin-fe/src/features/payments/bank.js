import { useEffect, useState } from "react";
import { branchBankAccountService } from "@/features/branches/branchDetail";
import { api, Button, ErrorMessage, Field, formValues, h, useAction } from "./ui";

const bankPath = "/api/restaurants/bank-account";

async function loadBank(token, branch, setAccount) {
  const config = branch && await branchBankAccountService.get(token, AbortSignal.timeout(15000), branch);
  const account = config ? config.customAccount : await api(bankPath, token);
  setAccount({ account, config });
}

function startLoading(run, token, branch, setAccount) {
  void run(loadBank, token, branch, setAccount);
}

async function saveAccount(token, branch, fields, setAccount, form) {
  if (!fields.bankPin) delete fields.bankPin;
  if (!fields.cassoSecretToken) delete fields.cassoSecretToken;
  const config = branch && await branchBankAccountService.update(token, AbortSignal.timeout(15000), branch, fields);
  const account = config ? config.customAccount : await api(bankPath, token, "PUT", fields);
  form.reset();
  setAccount({ account, config, saved: true });
}

function submitAccount(run, token, branch, setAccount, event) {
  const fields = formValues(event);
  return run(saveAccount, token, branch, fields, setAccount, event.currentTarget);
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

export function DefaultBankSettings({ token, branch }) {
  const [data, setAccount] = useState(null);
  const { busy, error, run } = useAction();
  useEffect(startLoading.bind(null, run, token, branch, setAccount), [token, branch]);

  const account = data?.account;
  const effective = data?.config ? data.config.effectiveAccount : account;
  const source = data?.config?.usingDefaultBankAccount ? "Dùng tài khoản mặc định · " : "";
  const summary = effective
    ? source + [effective.bankName, effective.maskedAccountNumber].filter(Boolean).join(" · ")
    : "Chưa có tài khoản nhận tiền.";
  const form = data && h(BankForm, { account, busy, onSave: submitAccount.bind(null, run, token, branch, setAccount) });
  return h("section", { className: "wf5-card" },
    h("h2", null, branch ? "Tài khoản và Casso chi nhánh" : "Tài khoản mặc định"),
    data && h("p", null, summary),
    data && h("p", null, effective?.cassoConfigured ? "Đã cấu hình Casso." : "Chưa cấu hình Casso."),
    h("p", null, "Nhập đầy đủ số tài khoản khi lưu. Để trống khóa ký Casso để giữ khóa hiện tại."),
    busy && !data && h("p", { role: "status" }, "Đang tải tài khoản…"),
    error && !data && h(Button, { onClick: startLoading.bind(null, run, token, branch, setAccount) }, "Thử lại"),
    data?.saved && h("p", { role: "status" }, "Đã lưu tài khoản."),
    h(ErrorMessage, { message: error }), form);
}
