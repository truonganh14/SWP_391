import { requestPayload } from "../../../shared/api/auth";
import type { ApiPayload } from "../../../shared/api/auth";
import type { AdminProfile } from "../../../shared/api/auth";
import { restaurantErrorMessage } from "../../restaurant/api/restaurant";
import type {
  AssignBranchStaffPayload,
  BranchStaffCandidateParams,
  BranchStaffListParams,
  BranchStaffMember,
  BranchStaffPageResult,
  BranchStaffPagination,
  BranchStaffStats,
  CreateBranchStaffPayload,
  CreateStaffDraft,
  EditStaffDraft,
  OperationalRole,
  StaffAccountStatus,
  UpdateAccountStatusPayload,
  UpdateBranchStaffPayload,
} from "../types";

const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/;
const PHONE_PATTERN = /^\+?[0-9](?:[0-9 .()-]*[0-9])?$/;
const MIN_PASSWORD_LENGTH = 6;
const MAX_PASSWORD_BYTES = 72;
const MAX_FULLNAME_LENGTH = 100;
const MAX_EMAIL_LENGTH = 150;
const MAX_PHONE_LENGTH = 20;
const MAX_AVATAR_LENGTH = 500;
const SUMMARY_PAGE_LIMIT = 200;

const staffErrorMessages: Record<string, string> = {
  BAD_REQUEST: "Dữ liệu gửi lên không đúng định dạng. Vui lòng kiểm tra lại.",
  VALIDATION_ERROR: "Một số trường thông tin chưa hợp lệ. Vui lòng kiểm tra và thử lại.",
  PASSWORD_REQUIRED: "Mật khẩu khởi tạo là bắt buộc (từ 6 đến 72 ký tự).",
  INVALID_PASSWORD: "Mật khẩu khởi tạo phải có từ 6 ký tự và tối đa 72 byte UTF-8.",
  INVALID_ID: "Mã định danh chi nhánh hoặc nhân sự không hợp lệ.",
  INVALID_ROLE: "Vai trò vận hành chỉ chấp nhận MANAGER, STAFF hoặc KDS.",
  INVALID_STATUS: "Trạng thái tài khoản hoặc trạng thái phân công không hợp lệ.",
  INVALID_REQUEST: "Yêu cầu chưa hợp lệ hoặc thiếu trường cần cập nhật.",
  CANNOT_MODIFY_SELF: "Bạn không thể tự khóa hoặc tự gỡ phân công chính tài khoản của mình.",
  FORBIDDEN: "Bạn không có quyền thực hiện thao tác này.",
  ACCOUNT_BANNED: "Tài khoản hiện tại đã bị khóa và không thể tiếp tục thao tác.",
  ACCOUNT_BANNED_BY_ADMIN: "Tài khoản này đã bị quản trị hệ thống khóa cứng (BANNED) và không thể chỉnh sửa hoặc kích hoạt tại đây.",
  BRANCH_NOT_FOUND: "Không tìm thấy chi nhánh trong phạm vi truy cập.",
  RESTAURANT_NOT_FOUND: "Không tìm thấy hồ sơ nhà hàng.",
  USER_NOT_FOUND: "Không tìm thấy tài khoản nhân sự trong phạm vi chi nhánh.",
  ASSIGNMENT_NOT_FOUND: "Nhân sự hiện không có phân công tại chi nhánh này.",
  NOT_FOUND: "Không tìm thấy đường dẫn API quản lý nhân sự. Vui lòng kiểm tra máy chủ backend.",
  DUPLICATE_EMAIL: "Email đã được sử dụng.",
  USER_ALREADY_ASSIGNED: "Tài khoản này đã được phân công tại chi nhánh hiện tại.",
  ASSIGNMENT_CONFLICT: "Nhân sự đang thuộc một chi nhánh khác hoặc dữ liệu vừa thay đổi. Vui lòng làm mới và thử lại.",
  ROLE_CONFLICT: "Vai trò của tài khoản không phù hợp với thao tác này.",
  ACCOUNT_INACTIVE: "Tài khoản đang tạm khóa nên không thể phân công hoặc chuyển chi nhánh.",
  MULTI_BRANCH_MANAGER_LOCK_REQUIRES_CONFIRMATION:
    "Quản lý này đang phụ trách nhiều chi nhánh. Khóa tài khoản sẽ ngừng đăng nhập trên toàn bộ chi nhánh.",
  RESTAURANT_INACTIVE: "Nhà hàng đang ngừng hoạt động nên không thể tạo tài khoản mới.",
  SUBSCRIPTION_EXPIRED: "Gói dịch vụ của nhà hàng đã hết hạn.",
  SUBSCRIPTION_NOT_FOUND: "Nhà hàng chưa có gói dịch vụ hợp lệ.",
  BRANCH_MUTATION_BUSY: "Hệ thống đang xử lý thao tác khác cho nhà hàng. Vui lòng thử lại sau giây lát.",
  DATABASE_UNAVAILABLE: "Dịch vụ dữ liệu đang tạm gián đoạn. Vui lòng thử lại.",
};

