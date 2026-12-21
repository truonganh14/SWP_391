// WF4 - Chon chi nhanh dang lam viec cho cac man don hang / bep.
// Nhan vien, bep, quan ly: dung chi nhanh duoc gan. Chu nha hang: chon trong danh sach chi nhanh.
import { useEffect, useState } from "react";
import type { AdminSession } from "@/shared/auth";
import { branchService } from "@/features/branches/branch";

// Chi nhanh dang lam viec: nhan vien dung chi nhanh duoc gan, chu nha hang tu chon
export function useWorkingBranch(session: AdminSession) {
  const assigned = session.profile.branchId || "";
  const [branchId, setBranchId] = useState(assigned);
  const [branches, setBranches] = useState<{ id: string; name: string }[]>([]);

  useEffect(() => {
    if (assigned || session.profile.role !== "OWNER") return;
    const request = new AbortController();
    branchService.list(session.accessToken, request.signal)
      .then((list) => {
        setBranches(list.map((b) => ({ id: b.id, name: b.name })));
        setBranchId((current) => current || list[0]?.id || "");
      })
      .catch(() => setBranches([]));
    return () => request.abort();
  }, [assigned, session]);

  return { branchId, setBranchId, branches };
}

/** O chon chi nhanh (chi hien cho chu nha hang). */
interface Props {
  branchId: string;
  branches: { id: string; name: string }[];
  onChange: (branchId: string) => void;
}

// O chon chi nhanh tren man don hang / bep (chi chu nha hang thay)
export function BranchPicker({ branchId, branches, onChange }: Props) {
  if (branches.length === 0) return null;
  return (
    <label className="order-branch-picker">
      Chi nhánh
      <select value={branchId} onChange={(e) => onChange(e.target.value)}>
        {branches.map((b) => <option key={b.id} value={b.id}>{b.name}</option>)}
      </select>
    </label>
  );
}
