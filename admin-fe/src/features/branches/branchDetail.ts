import { authenticatedRequest } from "@/shared/auth";
import { BranchApiError, branchListPath } from "./branch";

export type BranchModuleKey = "menu" | "rooms-tables" | "staff" | "reports" | "activity" | "settings";
export type BranchRouteModule = BranchModuleKey | "analytics";

export interface BranchModuleDefinition {
  key: BranchModuleKey;
  label: string;
  shortLabel: string;
}

export const defaultBranchModule: BranchModuleKey = "rooms-tables";

export const branchDetailModules: readonly BranchModuleDefinition[] = [
  { key: "menu", label: "Quản lý menu", shortLabel: "Menu" },
  { key: "rooms-tables", label: "Quản lý phòng/bàn", shortLabel: "Phòng/bàn" },
  { key: "staff", label: "Quản lý nhân sự", shortLabel: "Nhân sự" },
  { key: "reports", label: "Báo cáo & thống kê", shortLabel: "Báo cáo" },
  { key: "activity", label: "Lịch sử hoạt động", shortLabel: "Lịch sử" },
  { key: "settings", label: "Cài đặt chi nhánh", shortLabel: "Cài đặt" },
] as const;

export const ownerBranchDetailRoute = "/:slug/dashboard/branches/:branchId";
export const managerBranchDetailRoute = "/branches/:branchId";

const moduleKeySet = new Set<string>(branchDetailModules.map(({ key }) => key));
const ownerBranchPattern = /^\/([^/]+)\/dashboard\/branches\/([^/]+)(?:\/([^/]+))?\/?$/;
const managerBranchPattern = /^\/branches\/([^/]+)(?:\/([^/]+))?\/?$/;

export interface BranchDetailMatch {
  scope: "owner" | "manager";
  slug?: string;
  branchId: string;
  module?: BranchRouteModule;
}

export function isBranchModuleKey(value: string | undefined): value is BranchModuleKey {
  return typeof value === "string" && moduleKeySet.has(value);
}

export function isBranchRouteModule(value: string | undefined): value is BranchRouteModule {
  return isBranchModuleKey(value) || value === "analytics";
}

export function matchBranchDetailPath(pathname: string): BranchDetailMatch | null {
  const ownerMatch = ownerBranchPattern.exec(pathname);
  if (ownerMatch) {
    const [, slug, branchId, maybeModule] = ownerMatch;
    if (maybeModule && !isBranchRouteModule(maybeModule)) return null;
    return {
      scope: "owner",
      slug: decodeURIComponent(slug),
      branchId: decodeURIComponent(branchId),
      module: maybeModule as BranchRouteModule | undefined,
    };
  }
  const managerMatch = managerBranchPattern.exec(pathname);
  if (managerMatch) {
    const [, branchId, maybeModule] = managerMatch;
    if (maybeModule && !isBranchRouteModule(maybeModule)) return null;
    return {
      scope: "manager",
      branchId: decodeURIComponent(branchId),
      module: maybeModule as BranchRouteModule | undefined,
    };
  }
  return null;
}

export function branchDetailPath(dashboardPath: string, branchId: string, moduleKey?: BranchRouteModule) {
  const base = `${branchListPath(dashboardPath)}/${encodeURIComponent(branchId)}`;
  return moduleKey ? `${base}/${moduleKey}` : base;
}

export function branchModuleLabel(moduleKey?: BranchRouteModule) {
  if (moduleKey === "analytics") return "Báo cáo & thống kê";
  return branchDetailModules.find(({ key }) => key === moduleKey)?.label ?? "Chi tiết chi nhánh";
}

// ID 14 · Branch Bank Account API (GET / PUT / DELETE /api/branches/{branchId}/bank-account)

export type BankAccountSource = "CUSTOM" | "INHERITED" | "NONE";

export interface MaskedBankAccountSummary {
  bankName: string | null;
  accountName: string | null;
  bankPin: string | null;
  maskedAccountNumber: string | null;
  cassoConfigured: boolean;
}

export interface BranchBankAccountConfig {
  branchId: string;
  source: BankAccountSource;
  hasCustomBankAccount: boolean;
  usingDefaultBankAccount: boolean;
  configured: boolean;
  effectiveAccount: MaskedBankAccountSummary | null;
  customAccount: MaskedBankAccountSummary | null;
  defaultAccount: MaskedBankAccountSummary | null;
}

export interface BranchBankAccountDraft {
  bankName: string;
  accountName: string;
  accountNumber: string;
  bankPin: string;
  cassoSecretToken: string;
}