export class BranchStaffApiError extends Error {
  constructor(
    readonly status: number,
    readonly code?: string,
    readonly serverMessage?: string,
  ) {
    super(
      code && Object.hasOwn(staffErrorMessages, code)
        ? staffErrorMessages[code]
        : ({
            400: "Dữ liệu nhân sự chưa hợp lệ. Vui lòng kiểm tra các trường và thử lại.",
            401: "Phiên đăng nhập đã hết hạn. Vui lòng đăng nhập lại.",
            403: "Bạn không có quyền thực hiện thao tác này.",
            404: "Không tìm thấy chi nhánh hoặc nhân sự trong phạm vi truy cập.",
            409: "Dữ liệu nhân sự đang bị xung đột. Vui lòng kiểm tra và thử lại.",
            503: "Dịch vụ dữ liệu đang tạm gián đoạn. Vui lòng thử lại.",
          }[status] ?? "Máy chủ chưa thể xử lý yêu cầu. Vui lòng thử lại."),
    );
  }
}

export function isBranchStaffNetworkError(error: unknown): boolean {
  return Boolean(error) && !(error instanceof BranchStaffApiError);
}

export function branchStaffErrorMessage(error: unknown): string {
  if (error instanceof BranchStaffApiError) return error.message;
  if (error instanceof Error && error.name === "TimeoutError") {
    return "Không thể kết nối máy chủ. Vui lòng thử lại.";
  }
  if (error instanceof TypeError || error instanceof Error) {
    return "Không thể kết nối máy chủ. Vui lòng thử lại.";
  }
  return restaurantErrorMessage(error);
}

export function utf8ByteLength(value: string): number {
  return new TextEncoder().encode(value).length;
}

export function canManageMember(
  actorRole: AdminProfile["role"],
  targetRole: OperationalRole,
): boolean {
  if (actorRole === "OWNER") return true;
  if (actorRole === "MANAGER") return targetRole === "STAFF" || targetRole === "KDS";
  return false;
}

export function canToggleMemberStatus(
  actorRole: AdminProfile["role"],
  currentUserId: string | undefined,
  member: Pick<BranchStaffMember, "userId" | "role" | "accountStatus" | "assignmentStatus">,
): boolean {
  if (member.assignmentStatus !== "ACTIVE") return false;
  if (member.accountStatus === "BANNED") return false;
  if (currentUserId && member.userId === currentUserId) return false;
  return canManageMember(actorRole, member.role);
}

export function canRemoveMemberAssignment(
  actorRole: AdminProfile["role"],
  currentUserId: string | undefined,
  member: Pick<BranchStaffMember, "userId" | "role" | "assignmentStatus">,
): boolean {
  if (member.assignmentStatus !== "ACTIVE") return false;
  if (currentUserId && member.userId === currentUserId) return false;
  return canManageMember(actorRole, member.role);
}

