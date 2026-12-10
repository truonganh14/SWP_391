import { useEffect, useState } from "react";
import { api, Button, ErrorMessage, Field, formValues, h, useAction } from "./ui.js";

async function loadConfig(path, token, setConfig) {
  setConfig(await api(path, token));
}

async function changeConfig(path, token, setConfig, setVersion, method, fields) {
  setConfig(await api(path, token, method, fields));
  setVersion(increment);
}

function saveConfig(run, path, token, setConfig, setVersion, event) {
  return run(changeConfig, path, token, setConfig, setVersion, "PUT", formValues(event));
}

function BankForm({ account, busy, onSave }) {
  const bin = h(Field, { label: "BIN hoặc mã ngân hàng", name: "bankPin", required: true,
    pattern: "[A-Za-z0-9]{2,20}", defaultValue: account?.bankPin });
  const bankName = h(Field, { label: "Ngân hàng", name: "bankName", required: true,
    maxLength: 100, defaultValue: account?.bankName });
  const accountName = h(Field, { label: "Tên chủ tài khoản", name: "accountName", required: true,
    maxLength: 100, defaultValue: account?.accountName });
  const accountNumber = h(Field, { label: "Số tài khoản", name: "accountNumber", required: true,
    pattern: "[0-9]{3,19}", inputMode: "numeric", defaultValue: account?.accountNumber });
  const token = h(Field, { label: "Khóa ký Casso", name: "cassoToken", type: "password",
    maxLength: 512, autoComplete: "new-password" });
  const hint = h("p", null, "Để trống khóa Casso để giữ khóa hiện tại khi giữ nguyên tài khoản.");
  const submit = h(Button, { type: "submit", disabled: busy }, "Lưu tài khoản");
  return h("form", { onSubmit: onSave }, bin, bankName, accountName, accountNumber, token, hint, submit);
}

function bankSummary(config) {
  if (!config.effective) return "Chưa có tài khoản nhận tiền.";
  const { bankName, accountNumber } = config.effective;
  const tokenStatus = config.hasCassoToken ? " · Đã lưu khóa Casso" : "";
  return "Tài khoản đang dùng: " + bankName + " · " + accountNumber + tokenStatus;
}

function BankDetails({ branch, config, busy, onSave, onReset }) {
  const summary = h("p", null, bankSummary(config));
  const form = h(BankForm, { account: config.configured, busy, onSave });
  const reset = branch && config.configured
    && h(Button, { disabled: busy, onClick: onReset }, "Dùng tài khoản mặc định");
  return h("div", null, summary, form, reset);
}

function loadBankSettings(run, path, token, setConfig) {
  void run(loadConfig, path, token, setConfig);
}

export function BankSettings({ token, branch }) {
  const [config, setConfig] = useState(null);
  const [version, setVersion] = useState(0);
  const { busy, error, run } = useAction();
  const path = branch ? "/api/payments/branches/" + branch + "/bank" : "/api/payments/bank";

  useEffect(loadBankSettings.bind(null, run, path, token, setConfig), [path, token]);
  const save = saveConfig.bind(null, run, path, token, setConfig, setVersion);
  const reset = run.bind(null, changeConfig, path, token, setConfig, setVersion, "DELETE", undefined);
  const title = h("h2", null, branch ? "Ngân hàng riêng của chi nhánh" : "Ngân hàng mặc định");
  const details = config && h(BankDetails, { key: version, branch, config, busy, onSave: save, onReset: reset });
  return h("section", null, title, h(ErrorMessage, { message: error }), details);
}

function increment(value) {
  return value + 1;
}
