import { useEffect, useState } from "react";

export const passwordHint = "Mật khẩu 8-72 ký tự, có cả chữ và số.";

/** Kiem tra giong backend (AuthRequests.PASSWORD_RULE). Tra ve loi hoac chuoi rong. */
export function passwordProblem(password: string, confirm: string) {
  if (password.length < 8 || password.length > 72 || !/[A-Za-z]/.test(password) || !/[0-9]/.test(password)) {
    return passwordHint;
  }
  if (password !== confirm) return "Mật khẩu nhập lại không khớp.";
  return "";
}

/** Dem nguoc truoc khi cho gui lai OTP (backend chan gui lai trong 60 giay). */
export function useCooldown(initial = 0) {
  const [seconds, setSeconds] = useState(initial);
  useEffect(() => {
    if (seconds <= 0) return;
    const timer = window.setTimeout(() => setSeconds((s) => s - 1), 1000);
    return () => window.clearTimeout(timer);
  }, [seconds]);
  return [seconds, () => setSeconds(60)] as const;
}