export function canEditMember(
  actorRole: AdminProfile["role"],
  member: Pick<BranchStaffMember, "role" | "accountStatus" | "assignmentStatus">,
): boolean {
  if (member.assignmentStatus !== "ACTIVE") return false;
  if (member.accountStatus === "BANNED") return false;
  return canManageMember(actorRole, member.role);
}

export function displayUsername(member: Pick<BranchStaffMember, "email">): string {
  return member.email;
}

export function memberInitials(fullName: string): string {
  const parts = fullName.trim().split(/\s+/).filter(Boolean);
  if (!parts.length) return "?";
  if (parts.length === 1) return parts[0].slice(0, 2).toUpperCase();
  return `${parts[0][0]}${parts[parts.length - 1][0]}`.toUpperCase();
}

export function roleLabel(role: OperationalRole): string {
  if (role === "MANAGER") return "Quản lý";
  if (role === "KDS") return "Màn hình KDS";
  return "Nhân viên";
}

export function accountStatusLabel(status: StaffAccountStatus): string {
  if (status === "ACTIVE") return "Hoạt động";
  if (status === "BANNED") return "Bị khóa hệ thống";
  return "Tạm khóa";
}

export function assignmentStatusLabel(status: BranchStaffMember["assignmentStatus"]): string {
  if (status === "ACTIVE") return "Đang phân công";
  if (status === "REMOVED") return "Đã gỡ phân công";
  return "Chưa phân công";
}

const KDS_PREFIX_PATTERNS: readonly RegExp[] = [
  /^(?:màn\s+hình|man\s+hinh)\s+(?:kds\s+)?(?:trạm\s+bếp|tram\s+bep|bếp|bep)(?:[\s\-–—:/]+|$)/iu,
  /^(?:màn\s+hình|man\s+hinh)\s+kds(?:[\s\-–—:/]+|$)/iu,
  /^kds\s+(?:trạm\s+bếp|tram\s+bep|bếp|bep)(?:[\s\-–—:/]+|$)/iu,
  /^(?:trạm\s+bếp|tram\s+bep)(?:[\s\-–—:/]+|$)/iu,
  /^(?:màn\s+hình|man\s+hinh)(?:[\s\-–—:/]+|$)/iu,
  /^kds(?:[\s\-–—:/]+|$)/iu,
  /^(?:bếp|bep)(?:[\s\-–—:/]+|$)/iu,
];

export function extractKdsStationName(
  member: Pick<BranchStaffMember, "fullName" | "stationName">,
): string {
  const explicit = member.stationName?.trim();
  if (explicit) return explicit;

  const raw = member.fullName.trim();
  if (!raw) return "Trạm bếp";

  let remainder = raw;
  for (const pattern of KDS_PREFIX_PATTERNS) {
    if (pattern.test(remainder)) {
      remainder = remainder.replace(pattern, "").trim();
      break;
    }
  }

  remainder = remainder.replace(/^[\s\-–—:/]+|[\s\-–—:/]+$/g, "").trim();
  return remainder || "Trạm bếp";
}

export function computeBranchStaffStats(members: readonly BranchStaffMember[]): BranchStaffStats {
  const uniqueActive = new Map<string, BranchStaffMember>();
  for (const item of members) {
    if (item.assignmentStatus === "ACTIVE" && item.userId && !uniqueActive.has(item.userId)) {
      uniqueActive.set(item.userId, item);
    }
  }
  const activeAssignments = Array.from(uniqueActive.values());
  const managers = activeAssignments.filter((item) => item.role === "MANAGER");
  const staff = activeAssignments.filter((item) => item.role === "STAFF");
  const kds = activeAssignments.filter((item) => item.role === "KDS");
  return {
    staffTotal: staff.length,
    staffActive: staff.filter((item) => item.accountStatus === "ACTIVE").length,
    kdsTotal: kds.length,
    kdsActive: kds.filter((item) => item.accountStatus === "ACTIVE").length,
    managerCount: managers.length,
    managers,
  };
}

