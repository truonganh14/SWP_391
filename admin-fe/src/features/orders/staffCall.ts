// WF4 (BR4-26) - Doc su kien "staff:call" (backend: customer/CustomerService.callStaff).

export interface StaffCallEvent {
  table?: { id?: string; name?: string };
  requestType?: string;
  note?: string | null;
}

export interface StaffCall {
  key: string;
  tableName: string;
  request: string;
  note: string;
  isCash: boolean;
  calledAt: string;
}

const requestLabels: Record<string, string> = {
  WET_TISSUES: "Cần khăn ướt",
  REFILL_WATER: "Cần thêm nước",
  GENERAL_ASSISTANCE: "Cần hỗ trợ",
  CASH_PAYMENT: "Muốn trả tiền mặt",
};

/** Them cuoc goi moi len dau; cung ban goi lai cung yeu cau thi chi cap nhat gio. */
export function addStaffCall(calls: StaffCall[], event: StaffCallEvent, calledAt: string): StaffCall[] {
  const requestType = event.requestType ?? "GENERAL_ASSISTANCE";
  const isCash = requestType === "CASH_PAYMENT";
  // Voi tien mat, note chi la ten khach nen khong dua vao khoa.
  const note = event.note?.trim() ?? "";
  const key = [event.table?.id ?? "", requestType, isCash ? "" : note].join("|");
  const call = {
    key, note, isCash, calledAt,
    tableName: event.table?.name || "?",
    request: requestLabels[requestType] ?? requestLabels.GENERAL_ASSISTANCE,
  };
  return [call, ...calls.filter((item) => item.key !== key)];
}
