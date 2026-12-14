import { days } from "./branch";
import type { Branch, BranchChanges, OpeningHour } from "./branch";

export interface BranchDraft {
  name: string;
  address: string;
  addressDetail: string;
  provinceCode: string;
  provinceName: string;
  wardCode: string;
  wardName: string;
  phone: string;
  hours: (OpeningHour & { enabled: boolean })[];
  useBank: boolean;
  bankName: string;
  accountName: string;
  accountNumber: string;
}

const normalizeTime = (time: string) => time.padStart(5, "0");

function parseAddress(address: string) {
  const parts = address.split(",").map((part) => part.trim()).filter(Boolean);
  if (parts.length < 3) return { detail: address, wardName: "", provinceName: "" };
  return {
    detail: parts.slice(0, -2).join(", "),
    wardName: parts.at(-2) ?? "",
    provinceName: parts.at(-1) ?? "",
  };
}

export function branchDraft(branch?: Branch): BranchDraft {
  const parsedAddress = parseAddress(branch?.address ?? "");
  return {
    name: branch?.name ?? "",
    address: branch?.address ?? "",
    addressDetail: parsedAddress.detail,
    provinceCode: "",
    provinceName: parsedAddress.provinceName,
    wardCode: "",
    wardName: parsedAddress.wardName,
    phone: branch?.phone ?? "",
    hours: days.map(([dayOfWeek]) => {
      const hour = branch?.openningHours?.find((entry) => entry.dayOfWeek === dayOfWeek);
      return {
        dayOfWeek, enabled: branch ? Boolean(hour) : dayOfWeek !== "Sunday",
        openTime: hour?.openTime ? normalizeTime(hour.openTime) : "09:00",
        closeTime: hour?.closeTime ? normalizeTime(hour.closeTime) : "18:00",
      };
    }),
    useBank: false,
    bankName: branch?.customBankAccount?.bankName ?? "",
    accountName: branch?.customBankAccount?.accountName ?? "",
    accountNumber: "",
  };
}

function enabledHours(draft: BranchDraft) {
  return draft.hours.filter(({ enabled }) => enabled).map(({ dayOfWeek, openTime, closeTime }) =>
    ({ dayOfWeek, openTime, closeTime }));
}

export function prepareBranch(draft: BranchDraft, saved?: BranchDraft) {
  const changes: BranchChanges = {};
  const errors: Partial<Record<keyof BranchDraft, string>> = {};
  const labels = { name: "tên chi nhánh", phone: "số điện thoại" };
  for (const key of ["name", "phone"] as const) {
    const value = draft[key].trim();
    if (saved && saved[key].trim() === value) continue;
    if (!value) errors[key] = `Vui lòng nhập ${labels[key]}.`;
    else if (key === "phone" && !/^\+?[0-9](?:[0-9 .()-]*[0-9])?$/.test(value)) {
      errors.phone = "Số điện thoại không đúng định dạng.";
    }
    changes[key] = value;
  }

  const addressChanged = !saved
    || draft.addressDetail.trim() !== saved.addressDetail.trim()
    || draft.provinceName !== saved.provinceName
    || draft.wardName !== saved.wardName;
  if (addressChanged) {
    if (!draft.provinceCode) errors.provinceCode = "Vui lòng chọn tỉnh/thành phố.";
    if (!draft.wardCode) errors.wardCode = "Vui lòng chọn xã/phường.";
    if (!draft.addressDetail.trim()) errors.addressDetail = "Vui lòng nhập địa chỉ chi tiết.";
    if (draft.provinceCode && draft.wardCode && draft.addressDetail.trim()) {
      changes.address = [draft.addressDetail.trim(), draft.wardName, draft.provinceName].join(", ");
    }
  }

  const hours = enabledHours(draft);
  if (!saved || JSON.stringify(hours) !== JSON.stringify(enabledHours(saved))) {
    const time = /^(?:[01][0-9]|2[0-3]):[0-5][0-9]$/;
    const invalid = hours.find(({ openTime, closeTime }) =>
      !time.test(openTime) || !time.test(closeTime) || closeTime <= openTime);
    if (!hours.length) errors.hours = "Vui lòng chọn ít nhất một ngày hoạt động.";
    else if (invalid) errors.hours = `${days.find(([day]) => day === invalid.dayOfWeek)?.[1]} cần có giờ đóng cửa sau giờ mở cửa.`;
    changes.openningHours = hours;
  }

  if (draft.useBank) {
    const bank: NonNullable<BranchChanges["customBankAccount"]> = {};
    const bankLabels = { bankName: "tên ngân hàng", accountName: "tên chủ tài khoản", accountNumber: "số tài khoản" };
    for (const key of ["bankName", "accountName", "accountNumber"] as const) {
      const value = draft[key].trim();
      if (saved && saved[key].trim() === value) continue;
      if (!value) errors[key] = `Vui lòng nhập ${bankLabels[key]}.`;
      bank[key] = value;
    }
    if (Object.keys(bank).length) changes.customBankAccount = bank;
  }

  return { changes, errors, dirty: Object.keys(changes).length > 0 };
}

export type BranchFilter = "all" | "active" | "inactive";
const searchKey = (value: string) => value.normalize("NFD").replace(/\p{M}/gu, "").toLowerCase().replaceAll("đ", "d");

export function filterBranches<T>(branches: Branch<T>[], query: string, filter: BranchFilter) {
  const key = searchKey(query.trim());
  return branches.filter((branch) =>
    (filter === "all" || (branch.isActive === true) === (filter === "active"))
    && [branch.name, branch.address].some((value) => value && searchKey(value).includes(key)));
}