export function prepareCreateStaff(draft: CreateStaffDraft, role: OperationalRole) {
  const errors: Partial<Record<keyof CreateStaffDraft, string>> = {};
  const fullName = draft.fullName.trim();
  const email = draft.email.trim().toLowerCase();
  const password = draft.password;
  const phone = draft.phone.trim();

  if (!fullName) {
    errors.fullName = role === "KDS" ? "Vui lòng nhập tên màn hình KDS." : "Vui lòng nhập họ tên.";
  } else if (fullName.length > MAX_FULLNAME_LENGTH) {
    errors.fullName = `Họ tên không vượt quá ${MAX_FULLNAME_LENGTH} ký tự.`;
  }

  if (!email) {
    errors.email = "Vui lòng nhập email đăng nhập.";
  } else if (email.length > MAX_EMAIL_LENGTH || !EMAIL_PATTERN.test(email)) {
    errors.email = "Email không đúng định dạng.";
  }

  if (!password || !password.trim()) {
    errors.password = "Vui lòng nhập mật khẩu khởi tạo.";
  } else if (password.length < MIN_PASSWORD_LENGTH) {
    errors.password = `Mật khẩu phải có ít nhất ${MIN_PASSWORD_LENGTH} ký tự.`;
  } else if (utf8ByteLength(password) > MAX_PASSWORD_BYTES) {
    errors.password = `Mật khẩu không vượt quá ${MAX_PASSWORD_BYTES} byte UTF-8.`;
  }

  if (phone) {
    if (phone.length > MAX_PHONE_LENGTH || !PHONE_PATTERN.test(phone)) {
      errors.phone = "Số điện thoại không đúng định dạng.";
    }
  }

  const payload: CreateBranchStaffPayload = {
    fullName,
    email,
    password,
    role,
  };
  if (phone) payload.phone = phone;

  return { payload, errors, valid: Object.keys(errors).length === 0 };
}

export function prepareUpdateStaff(
  original: BranchStaffMember,
  draft: EditStaffDraft,
  isOwner = true,
) {
  const errors: Partial<Record<keyof EditStaffDraft, string>> = {};
  const fullName = draft.fullName.trim();
  const phone = draft.phone.trim();
  const avatar = draft.avatar.trim();

  if (!fullName) {
    errors.fullName = original.role === "KDS" ? "Tên màn hình KDS không được để trống." : "Họ tên không được để trống.";
  } else if (fullName.length > MAX_FULLNAME_LENGTH) {
    errors.fullName = `Họ tên không vượt quá ${MAX_FULLNAME_LENGTH} ký tự.`;
  }

  if (phone && (phone.length > MAX_PHONE_LENGTH || !PHONE_PATTERN.test(phone))) {
    errors.phone = "Số điện thoại không đúng định dạng.";
  }

  if (avatar && avatar.length > MAX_AVATAR_LENGTH) {
    errors.avatar = `Đường dẫn ảnh đại diện không vượt quá ${MAX_AVATAR_LENGTH} ký tự.`;
  }

  const payload: UpdateBranchStaffPayload = {};
  if (fullName !== original.fullName.trim()) {
    payload.fullName = fullName;
  }
  const originalPhone = (original.phone ?? "").trim();
  if (phone !== originalPhone) {
    payload.phone = phone;
  }
  const originalAvatar = (original.avatar ?? "").trim();
  if (avatar !== originalAvatar) {
    payload.avatar = avatar;
  }
  if (
    isOwner
    && original.role !== "MANAGER"
    && draft.role !== original.role
    && (draft.role === "STAFF" || draft.role === "KDS")
  ) {
    payload.role = draft.role;
  }

  const hasChanges = Object.keys(payload).length > 0;
  return { payload, errors, hasChanges, valid: Object.keys(errors).length === 0 };
}