export interface BranchBankAccountPayload {
  bankName: string;
  accountName: string;
  accountNumber: string;
  bankPin?: string;
  cassoSecretToken?: string;
}

// Khởi tạo dữ liệu nháp cho form cấu hình tài khoản ngân hàng chi nhánh
export function branchBankAccountDraft(account?: MaskedBankAccountSummary | null): BranchBankAccountDraft {
  return {
    bankName: account?.bankName ?? "",
    accountName: account?.accountName ?? "",
    accountNumber: "",
    bankPin: account?.bankPin ?? "",
    cassoSecretToken: "",
  };
}

// Kiểm tra hợp lệ và chuẩn hóa dữ liệu payload tài khoản ngân hàng chi nhánh
export function prepareBranchBankAccount(draft: BranchBankAccountDraft) {
  const errors: Partial<Record<keyof BranchBankAccountDraft, string>> = {};
  const bankName = draft.bankName.trim();
  const accountName = draft.accountName.trim();
  const accountNumber = draft.accountNumber.trim();
  const bankPin = draft.bankPin.trim();
  const cassoSecretToken = draft.cassoSecretToken;

  if (!bankName) errors.bankName = "Vui lòng nhập tên ngân hàng.";
  else if (bankName.length > 120) errors.bankName = "Tên ngân hàng không vượt quá 120 ký tự.";

  if (!accountName) errors.accountName = "Vui lòng nhập tên chủ tài khoản.";
  else if (accountName.length < 2 || accountName.length > 120) {
    errors.accountName = "Tên chủ tài khoản phải từ 2 đến 120 ký tự.";
  }

  if (!accountNumber) errors.accountNumber = "Vui lòng nhập số tài khoản.";
  else if (!/^[0-9]{6,20}$/.test(accountNumber)) {
    errors.accountNumber = "Số tài khoản phải gồm 6 đến 20 chữ số.";
  }

  if (bankPin && !/^[0-9]{6}$/.test(bankPin)) {
    errors.bankPin = "Mã BIN VietQR phải gồm đúng 6 chữ số.";
  }

  if (cassoSecretToken.length > 0) {
    if (!cassoSecretToken.trim()) {
      errors.cassoSecretToken = "Token Casso không được chỉ gồm khoảng trắng.";
    } else if (cassoSecretToken.length > 4096) {
      errors.cassoSecretToken = "Token Casso không vượt quá 4096 ký tự.";
    } else if (/[\u0000-\u001F\u007F]/.test(cassoSecretToken)) {
      errors.cassoSecretToken = "Token Casso không được chứa ký tự điều khiển.";
    }
  }

  const payload: BranchBankAccountPayload = { bankName, accountName, accountNumber };
  if (bankPin) payload.bankPin = bankPin;
  if (cassoSecretToken.length > 0) payload.cassoSecretToken = cassoSecretToken;

  return { payload, errors, valid: Object.keys(errors).length === 0 };
}

// Gửi yêu cầu HTTP thao tác với cấu hình tài khoản ngân hàng chi nhánh
async function bankRequest<T>(
  token: string, signal: AbortSignal, branchId: string, method: "GET" | "PUT" | "DELETE" = "GET",
  body?: BranchBankAccountPayload,
): Promise<T> {
  const requestSignal = AbortSignal.any([signal, AbortSignal.timeout(12_000)]);
  const response = await authenticatedRequest(`/api/branches/${encodeURIComponent(branchId)}/bank-account`, token, {
    method,
    signal: requestSignal,
    body: body && JSON.stringify(body),
  });
  const payload = await response.json().catch(() => {
    requestSignal.throwIfAborted();
    return null;
  });
  if (!response.ok || payload?.success !== true || !Object.hasOwn(payload, "data")) {
    throw new BranchApiError(response.ok ? 502 : response.status, payload?.errorCode);
  }
  return payload.data;
}

export const branchBankAccountService = {
  // Lấy cấu hình tài khoản ngân hàng hiện tại của chi nhánh
  get: (token: string, signal: AbortSignal, branchId: string) =>
    bankRequest<BranchBankAccountConfig>(token, signal, branchId, "GET"),
  // Cập nhật tài khoản ngân hàng riêng và token Casso cho chi nhánh
  update: (token: string, signal: AbortSignal, branchId: string, body: BranchBankAccountPayload) =>
    bankRequest<BranchBankAccountConfig>(token, signal, branchId, "PUT", body),
  // Gỡ tài khoản ngân hàng riêng của chi nhánh để kế thừa mặc định của nhà hàng
  clear: (token: string, signal: AbortSignal, branchId: string) =>
    bankRequest<BranchBankAccountConfig>(token, signal, branchId, "DELETE"),
};
