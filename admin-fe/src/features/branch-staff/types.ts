export type OperationalRole = "MANAGER" | "STAFF" | "KDS";
export type StaffAccountStatus = "ACTIVE" | "INACTIVE" | "BANNED";
export type StaffAccountStatusFilter = "ALL" | "ACTIVE" | "INACTIVE" | "BANNED";
export type StaffAssignmentStatus = "ACTIVE" | "REMOVED" | "UNASSIGNED";
export type StaffAssignmentFilter = "ACTIVE" | "REMOVED";
export type StaffRoleFilter = "ALL" | "STAFF" | "KDS";

export interface BranchStaffMember {
  userId: string;
  id: string;
  _id: string;
  fullName: string;
  name: string;
  stationName?: string | null;
  email: string;
  phone: string | null;
  avatar: string | null;
  role: OperationalRole;
  accountStatus: StaffAccountStatus;
  assignmentStatus: StaffAssignmentStatus;
  branchId: string | null;
  restaurantId: string;
  isVerified: boolean;
  isFirstLogin: boolean;
  assignedAt: string | null;
  removedAt: string | null;
  createdAt: string | null;
  updatedAt: string | null;
}

export interface BranchStaffPagination {
  page: number;
  limit: number;
  total: number;
  totalPages: number;
}

export interface BranchStaffPageResult {
  items: BranchStaffMember[];
  pagination: BranchStaffPagination;
  total: number;
}

export interface BranchStaffListParams {
  role?: OperationalRole;
  accountStatus?: "ACTIVE" | "INACTIVE" | "BANNED";
  assignmentStatus?: "ACTIVE" | "REMOVED" | "ALL";
  search?: string;
  page?: number;
  limit?: number;
}

export interface BranchStaffCandidateParams {
  role?: OperationalRole;
  search?: string;
  page?: number;
  limit?: number;
}

export interface CreateBranchStaffPayload {
  fullName: string;
  email: string;
  password: string;
  phone?: string;
  avatar?: string;
  role: OperationalRole;
}

export interface UpdateBranchStaffPayload {
  fullName?: string;
  phone?: string;
  avatar?: string;
  role?: "STAFF" | "KDS";
  targetBranchId?: string;
}

export interface AssignBranchStaffPayload {
  role?: OperationalRole;
  transfer?: boolean;
}

export interface UpdateAccountStatusPayload {
  accountStatus: "ACTIVE" | "INACTIVE";
  confirmMultiBranch?: boolean;
}

export interface BranchStaffStats {
  staffTotal: number;
  staffActive: number;
  kdsTotal: number;
  kdsActive: number;
  managerCount: number;
  managers: BranchStaffMember[];
}

export interface CreateStaffDraft {
  fullName: string;
  email: string;
  password: string;
  phone: string;
}

export interface EditStaffDraft {
  fullName: string;
  phone: string;
  avatar: string;
  role: OperationalRole;
}