function buildQuery(params: Record<string, string | number | undefined>): string {
  const query = new URLSearchParams();
  for (const [key, value] of Object.entries(params)) {
    if (value !== undefined && value !== "") {
      query.set(key, String(value));
    }
  }
  const text = query.toString();
  return text ? `?${text}` : "";
}

function parsePagination(raw: unknown, fallbackCount: number): BranchStaffPagination {
  const obj = raw && typeof raw === "object" ? (raw as Record<string, unknown>) : {};
  const page = typeof obj.page === "number" && obj.page > 0 ? obj.page : 1;
  const limit = typeof obj.limit === "number" && obj.limit > 0 ? obj.limit : 20;
  const total = typeof obj.total === "number" && obj.total >= 0 ? obj.total : fallbackCount;
  const totalPages = typeof obj.totalPages === "number" && obj.totalPages >= 0
    ? obj.totalPages
    : Math.max(1, Math.ceil(total / limit));
  return { page, limit, total, totalPages };
}

async function rawRequest(
  path: string,
  token: string,
  signal: AbortSignal,
  method: "GET" | "POST" | "PUT" | "PATCH" | "DELETE" = "GET",
  body?: unknown,
): Promise<ApiPayload<unknown>> {
  return requestPayload(path, token, signal, BranchStaffApiError, method, body);
}

async function pageRequest(
  path: string,
  token: string,
  signal: AbortSignal,
): Promise<BranchStaffPageResult> {
  const payload = await rawRequest(path, token, signal, "GET");
  if (!Array.isArray(payload.data)) {
    throw new BranchStaffApiError(502);
  }
  const items = payload.data as BranchStaffMember[];
  const pagination = parsePagination(payload.pagination, items.length);
  const total = typeof payload.total === "number" ? payload.total : pagination.total;
  return { items, pagination, total };
}

async function singleRequest(
  path: string,
  token: string,
  signal: AbortSignal,
  method: "GET" | "POST" | "PUT" | "PATCH" | "DELETE",
  body?: unknown,
): Promise<BranchStaffMember> {
  const payload = await rawRequest(path, token, signal, method, body);
  if (!payload.data || typeof payload.data !== "object" || Array.isArray(payload.data)) {
    throw new BranchStaffApiError(502);
  }
  return payload.data as BranchStaffMember;
}

