// Axios dung chung cho moi API cua khach (/api/customer/...).
// - Tu gan guest token (luu o localStorage khi khach vao ban).
// - Token het han (401/403): xoa phien khach, man hinh quay ve buoc nhap ten.
import axios, { AxiosError } from "axios";

const CUSTOMER_AUTH_STORAGE_KEY = "dineaura.customerAuth";
const CUSTOMER_AUTH_CHANGED_EVENT = "dineaura:customer-auth-changed";

const rawApiBaseUrl = (import.meta.env.VITE_APP_API || "http://localhost:3800/api").replace(/\/$/, "");
const apiBaseUrl = rawApiBaseUrl.endsWith("/api") ? rawApiBaseUrl : rawApiBaseUrl + "/api";

export const apiClient = axios.create({
  baseURL: apiBaseUrl,
  timeout: 15000,
  headers: { "Content-Type": "application/json" },
});

// Lay guest token dang luu de gan vao API
const readGuestToken = () => {
  try {
    const raw = localStorage.getItem(CUSTOMER_AUTH_STORAGE_KEY);
    return raw ? (JSON.parse(raw) as { accessToken?: string }).accessToken || "" : "";
  } catch {
    return "";
  }
};

apiClient.interceptors.request.use((config) => {
  const token = readGuestToken();
  // API tao khach (/customer/auth/...) chua can token.
  if (token && !config.url?.includes("/customer/auth/")) {
    config.headers.Authorization = "Bearer " + token;
  }
  return config;
});

apiClient.interceptors.response.use(
  (response) => response,
  (error: AxiosError) => {
    const status = error.response?.status;
    if (status === 401 || status === 403) {
      localStorage.removeItem(CUSTOMER_AUTH_STORAGE_KEY);
      window.dispatchEvent(new Event(CUSTOMER_AUTH_CHANGED_EVENT));
    }
    return Promise.reject(error);
  },
);
