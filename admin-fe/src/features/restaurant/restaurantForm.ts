import type { RestaurantChanges, RestaurantProfile } from "./api/restaurant";

export function validateRestaurantName(value: string) {
  const length = value.trim().length;
  if (!length) return "Vui lòng nhập tên nhà hàng.";
  if (length < 2 || length > 100) return "Tên nhà hàng phải có từ 2 đến 100 ký tự.";
  return "";
}

export function validateTaxRate(value: string) {
  const rate = Number(value.replace(",", "."));
  if (!/^\d+(?:[.,]\d+)?$/.test(value) || rate < 0 || rate > 100) {
    return "Nhập thuế suất từ 0 đến 100%.";
  }
  return /^\d+(?:[.,](?:0+|50*))?$/.test(value) ? "" : "Thuế suất phải theo bước 0,5%.";
}

export function settingsDraft(profile: RestaurantProfile) {
  return {
    name: profile.name,
    taxRate: profile.settings?.taxRate?.toString() ?? "",
    currency: profile.settings?.currency ?? "",
    timezone: profile.settings?.timezone ?? "",
  };
}

export type SettingsDraft = ReturnType<typeof settingsDraft>;

export function changedDraftFields(saved: SettingsDraft, draft: SettingsDraft): Partial<SettingsDraft> {
  const fields: Partial<SettingsDraft> = {};
  for (const key of Object.keys(saved) as (keyof SettingsDraft)[]) {
    if (draft[key] !== saved[key]) fields[key] = draft[key];
  }
  return fields;
}

export function settingsChanges(saved: SettingsDraft, draft: SettingsDraft): RestaurantChanges {
  const changes: RestaurantChanges = {};
  const settings: NonNullable<RestaurantChanges["settings"]> = {};
  if (draft.name.trim() !== saved.name.trim()) changes.name = draft.name.trim();
  const taxRate = draft.taxRate.replace(",", ".");
  if (draft.taxRate !== saved.taxRate && (saved.taxRate === "" || Number(taxRate) !== Number(saved.taxRate))) {
    settings.taxRate = Number(taxRate);
  }
  if (draft.currency !== saved.currency) settings.currency = draft.currency;
  if (draft.timezone !== saved.timezone) settings.timezone = draft.timezone;
  if (Object.keys(settings).length) changes.settings = settings;
  return changes;
}

export const invoiceSubtotal = 200_000;

export function sampleInvoiceTax(rate: number) {
  return Math.round(invoiceSubtotal * rate / 100);
}
