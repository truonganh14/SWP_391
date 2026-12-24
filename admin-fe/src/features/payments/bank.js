import { useEffect, useState } from "react";
import { Landmark, ShieldCheck } from "lucide-react";
import { branchBankAccountService } from "@/features/branches/branchDetail";
import { api, Button, ErrorMessage, Field, formValues, h, Select, useAction } from "./ui";

const bankPath = "/api/restaurants/bank-account";
const bankCatalogUrl = "https://api.vietqr.io/v3/banks";

// Chuẩn hóa tên ngân hàng về chữ thường không dấu để so khớp
function bankNameKey(name) {
  return (name ?? "").normalize("NFD").replace(/\p{M}/gu, "").trim().toLowerCase();
}

// Kiểm tra ngân hàng có hỗ trợ chuyển khoản VietQR hợp lệ không
function supportsVietQr(bank) {
  return bank.transferSupported === true && /^[0-9]{6}$/.test(bank.bin)
    && bank.code && bank.shortName && /\b(ngan hang|bank|banking)\b/.test(bankNameKey(bank.name));
}

// Tải danh sách ngân hàng hỗ trợ VietQR từ API VietQR
async function loadCatalog(setBanks) {
  const response = await fetch(bankCatalogUrl, { signal: AbortSignal.timeout(8000) }).catch(() => null);
  const result = response?.ok && await response.json().catch(() => null);
  const banks = result?.code === "00" && Array.isArray(result.data) && result.data.filter(supportsVietQr);
  if (!banks?.length) throw new Error("Không thể tải danh sách ngân hàng VietQR. Vui lòng thử lại.");
  setBanks(banks);
}

// Khởi chạy việc tải danh sách ngân hàng VietQR
function startCatalog(run, setBanks) {
  void run(loadCatalog, setBanks);
}

// Tìm mã ngân hàng trong danh mục VietQR khớp với tài khoản đã lưu
function findSavedBank(account, banks) {
  if (account?.bankPin) return banks.find(bank => bank.bin === account.bankPin)?.code ?? "";
  const name = bankNameKey(account?.bankName);
  return banks.find(bank => [bank.name, bank.shortName].some(label => bankNameKey(label) === name))?.code ?? "";
}

// Chuyển đổi thông tin ngân hàng thành lựa chọn cho ô Select
function bankOption(bank) {
  return { id: bank.code, name: bank.shortName + " — " + bank.name };
}

// Tải cấu hình tài khoản ngân hàng mặc định của nhà hàng hoặc riêng của chi nhánh
async function loadBank(token, branch, setAccount) {
  const config = branch && await branchBankAccountService.get(token, AbortSignal.timeout(15000), branch);
  const account = config ? config.customAccount : await api(bankPath, token);
  setAccount({ account, config });
}

// Khởi chạy việc tải thông tin tài khoản ngân hàng đã cấu hình
function startLoading(run, token, branch, setAccount) {
  void run(loadBank, token, branch, setAccount);
}

// Gửi yêu cầu lưu cấu hình tài khoản ngân hàng và mã hóa token Casso nếu có
async function saveAccount(token, branch, fields, setAccount, form, onSaved) {
  if (!fields.cassoSecretToken?.trim()) delete fields.cassoSecretToken;
  const config = branch && await branchBankAccountService.update(token, AbortSignal.timeout(15000), branch, fields);
  const account = config ? config.customAccount : await api(bankPath, token, "PUT", fields);
  form.reset();
  onSaved(fields.accountName);
  setAccount({ account, config, saved: true });
}

// Thu thập dữ liệu form tài khoản ngân hàng và gọi lưu cấu hình
function submitAccount(run, token, branch, setAccount, bank, onSaved, event) {
  const fields = formValues(event);
  if (!bank) return;
  fields.accountName = fields.accountName.trim();
  fields.bankName = bank.shortName;
  fields.bankPin = bank.bin;
  return run(saveAccount, token, branch, fields, setAccount, event.currentTarget, onSaved);
}

