import { authenticatedRequest } from "../../../shared/api/auth";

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

const messages: Record<string, string> = {
  ALREADY_OWNED_RESTAURANT: "Tài khoản này đã có nhà hàng.",
  SLUG_ALREADY_EXISTS: "Đường dẫn của tên này đã được sử dụng. Vui lòng chọn tên khác.",
  OWNER_ASSOCIATION_CHANGED: "Liên kết tài khoản đã thay đổi. Vui lòng đăng nhập lại và kiểm tra.",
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
): Promise<RestaurantProfile> {
  const requestSignal = AbortSignal.any([signal, AbortSignal.timeout(12_000)]);
  const path = method === "GET" ? "/api/restaurants/owned" : "/api/restaurants/";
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

export function restaurantDashboard(slug: string) {
  return `/${encodeURIComponent(slug)}/dashboard`;
}
