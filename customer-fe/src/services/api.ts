import axios, { type AxiosRequestConfig, type AxiosResponse, AxiosError } from "axios";

const CUSTOMER_AUTH_STORAGE_KEY = "dineaura.customerAuth";
const CUSTOMER_AUTH_CHANGED_EVENT = "dineaura:customer-auth-changed";

const rawApiBaseUrl = (import.meta.env.VITE_APP_API || "http://localhost:3000/api").replace(/\/$/, "");
const apiBaseUrl = rawApiBaseUrl.endsWith("/api") ? rawApiBaseUrl : rawApiBaseUrl + "/api";

// Create Axios instance with custom base configuration
export const apiClient = axios.create({
  baseURL: apiBaseUrl,
  timeout: 15000,
  headers: {
    "Content-Type": "application/json",
  },
});

const readCustomerAccessToken = () => {
  try {
    const raw = localStorage.getItem(CUSTOMER_AUTH_STORAGE_KEY);
    if (!raw) return "";
    const parsed = JSON.parse(raw) as { accessToken?: string };
    return parsed.accessToken || "";
  } catch {
    return "";
  }
};

// Request Interceptor: Automatically inject Bearer Token from localStorage
apiClient.interceptors.request.use(
  (config) => {
    const isCustomerApi = config.url?.includes("/customer/");
    const isCustomerAuthApi = config.url?.includes("/customer/auth/");
    const token = isCustomerApi ? readCustomerAccessToken() : localStorage.getItem("token");

    if (token && config.headers && (!isCustomerApi || !isCustomerAuthApi)) {
      config.headers.Authorization = "Bearer " + token;
    }
    return config;
  },
  (error) => {
    return Promise.reject(error);
  }
);

// Response Interceptor: Standardize responses and handle errors globally
apiClient.interceptors.response.use(
  (response: AxiosResponse) => {
    // If the backend returns a custom error code inside successful HTTP response
    if (response.data && response.data.code && (+response.data.code < 200 || +response.data.code >= 300)) {
      return Promise.reject(response.data);
    }
    return response;
  },
  (error: AxiosError) => {
    const status = error.response?.status;
    const isCustomerApi = error.config?.url?.includes("/customer/");

    // Handle Unauthorized or Forbidden access
    if ((status === 401 || status === 403) && isCustomerApi) {
      localStorage.removeItem(CUSTOMER_AUTH_STORAGE_KEY);
      window.dispatchEvent(new Event(CUSTOMER_AUTH_CHANGED_EVENT));
    }

    if ((status === 401 || status === 403) && !isCustomerApi) {
      const isLoginPage = window.location.pathname.includes("/login");
      if (!isLoginPage) {
        localStorage.removeItem("token");
        localStorage.removeItem("role");
        window.location.href = "/login";
      }
    }
    return Promise.reject(error);
  }
);

// Helper function wrapper for clean and typed API requests
export default async function request<T = unknown>(options: AxiosRequestConfig): Promise<T> {
  const response = await apiClient(options);
  return response.data;
}