// Gọi API tra cứu tên chủ tài khoản từ mã BIN và số tài khoản
async function lookupName(token, bankPin, accountNumber, setName, setMessage, signal) {
  setMessage("Đang tra cứu tên chủ tài khoản…");
  try {
    const result = await api(bankPath + "/lookup", token, "POST", { bankPin, accountNumber }, signal);
    if (signal.aborted) return;
    setName(result.accountName);
    setMessage("Đã tra cứu tên chủ tài khoản.");
  } catch (error) {
    if (signal.aborted) return;
    setMessage(error.code === "NOT_FOUND"
      ? "Chưa tra cứu được tên. Bạn có thể nhập tên chủ tài khoản thủ công."
      : error.message || "Chưa tra cứu được tên. Bạn có thể nhập thủ công.");
  }
}

// Hủy bỏ hẹn giờ và yêu cầu tra cứu tên chủ tài khoản đang chờ
function cancelLookup(timer, controller) {
  clearTimeout(timer);
  controller.abort();
}

// Lên lịch tự động tra cứu tên chủ tài khoản sau khi người dùng ngừng nhập
function scheduleLookup(token, bankPin, number, manual, setName, setMessage) {
  if (manual) return;
  if (number.length === 20) {
    setMessage("Tra cứu hỗ trợ 6–19 chữ số. Với tài khoản 20 chữ số, hãy nhập tên thủ công.");
    return;
  }
  if (!bankPin || !/^[0-9]{6,19}$/.test(number)) return;
  const controller = new AbortController();
  const timer = setTimeout(lookupName.bind(null, token, bankPin, number, setName, setMessage, controller.signal), 700);
  return cancelLookup.bind(null, timer, controller);
}

// Đặt lại tên chủ tài khoản và trạng thái tra cứu về mặc định
function resetLookup(setName, setManual, setMessage) {
  setName("");
  setManual(false);
  setMessage("");
}

// Cập nhật ngân hàng được chọn và xóa kết quả tra cứu cũ
function changeBank(setCode, reset, code) {
  setCode(code);
  reset();
}

// Cập nhật số tài khoản đang nhập và đặt lại trạng thái tra cứu
function changeNumber(setNumber, reset, event) {
  setNumber(event.target.value);
  reset();
}

// Ghi nhận tên chủ tài khoản do người dùng nhập thủ công
function editName(setName, setManual, setMessage, event) {
  setName(event.target.value);
  setManual(true);
  setMessage("");
}

// Xóa số tài khoản trên form sau khi lưu thành công để giữ bảo mật
function clearSavedNumber(setNumber, setName, setMessage, name) {
  setNumber("");
  setName(name);
  setMessage("");
}

// Hiển thị biểu mẫu nhập tài khoản ngân hàng và khóa ký Casso
function BankForm({ token, account, banks, busy, onSave, onEdit }) {
  const [code, setCode] = useState(findSavedBank(account, banks));
  const [accountNumber, setNumber] = useState("");
  const [accountName, setName] = useState(account?.accountName ?? "");
  const [manual, setManual] = useState(false);
  const [lookupMessage, setLookupMessage] = useState("");
  const selected = banks.find(bank => bank.code === code);
  const bankPin = selected?.bin;
  useEffect(scheduleLookup.bind(null, token, bankPin, accountNumber, manual, setName, setLookupMessage),
    [token, bankPin, accountNumber, manual]);

  const reset = resetLookup.bind(null, setName, setManual, setLookupMessage);
  const bank = h(Select, { label: "Ngân hàng", value: code, onChange: changeBank.bind(null, setCode, reset), options: banks.map(bankOption),
    empty: "Chọn ngân hàng hỗ trợ VietQR", disabled: busy });
  const bin = h(Field, { label: "Mã BIN ngân hàng", value: bankPin ?? "", readOnly: true });
  const name = h(Field, { label: "Tên chủ tài khoản", name: "accountName", required: true, minLength: 2, maxLength: 120,
    value: accountName, onChange: editName.bind(null, setName, setManual, setLookupMessage),
    "aria-describedby": "wf5-bank-lookup-status" });
  const number = h(Field, { label: "Số tài khoản", name: "accountNumber", required: true,
    pattern: "[0-9]{6,20}", title: "Nhập từ 6 đến 20 chữ số", inputMode: "numeric", value: accountNumber,
    onChange: changeNumber.bind(null, setNumber, reset) });
  const secret = h(Field, { label: "Khóa ký Casso (tùy chọn)", name: "cassoSecretToken", type: "password",
    maxLength: 4096, autoComplete: "new-password" });
  const onSaved = clearSavedNumber.bind(null, setNumber, setName, setLookupMessage);
  return h("form", { className: "wf5-bank-form", onChange: onEdit, onSubmit: onSave.bind(null, selected, onSaved) },
    h("fieldset", { disabled: busy, className: "wf5-bank-details" }, h("legend", null, "Tài khoản nhận tiền"),
      h("div", { className: "wf5-bank-grid" }, bank, bin, number, name),
      h("p", { id: "wf5-bank-lookup-status", role: "status" }, lookupMessage
        || "Tên chủ tài khoản tự tra cứu khi bạn dừng nhập. Bạn cũng có thể nhập tên thủ công.")),
    h("fieldset", { disabled: busy, className: "wf5-bank-casso" }, h("legend", null, "Xác nhận chuyển khoản qua Casso"),
      secret, h("p", null, "Để trống để giữ khóa hiện tại.")),
    accountName && accountName.trim().length < 2 && h("p", { role: "alert" }, "Tên chủ tài khoản cần ít nhất 2 ký tự sau khi bỏ khoảng trắng hai đầu."),
    accountNumber && !/^[0-9]{6,20}$/.test(accountNumber) && h("p", { role: "alert" }, "Số tài khoản phải gồm 6 đến 20 chữ số."),
    h("div", { className: "wf5-bank-actions" },
      h(Button, { type: "submit", disabled: busy || !selected || accountName.trim().length < 2 || !/^[0-9]{6,20}$/.test(accountNumber) }, busy ? "Đang lưu…" : "Lưu tài khoản")));
}

