import { authenticatedRequest } from "@/shared/auth";
import { restaurantErrorMessage } from "@/features/restaurant/restaurant";

export const days = [
  ["Monday", "Thứ Hai"], ["Tuesday", "Thứ Ba"], ["Wednesday", "Thứ Tư"],
  ["Thursday", "Thứ Năm"], ["Friday", "Thứ Sáu"], ["Saturday", "Thứ Bảy"], ["Sunday", "Chủ Nhật"],
] as const;

export interface OpeningHour {
  dayOfWeek: typeof days[number][0];
  openTime: string;
  closeTime: string;
}

interface BankSummary {
  bankName: string | null;
  accountName: string | null;
}

export interface BranchManager {
  _id: string;
  name: string;
  phone: string | null;
  role: "MANAGER";
}

export interface Branch<Manager = string> {
  id: string;
  _id: string;
  restaurantId: string;
  name: string;
  address: string | null;
  phone: string | null;
  managerIds: Manager[];
  isActive: boolean | null;
  isDeleted: boolean | null;
  isSeed: boolean | null;
  autoAssignNewMenuItems: boolean;
  openningHours: OpeningHour[] | null;
  customBankAccount: BankSummary | null;
  createdAt: string | null;
  updatedAt: string | null;
}

export interface BranchChanges {
  name?: string;
  address?: string;
  phone?: string;
  openningHours?: OpeningHour[];
  autoAssignNewMenuItems?: boolean;
  customBankAccount?: { bankName?: string; accountName?: string; accountNumber?: string };
}

const messages: Record<string, string> = {
  BRANCH_AUTO_ASSIGN_NOT_PERSISTED: "Máy chủ chưa lưu được cấu hình này. Hãy khởi động lại backend bản mới nhất rồi thử lại.",
  DUPLICATE_BRANCH: "Đã tồn tại chi nhánh có tên này trong nhà hàng.",
  BRANCH_MUTATION_BUSY: "Chi nhánh đang được xử lý. Vui lòng thử lại sau.",
  MAX_BRANCHES_REACHED: "Đã đạt hạn mức chi nhánh của gói dịch vụ.",
  SUBSCRIPTION_EXPIRED: "Gói dịch vụ đã hết hạn.",
  SUBSCRIPTION_NOT_FOUND: "Nhà hàng chưa có gói dịch vụ hợp lệ.",
  SUBSCRIPTION_INVALID: "Thông tin gói dịch vụ chưa hợp lệ.",
  BRANCH_HAS_DEPENDENCIES: "Chi nhánh đang có dữ liệu liên quan và chưa thể xóa.",
  RESTAURANT_INACTIVE: "Nhà hàng đang ngừng hoạt động.",
  RESTAURANT_NOT_FOUND: "Không tìm thấy nhà hàng.",
  BRANCH_NOT_FOUND: "Không tìm thấy chi nhánh trong phạm vi truy cập.",
  INVALID_ID: "Mã chi nhánh không hợp lệ.",
  MANAGER_ALREADY_ASSIGNED: "Quản lý này đã được phân công cho chi nhánh.",
  INVALID_CASSO_TOKEN: "Token Casso không hợp lệ hoặc chứa ký tự điều khiển.",
  CASSO_KEY_UNAVAILABLE: "Máy chủ chưa cấu hình khóa mã hóa Casso (CASSO_MASTER_KEY).",
  CASSO_TOKEN_CRYPTO_ERROR: "Không thể giải mã cấu hình Casso trên máy chủ.",
};

export class BranchApiError extends Error {
  constructor(readonly status: number, readonly code?: string) {
    super(code && Object.hasOwn(messages, code) ? messages[code] : ({
      400: "Dữ liệu chi nhánh chưa hợp lệ. Vui lòng kiểm tra và thử lại.",
      401: "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.",
      403: "Tài khoản hoặc gói dịch vụ không có quyền thực hiện thao tác này.",
      404: "Không tìm thấy chi nhánh trong phạm vi truy cập.",
      409: "Dữ liệu chi nhánh có xung đột. Vui lòng kiểm tra và thử lại.",
      503: "Dịch vụ dữ liệu đang gián đoạn. Vui lòng thử lại.",
    }[status] ?? "Máy chủ chưa thể xử lý yêu cầu. Vui lòng thử lại."));
  }
}

export function branchErrorMessage(error: unknown) {
  if (!(error instanceof BranchApiError)) return restaurantErrorMessage(error);
  return error.code?.startsWith("SUBSCRIPTION_") || error.code === "MAX_BRANCHES_REACHED"
    ? `${error.message} (${error.code})` : error.message;
}

async function request<T>(
  token: string, signal: AbortSignal, suffix: string, method = "GET",
  body?: BranchChanges | { isActive: boolean } | { branchId: string; managerId: string },
): Promise<T> {
  const requestSignal = AbortSignal.any([signal, AbortSignal.timeout(12_000)]);
  const response = await authenticatedRequest(`/api/branches/${suffix}`, token, {
    method, signal: requestSignal, body: body && JSON.stringify(body),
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

export const branchService = {
  list: (token: string, signal: AbortSignal) => request<Branch<BranchManager>[]>(token, signal, ""),
  detail: (token: string, signal: AbortSignal, id: string) => request<Branch>(token, signal, encodeURIComponent(id)),
  create: (token: string, signal: AbortSignal, body: BranchChanges) => request<Branch>(token, signal, "", "POST", body),
  update: (token: string, signal: AbortSignal, id: string, body: BranchChanges) =>
    request<Branch>(token, signal, encodeURIComponent(id), "PUT", body),
  status: (token: string, signal: AbortSignal, id: string, isActive: boolean) =>
    request<null>(token, signal, `${encodeURIComponent(id)}/status`, "PUT", { isActive }),
  remove: (token: string, signal: AbortSignal, id: string) =>
    request<null>(token, signal, encodeURIComponent(id), "DELETE"),
  assign: (token: string, signal: AbortSignal, branchId: string, managerId: string) =>
    request<null>(token, signal, "managers", "POST", { branchId, managerId }),
};

export const branchListPath = (dashboardPath: string) => dashboardPath === "/dashboard" ? "/branches" : `${dashboardPath}/branches`;
