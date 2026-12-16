import { authenticatedRequest } from "@/shared/auth";

export interface RestaurantProfile {
  id: string;
  name: string;
  slug: string;
  logoLink: string | null;
  visibleBranchCount?: number;
  numberOfBranches?: number;
  branchLimit?: number | null;
  status?: "active" | "inactive";
  usedTrial?: boolean;
  subscriptionId?: string | null;
  subscriptionExpireTime?: string | null;
  subscriptionPurchasedDate?: string | null;
  settings: {
    currency: string | null;
    timezone: string | null;
    taxRate: number | null;
  } | null;
}

export interface RestaurantChanges {
  name?: string;
  settings?: { currency?: string; timezone?: string; taxRate?: number };
}

export interface ServicePlan {
  id: string;
  name: string;
  description: string | null;
  branchLimit: number | null;
  features: string[];
  price: { numberOfMonths: number; price: number }[];
}

export interface OwnerPlans {
  current: ServicePlan | null;
  trial: boolean;
  available: ServicePlan[];
}

export interface SubscriptionCheckout {
  code: string;
  planName: string;
  months: number;
  amount: number;
  qrUrl: string;
}

export interface SubscriptionPayments {
  pending: SubscriptionCheckout | null;
  history: (Omit<SubscriptionCheckout, "qrUrl"> & { paidAt: string; expiresAt: string })[];
}

const messages: Record<string, string> = {
  ALREADY_OWNED_RESTAURANT: "Tài khoản này đã có nhà hàng.",
  SLUG_ALREADY_EXISTS: "Đường dẫn của tên này đã được sử dụng. Vui lòng chọn tên khác.",
  OWNER_ASSOCIATION_CHANGED: "Liên kết tài khoản đã thay đổi. Vui lòng đăng nhập lại và kiểm tra.",
  TRIAL_NOT_AVAILABLE: "Nhà hàng không đủ điều kiện kích hoạt gói dùng thử.",
  BILLING_NOT_CONFIGURED: "Nền tảng chưa cấu hình thanh toán gói dịch vụ.",
  SUBSCRIPTION_PAYMENT_PENDING: "Hãy hoàn tất yêu cầu chuyển khoản đang chờ.",
  PLAN_NOT_AVAILABLE: "Gói này không còn được bán.",
  PLAN_BRANCH_LIMIT: "Số chi nhánh hiện tại vượt hạn mức của gói.",
  INVALID_PLAN_TERM: "Kỳ thanh toán đã chọn không có mức giá hợp lệ.",
  PLAN_CHANGED: "Thông tin gói đã thay đổi. Hãy tải lại trang.",
  SUBSCRIPTION_API_UNAVAILABLE: "Backend chưa có API gói dịch vụ. Hãy chạy lại backend từ code hiện tại.",
  INVALID_SLUG: "Tên này chưa tạo được đường dẫn hợp lệ. Hãy thử tên có chữ cái hoặc chữ số.",
  INVALID_CURRENCY: "Tiền tệ không hợp lệ.",
  INVALID_TIMEZONE: "Múi giờ không hợp lệ.",
};

export class RestaurantApiError extends Error {
  constructor(readonly status: number, readonly code?: string) {
    super(code && Object.hasOwn(messages, code) ? messages[code] : ({
      400: "Dữ liệu không hợp lệ. Vui lòng kiểm tra các trường và thử lại.",
      401: "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.",
      403: "Bạn không có quyền quản lý hồ sơ nhà hàng này.",
      404: "Không tìm thấy hồ sơ nhà hàng.",
      409: "Dữ liệu có xung đột. Vui lòng kiểm tra và thử lại.",
      503: "Dịch vụ dữ liệu đang gián đoạn. Vui lòng thử lại.",
    }[status] ?? "Máy chủ chưa thể xử lý yêu cầu. Vui lòng thử lại."));
  }
}