// Hiển thị tóm tắt tài khoản ngân hàng và trạng thái cấu hình Casso hiện tại
function BankSummary({ account, inherited }) {
  return h("div", { className: "wf5-bank-summary" },
    h("span", { className: "wf5-bank-icon" }, h(Landmark, { size: 22, "aria-hidden": true })),
    h("div", null,
      h("strong", null, inherited ? "Đang dùng tài khoản mặc định" : "Tài khoản đang sử dụng"),
      h("p", null, account
        ? [account.bankName, account.maskedAccountNumber].filter(Boolean).join(" · ")
        : "Chưa có tài khoản nhận tiền.")),
    h("span", { className: "wf5-bank-status", "data-configured": Boolean(account?.cassoConfigured) },
      h(ShieldCheck, { size: 15, "aria-hidden": true }),
      account?.cassoConfigured ? "Đã cấu hình Casso" : "Chưa cấu hình Casso"));
}

// Giao diện thiết lập tài khoản ngân hàng mặc định của nhà hàng hoặc chi nhánh
export function DefaultBankSettings({ token, branch }) {
  const [data, setAccount] = useState(null);
  const [banks, setBanks] = useState(null);
  const { busy, error, run } = useAction();
  const catalog = useAction();
  useEffect(startLoading.bind(null, run, token, branch, setAccount), [token, branch]);
  useEffect(startCatalog.bind(null, catalog.run, setBanks), []);

  const account = data?.account;
  const effective = data?.config ? data.config.effectiveAccount : account;
  const form = data && banks && h(BankForm, { token, account, banks, busy,
    onEdit: data.saved ? () => setAccount({ ...data, saved: false }) : undefined,
    onSave: submitAccount.bind(null, run, token, branch, setAccount) });
  return h("section", { className: "wf5-card wf5-bank-settings" },
    h("h2", null, branch ? "Tài khoản và Casso chi nhánh" : "Tài khoản mặc định"),
    h("p", null, branch ? "Thiết lập tài khoản nhận tiền riêng cho chi nhánh đã chọn."
      : "Dùng cho các chi nhánh chưa thiết lập tài khoản nhận tiền riêng."),
    data && h(BankSummary, { account: effective, inherited: data.config?.usingDefaultBankAccount }),
    busy && !data && h("p", { role: "status" }, "Đang tải tài khoản…"),
    error && !data && h(Button, { onClick: startLoading.bind(null, run, token, branch, setAccount) }, "Thử lại"),
    catalog.busy && h("p", { role: "status" }, "Đang tải danh sách ngân hàng VietQR…"),
    h(ErrorMessage, { message: catalog.error }),
    catalog.error && h(Button, { onClick: startCatalog.bind(null, catalog.run, setBanks) }, "Tải lại danh sách ngân hàng"),
    data?.saved && !error && !busy && h("p", { className: "wf5-bank-saved", role: "status" }, "Đã lưu tài khoản."),
    h(ErrorMessage, { message: error }), form);
}
