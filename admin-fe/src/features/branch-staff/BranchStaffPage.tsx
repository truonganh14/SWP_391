import { useBranchDetail } from "@/features/branches/components/BranchDetailLayout";
import BranchStaffPageClient from "./components/BranchStaffPageClient";

export default function BranchStaffPage() {
  const { branch, token, role, isOwner, currentUserId, onExpired, onNotice } = useBranchDetail();

  return (
    <BranchStaffPageClient
      branch={branch}
      token={token}
      role={role}
      isOwner={isOwner}
      currentUserId={currentUserId}
      onExpired={() => onExpired()}
      onNotice={onNotice}
    />
  );
}
