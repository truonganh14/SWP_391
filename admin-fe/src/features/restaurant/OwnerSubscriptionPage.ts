import { Building2, CalendarClock, CalendarDays, CircleHelp, CreditCard } from "lucide-react";
import type { LucideIcon } from "lucide-react";
import { createElement as h } from "react";
import type { RestaurantProfile } from "./restaurant";
import "./ownerSubscription.css";

const dateFormat = new Intl.DateTimeFormat("vi-VN", {
  dateStyle: "medium", timeStyle: "short", timeZone: "Asia/Ho_Chi_Minh",
});

function formatDate(value?: string | null) {
  const date = new Date(value ?? "");
  return Number.isFinite(date.getTime()) ? dateFormat.format(date) : "Chưa có thông tin";
}

function subscriptionStatus(profile: RestaurantProfile) {
  if (!profile.subscriptionId) return { label: "Chưa có gói", tone: "neutral" };
  const expires = Date.parse(profile.subscriptionExpireTime ?? "");
  if (!Number.isFinite(expires)) return { label: "Chưa rõ thời hạn", tone: "neutral" };
  return expires <= Date.now()
    ? { label: "Đã hết hạn", tone: "expired" }
    : { label: "Còn hạn", tone: "active" };
}

function detail(Icon: LucideIcon, label: string, value: string | number) {
  return h("div", { className: "surface owner-subscription-metric" },
    h("dt", null, h(Icon, { size: 18, "aria-hidden": true }), label),
    h("dd", null, value));
}

export default function OwnerSubscriptionPage({ profile }: { profile: RestaurantProfile }) {
  const status = subscriptionStatus(profile);
  const header = h("header", { className: "owner-subscription-heading" },
    h("h1", { id: "owner-subscription-title" }, "Gói dịch vụ"),
    h("p", null, profile.name));
  const plan = h("section", { className: "owner-subscription-plan", "aria-label": "Gói hiện tại" },
    h("div", { className: "owner-subscription-plan-summary" },
      h("span", { className: "owner-subscription-plan-icon" }, h(CreditCard, { size: 24, "aria-hidden": true })),
      h("div", null, h("h2", null, "Gói hiện tại"),
        h("p", { className: "owner-subscription-code" },
          profile.subscriptionId ? "Mã gói " + profile.subscriptionId : "Nhà hàng chưa được cấp gói"))),
    h("span", { className: "owner-subscription-status", "data-tone": status.tone }, status.label));
  const metrics = h("dl", { className: "owner-subscription-metrics" },
    detail(CalendarDays, "Ngày đăng ký", formatDate(profile.subscriptionPurchasedDate)),
    detail(CalendarClock, "Ngày hết hạn", formatDate(profile.subscriptionExpireTime)),
    detail(Building2, "Số suất chi nhánh đã dùng", profile.numberOfBranches ?? "Chưa có thông tin"));
  const support = h("aside", { className: "surface owner-subscription-support" },
    h(CircleHelp, { size: 21, "aria-hidden": true }),
    h("div", null, h("h2", null, "Kích hoạt và gia hạn"),
      h("p", null, "Liên hệ quản trị viên để kích hoạt hoặc gia hạn gói.")));
  return h("section", { className: "owner-subscription", "aria-labelledby": "owner-subscription-title" },
    header, plan, metrics, support);
}
