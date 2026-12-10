import axios, { AxiosError, type AxiosRequestConfig, type AxiosResponse } from "axios";

const CUSTOMER_AUTH_STORAGE_KEY = "dineaura.customerAuth";
const CUSTOMER_AUTH_CHANGED_EVENT = "dineaura:customer-auth-changed";

const rawApiBaseUrl = import.meta.env.VITE_WF5_DEV_PROXY === "true"
  ? "/api"
  : (import.meta.env.VITE_APP_API || "http://localhost:3000/api").replace(/\/$/, "");
const apiBaseUrl = rawApiBaseUrl.endsWith("/api") ? rawApiBaseUrl : rawApiBaseUrl + "/api";

interface CustomRequestConfig extends AxiosRequestConfig {
  _retry?: boolean;
}

export const instanceAxios = axios.create({
  baseURL: apiBaseUrl,
  timeout: 30000,
  headers: {
    "Content-Type": "application/json",
  },
});

const UNAUTHORIZED_STATUS = [401, 403];

let isRefreshing = false;
let failedQueue: Array<{
  resolve: (token: string | null) => void;
  reject: (err: unknown) => void;
}> = [];

const processQueue = (error: unknown, token: string | null = null) => {
  failedQueue.forEach((prom) => {
    if (error) {
      prom.reject(error);
    } else {
      prom.resolve(token);
    }
  });
  failedQueue = [];
};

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

instanceAxios.interceptors.request.use(
  (config) => {
    const isCustomerApi = config.url?.includes("/customer/");
    const isCustomerAuthApi = config.url?.includes("/customer/auth/");
    const token = isCustomerApi ? readCustomerAccessToken() : localStorage.getItem("token");
    if (token && config.headers && (!isCustomerApi || !isCustomerAuthApi)) {
      config.headers.Authorization = "Bearer " + token;
    }
    return config;
  },
  (error) => Promise.reject(error)
);

instanceAxios.interceptors.response.use(
  (response: AxiosResponse) => {
    if (response.data?.code && (+response.data.code < 200 || +response.data.code >= 300)) {
      return Promise.reject(response);
    }
    return response;
  },
  async (error: AxiosError<unknown>) => {
    const originalRequest = error.config as CustomRequestConfig | undefined;
    const status = error.response?.status;
    const isCustomerApi = originalRequest?.url?.includes("/customer/");

    if (UNAUTHORIZED_STATUS.includes(Number(status)) && isCustomerApi) {
      localStorage.removeItem(CUSTOMER_AUTH_STORAGE_KEY);
      window.dispatchEvent(new Event(CUSTOMER_AUTH_CHANGED_EVENT));
    }

    if (UNAUTHORIZED_STATUS.includes(Number(status)) && originalRequest && !originalRequest._retry && !isCustomerApi) {
      if (isRefreshing) {
        return new Promise<string | null>((resolve, reject) => {
          failedQueue.push({ resolve, reject });
        })
          .then((token) => {
            if (originalRequest.headers) {
              originalRequest.headers.Authorization = `Bearer ${token}`;
            }
            return instanceAxios(originalRequest);
          })
          .catch((err) => Promise.reject(err));
      }

      originalRequest._retry = true;
      isRefreshing = true;

      try {
        const refreshToken = localStorage.getItem("refreshToken");
        if (!refreshToken) {
          throw new Error("No refresh token available");
        }

        const res = await axios({
          url: `${apiBaseUrl}/auth/refresh`,
          method: "POST",
          data: { refreshToken },
        });

        const newToken = res.data?.token || res.data?.data?.token;
        const newRefreshToken = res.data?.refreshToken || res.data?.data?.refreshToken;

        if (!newToken) {
          throw new Error("Refresh token response did not contain a new token");
        }

        localStorage.setItem("token", newToken);
        if (newRefreshToken) {
          localStorage.setItem("refreshToken", newRefreshToken);
        }

        processQueue(null, newToken);

        if (originalRequest.headers) {
          originalRequest.headers.Authorization = `Bearer ${newToken}`;
        }
        return instanceAxios(originalRequest);
      } catch (err) {
        processQueue(err, null);
        
        localStorage.removeItem("token");
        localStorage.removeItem("refreshToken");
        localStorage.removeItem("role");

        if (!window.location.pathname.includes("/login")) {
          window.location.href = "/login";
        }
        return Promise.reject(error);
      } finally {
        isRefreshing = false;
      }
    }

    return Promise.reject(error);
  }
);

export default function request<T = unknown>(options: AxiosRequestConfig): Promise<T> {
  return instanceAxios(options).then((res) => res.data as T);
}
