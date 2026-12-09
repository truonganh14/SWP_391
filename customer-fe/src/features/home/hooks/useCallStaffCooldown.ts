import { useEffect, useState } from "react";

/**
 * Thoi gian cho giua 2 lan goi nhan vien (UC-C04), dung chung cho nut "Goi nhan vien"
 * va nut "Thanh toan tien mat". Luu trong sessionStorage de F5 van giu dem nguoc.
 */
const STORAGE_KEY = "dineaura.callStaffCooldownUntil";
const listeners = new Set<() => void>();

const readUntil = () => {
  const value = Number(sessionStorage.getItem(STORAGE_KEY));
  return Number.isFinite(value) ? value : 0;
};

export const startCallStaffCooldown = (seconds: number) => {
  sessionStorage.setItem(STORAGE_KEY, String(Date.now() + seconds * 1000));
  listeners.forEach((listener) => listener());
};

const secondsLeft = () => Math.max(0, Math.ceil((readUntil() - Date.now()) / 1000));

export function useCallStaffCooldown() {
  const [remaining, setRemaining] = useState(secondsLeft);

  useEffect(() => {
    const update = () => setRemaining(secondsLeft());
    listeners.add(update);
    const timer = window.setInterval(update, 1000);
    return () => {
      listeners.delete(update);
      window.clearInterval(timer);
    };
  }, []);

  return remaining;
}
