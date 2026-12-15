export interface AdminProvince {
  code: number;
  name: string;
  wards?: AdminWard[];
}

export interface AdminWard {
  code: number;
  name: string;
  division_type?: string;
}

export interface VietnamBank {
  bin?: string;
  name: string;
  shortName?: string;
}

const PROVINCES_URL = "https://provinces.open-api.vn/api/v2/p/";
const BANKS_URL = "https://api.vietqr.io/v2/banks";
const CACHE_MAX_AGE = 30 * 24 * 60 * 60 * 1000;

async function getJson<T>(url: string): Promise<T> {
  const cacheKey = `dineaura:branch-catalog:${url}`;
  let cached: { savedAt: number; data: T } | undefined;
  try {
    const raw = localStorage.getItem(cacheKey);
    if (raw) cached = JSON.parse(raw) as { savedAt: number; data: T };
    if (cached && Date.now() - cached.savedAt < CACHE_MAX_AGE) return cached.data;
  } catch {
    cached = undefined;
  }

  try {
    const response = await fetch(url, { signal: AbortSignal.timeout(10_000) });
    if (!response.ok) throw new Error("Không thể tải danh mục. Vui lòng thử lại.");
    const data = await response.json() as T;
    try { localStorage.setItem(cacheKey, JSON.stringify({ savedAt: Date.now(), data })); } catch { /* Cache is optional. */ }
    return data;
  } catch (error) {
    if (cached) return cached.data;
    throw error;
  }
}

export async function listVietnamProvinces(): Promise<AdminProvince[]> {
  return getJson<AdminProvince[]>(PROVINCES_URL);
}

export async function listProvinceWards(provinceCode: number): Promise<AdminWard[]> {
  const province = await getJson<AdminProvince>(`${PROVINCES_URL}${provinceCode}/?depth=2`);
  return province.wards ?? [];
}

export async function listVietnamBanks(): Promise<VietnamBank[]> {
  const response = await getJson<{ data?: VietnamBank[] }>(BANKS_URL);
  return (response.data ?? [])
    .filter((bank) => bank.name)
    .sort((a, b) => (a.shortName ?? a.name).localeCompare(b.shortName ?? b.name, "vi"));
}
