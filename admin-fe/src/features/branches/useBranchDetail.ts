import { useOutletContext } from "react-router-dom";
import type { AdminProfile } from "@/shared/auth";
import type { RestaurantProfile } from "@/features/restaurant/restaurant";
import type { Branch } from "./branch";
import type { BranchRecovery } from "./components/BranchForm";

// Dữ liệu chi nhánh do BranchDetailLayout nạp một lần và chia cho mọi tab (menu, bàn, nhân sự, báo cáo, nhật ký, cài đặt).
export interface BranchDetailContextValue {
  branch: Branch;
  branchId: string;
  token: string;
  role: AdminProfile["role"];
  currentUserId?: string;
  userRestaurantId?: string;
  isOwner: boolean;
  restaurant?: RestaurantProfile;
  dashboardPath: string;
  branchesPath: string;
  settingsDraft?: BranchRecovery;
  setSettingsDraft: (draft?: BranchRecovery) => void;
  refreshBranch: () => void;
  updateBranchState: (next: Branch) => void;
  onExpired: (draft?: BranchRecovery) => void;
  onNotice: (message: string) => void;
}

export function useBranchDetail() {
  return useOutletContext<BranchDetailContextValue>();
}