export const branchStaffService = {
  listStaff(
    token: string,
    signal: AbortSignal,
    branchId: string,
    params: BranchStaffListParams = {},
    activeSummary?: Promise<BranchStaffPageResult>,
  ): Promise<BranchStaffPageResult> {
    const query = buildQuery({
      role: params.role,
      accountStatus: params.accountStatus,
      assignmentStatus: params.assignmentStatus,
      search: params.search?.trim() || undefined,
      page: params.page,
      limit: params.limit,
    });
    const requestPage = async () => {
      signal.throwIfAborted();
      return pageRequest(`/api/branches/${encodeURIComponent(branchId)}/staff${query}`, token, signal);
    };
    const { role, page = 1, limit = 20 } = params;
    if (!activeSummary || (role !== "STAFF" && role !== "KDS") || params.assignmentStatus !== "ACTIVE"
      || params.accountStatus || params.search?.trim() || !Number.isInteger(page) || page < 1
      || !Number.isInteger(limit) || limit < 1 || limit > SUMMARY_PAGE_LIMIT) {
      return requestPage();
    }
    return activeSummary.then((summary) => {
      signal.throwIfAborted();
      if (summary.pagination.totalPages > 1 || summary.items.length !== summary.total
        || summary.items.length !== summary.pagination.total) {
        return requestPage();
      }
      // Filtering by role preserves the server's order within that role.
      const members = summary.items.filter((member) => member.role === role);
      const offset = (page - 1) * limit;
      const total = members.length;
      return {
        items: members.slice(offset, offset + limit),
        pagination: { page, limit, total, totalPages: Math.ceil(total / limit) },
        total,
      };
    }, requestPage);
  },

  loadBranchStats(
    token: string,
    signal: AbortSignal,
    branchId: string,
  ): { firstPage: Promise<BranchStaffPageResult>; stats: Promise<BranchStaffStats> } {
    const firstPage = this.listStaff(token, signal, branchId, {
      assignmentStatus: "ACTIVE",
      page: 1,
      limit: SUMMARY_PAGE_LIMIT,
    });
    const stats = firstPage.then(async (first) => {
      const extraPages: Promise<BranchStaffPageResult>[] = [];
      for (let page = 2; page <= first.pagination.totalPages; page += 1) {
        extraPages.push(this.listStaff(token, signal, branchId, {
          assignmentStatus: "ACTIVE",
          page,
          limit: SUMMARY_PAGE_LIMIT,
        }));
      }
      const rest = await Promise.all(extraPages);
      return computeBranchStaffStats([...first.items, ...rest.flatMap((result) => result.items)]);
    });
    return { firstPage, stats };
  },

  listCandidates(
    token: string,
    signal: AbortSignal,
    branchId: string,
    params: BranchStaffCandidateParams = {},
  ): Promise<BranchStaffPageResult> {
    const query = buildQuery({
      role: params.role,
      search: params.search?.trim() || undefined,
      page: params.page,
      limit: params.limit,
    });
    return pageRequest(`/api/branches/${encodeURIComponent(branchId)}/staff/candidates${query}`, token, signal);
  },

  getStaffDetail(
    token: string,
    signal: AbortSignal,
    branchId: string,
    userId: string,
  ): Promise<BranchStaffMember> {
    return singleRequest(
      `/api/branches/${encodeURIComponent(branchId)}/staff/${encodeURIComponent(userId)}`,
      token,
      signal,
      "GET",
    );
  },

  createStaff(
    token: string,
    signal: AbortSignal,
    branchId: string,
    payload: CreateBranchStaffPayload,
  ): Promise<BranchStaffMember> {
    return singleRequest(
      `/api/branches/${encodeURIComponent(branchId)}/staff`,
      token,
      signal,
      "POST",
      payload,
    );
  },

  updateStaff(
    token: string,
    signal: AbortSignal,
    branchId: string,
    userId: string,
    payload: UpdateBranchStaffPayload,
  ): Promise<BranchStaffMember> {
    return singleRequest(
      `/api/branches/${encodeURIComponent(branchId)}/staff/${encodeURIComponent(userId)}`,
      token,
      signal,
      "PUT",
      payload,
    );
  },

  assignManager(
    token: string,
    signal: AbortSignal,
    branchId: string,
    managerId: string,
  ): Promise<BranchStaffMember> {
    return singleRequest(
      `/api/branches/${encodeURIComponent(branchId)}/manager`,
      token,
      signal,
      "PUT",
      { managerId },
    );
  },

  assignStaff(
    token: string,
    signal: AbortSignal,
    branchId: string,
    userId: string,
    payload?: AssignBranchStaffPayload,
  ): Promise<BranchStaffMember> {
    return singleRequest(
      `/api/branches/${encodeURIComponent(branchId)}/staff/${encodeURIComponent(userId)}/assignment`,
      token,
      signal,
      "POST",
      payload,
    );
  },

  removeAssignment(
    token: string,
    signal: AbortSignal,
    branchId: string,
    userId: string,
  ): Promise<BranchStaffMember> {
    return singleRequest(
      `/api/branches/${encodeURIComponent(branchId)}/staff/${encodeURIComponent(userId)}/assignment`,
      token,
      signal,
      "DELETE",
    );
  },

  updateAccountStatus(
    token: string,
    signal: AbortSignal,
    branchId: string,
    userId: string,
    payload: UpdateAccountStatusPayload,
  ): Promise<BranchStaffMember> {
    return singleRequest(
      `/api/branches/${encodeURIComponent(branchId)}/staff/${encodeURIComponent(userId)}/status`,
      token,
      signal,
      "PATCH",
      payload,
    );
  },
};