export function restaurantErrorMessage(error: unknown) {
  if (error instanceof RestaurantApiError) return error.message;
  if (error instanceof Error && error.name === "TimeoutError") {
    return "Yêu cầu đã quá thời gian chờ. Vui lòng thử lại.";
  }
  return "Không thể kết nối máy chủ. Vui lòng kiểm tra kết nối và thử lại.";
}

async function requestProfile(
  accessToken: string, signal: AbortSignal, method: "GET" | "POST" | "PUT", body?: RestaurantChanges,
  path = method === "GET" ? "/api/restaurants/owned" : "/api/restaurants/",
): Promise<RestaurantProfile> {
  const requestSignal = AbortSignal.any([signal, AbortSignal.timeout(12_000)]);
  const response = await authenticatedRequest(path, accessToken, {
    method,
    body: body && JSON.stringify(body),
    signal: requestSignal,
  });
  const payload = await response.json().catch(() => {
    requestSignal.throwIfAborted();
    return null;
  });
  if (!response.ok) {
    throw new RestaurantApiError(response.status, payload?.errorCode);
  }
  const data = payload?.data;
  if (payload?.success !== true || typeof data?.id !== "string" || typeof data.name !== "string"
    || typeof data.slug !== "string" || !/^[a-z0-9]+(?:-[a-z0-9]+)*$/.test(data.slug)) {
    throw new RestaurantApiError(500);
  }
  return data;
}

export async function getOwnedRestaurant(accessToken: string, signal: AbortSignal) {
  try {
    return await requestProfile(accessToken, signal, "GET");
  } catch (error) {
    if (error instanceof RestaurantApiError && error.status === 404 && error.code === "RESTAURANT_NOT_FOUND") return null;
    throw error;
  }
}

export const createRestaurant = (token: string, name: string, signal: AbortSignal) =>
  requestProfile(token, signal, "POST", { name });

export const updateRestaurant = (token: string, changes: RestaurantChanges, signal: AbortSignal) =>
  requestProfile(token, signal, "PUT", changes);

export const activateRestaurantTrial = (token: string, signal: AbortSignal) =>
  requestProfile(token, signal, "POST", undefined, "/api/restaurants/owned/trial");

export async function getOwnerPlans(token: string, signal: AbortSignal): Promise<OwnerPlans> {
  const response = await authenticatedRequest("/api/restaurants/owned/plans", token, {
    signal: AbortSignal.any([signal, AbortSignal.timeout(12_000)]),
  });
  const payload = await response.json().catch(() => null);
  if (!response.ok) throw subscriptionApiError(response.status, payload?.errorCode);
  if (payload?.success !== true || !Array.isArray(payload.data?.available)) throw new RestaurantApiError(502);
  return payload.data;
}

function subscriptionApiError(status: number, code?: string) {
  return new RestaurantApiError(status, status === 404 && (!code || code === "NOT_FOUND")
    ? "SUBSCRIPTION_API_UNAVAILABLE" : code);
}

async function subscriptionPaymentRequest<T>(token: string, request?: { planId: string; months: number }): Promise<T> {
  const response = await authenticatedRequest("/api/restaurants/owned/plan-payments", token, {
    method: request ? "POST" : "GET",
    body: request && JSON.stringify(request),
    signal: AbortSignal.timeout(12_000),
  });
  const payload = await response.json().catch(() => null);
  if (!response.ok) throw subscriptionApiError(response.status, payload?.errorCode);
  if (payload?.success !== true || !payload.data) throw new RestaurantApiError(502);
  return payload.data;
}

export const getSubscriptionPayments = (token: string) => subscriptionPaymentRequest<SubscriptionPayments>(token);

export const beginSubscriptionPayment = (token: string, planId: string, months: number) =>
  subscriptionPaymentRequest<SubscriptionCheckout>(token, { planId, months });

export function restaurantDashboard(slug: string) {
  return `/${encodeURIComponent(slug)}/dashboard`;
}
