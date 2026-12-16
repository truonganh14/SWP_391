import { Building2, CalendarClock, CalendarDays, Check, CreditCard } from "lucide-react";
import type { LucideIcon } from "lucide-react";
import { createElement as h, useEffect, useState } from "react";
import type { ButtonHTMLAttributes, FormEvent } from "react";
import {
  activateRestaurantTrial, beginSubscriptionPayment, getOwnedRestaurant, getOwnerPlans,
  getSubscriptionPayments, restaurantErrorMessage,
} from "./restaurant";
import type { OwnerPlans, RestaurantProfile, ServicePlan, SubscriptionPayments } from "./restaurant";
import "./ownerSubscription.css";

const dateFormat = new Intl.DateTimeFormat("vi-VN", {
  dateStyle: "medium", timeStyle: "short", timeZone: "Asia/Ho_Chi_Minh",
});
const priceFormat = new Intl.NumberFormat("vi-VN", { style: "currency", currency: "VND" });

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

interface SubscriptionPageProps {
  profile: RestaurantProfile;
  token: string;
  onActivated: (profile: RestaurantProfile) => void;
}

async function activateTrial(
  token: string, onActivated: SubscriptionPageProps["onActivated"],
  setBusy: (value: boolean) => void, setError: (value: string) => void,
) {
  setBusy(true);
  setError("");
  try {
    onActivated(await activateRestaurantTrial(token, AbortSignal.timeout(12_000)));
  } catch (error) {
    setError(restaurantErrorMessage(error));
  } finally {
    setBusy(false);
  }
}

type PlansState = { data?: OwnerPlans; error?: string };

async function loadPlans(token: string, signal: AbortSignal, setState: (state: PlansState) => void) {
  setState({});
  try {
    const data = await getOwnerPlans(token, signal);
    if (!signal.aborted) setState({ data });
  } catch (error) {
    if (!signal.aborted) setState({ error: restaurantErrorMessage(error) });
  }
}

function startLoadingPlans(token: string, setState: (state: PlansState) => void) {
  const controller = new AbortController();
  void loadPlans(token, controller.signal, setState);
  return controller.abort.bind(controller);
}

const legacyFeatureLabels = new Map([
  ["Quan ly chi nhanh", "Quản lý chi nhánh"],
  ["Quan ly phong", "Quản lý khu vực"],
  ["Quan ly ban, ma QR", "Quản lý bàn và mã QR"],
  ["Quan ly thuc don", "Quản lý thực đơn"],
  ["Goi mon, man hinh bep", "Gọi món và màn hình bếp"],
  ["Thanh toan VietQR", "Thanh toán VietQR"],
  ["Bao cao doanh thu", "Báo cáo doanh thu"],
  ["manage_staff", "Quản lý nhân sự"],
  ["manage_category", "Quản lý danh mục món"],
  ["manage_report", "Báo cáo doanh thu"],
]);

function featureItem(feature: string) {
  return h("li", { key: feature }, h(Check, { size: 17, "aria-hidden": true }),
    legacyFeatureLabels.get(feature) ?? feature);
}

function priceItem(price: ServicePlan["price"][number]) {
  return h("li", { key: price.numberOfMonths }, h("span", null, price.numberOfMonths + " tháng"),
    h("strong", null, priceFormat.format(price.price)));
}

function termOption(term: ServicePlan["price"][number]) {
  return h("option", { key: term.numberOfMonths, value: term.numberOfMonths },
    term.numberOfMonths + " tháng · " + priceFormat.format(term.price));
}

type ChoosePlan = (planId: string, months: number) => void;

function chooseTerm(planId: string, choose: ChoosePlan, event: FormEvent<HTMLFormElement>) {
  event.preventDefault();
  choose(planId, Number(new FormData(event.currentTarget).get("months")));
}

function PlanCard({ plan, showPrices, choose, renewal }: {
  plan: ServicePlan; showPrices: boolean; choose?: ChoosePlan; renewal?: boolean;
}) {
  const payable = plan.price.filter(price => price.price > 0);
  const action = choose && payable.length > 0 && h("form", { className: "owner-subscription-order",
    onSubmit: chooseTerm.bind(null, plan.id, choose) },
  h("label", null, "Kỳ thanh toán", h("select", { name: "months" }, payable.map(termOption))),
  h("button", { className: "button primary" }, renewal ? "Gia hạn gói" : "Đăng ký gói"));
  return h("article", { className: "surface owner-subscription-offer owner-subscription-plan-card" },
    h("header", { className: "owner-subscription-card-heading" },
      h("h3", null, plan.name),
      plan.branchLimit != null && h("span", { className: "owner-subscription-capacity" },
        h(Building2, { size: 15, "aria-hidden": true }), "Tối đa " + plan.branchLimit + " chi nhánh")),
    plan.description && h("p", null, plan.description),
    plan.features.length > 0 && h("div", { className: "owner-subscription-feature-list" },
      h("h4", null, "Tính năng bao gồm"),
      h("ul", { className: "owner-subscription-features" }, plan.features.map(featureItem))),
    showPrices && plan.price.length > 0 && h("div", null,
      h("h4", null, "Giá theo kỳ"), h("ul", { className: "owner-subscription-prices" }, plan.price.map(priceItem))),
    action);
}

function saleCard(choose: ChoosePlan | undefined, plan: ServicePlan) {
  return h(PlanCard, { key: plan.id, plan, showPrices: true, choose });
}

function PlanCatalog({ plans, choose, hasPaidPlan }: { plans: ServicePlan[]; choose?: ChoosePlan; hasPaidPlan: boolean }) {
  return h("section", { className: "owner-subscription-catalog", "aria-labelledby": "owner-subscription-catalog-title" },
    h("h2", { id: "owner-subscription-catalog-title" }, hasPaidPlan ? "Các gói khác" : "Gói đang bán"),
    plans.length > 0
      ? h("div", { className: "owner-subscription-grid" }, plans.map(saleCard.bind(null, choose)))
      : h("div", { className: "surface owner-subscription-empty" },
        h(CreditCard, { size: 21, "aria-hidden": true }),
        h("p", null, hasPaidPlan ? "Hiện chưa có gói khác đang mở bán." : "Hiện chưa có gói trả phí nào đang mở bán.")));
}

type BillingState = { data?: SubscriptionPayments; busy?: boolean; error?: string };

async function refreshBilling(token: string, setBilling: (state: BillingState) => void,
  onActivated?: SubscriptionPageProps["onActivated"]) {
  try {
    const data = await getSubscriptionPayments(token);
    setBilling({ data });
    if (onActivated) {
      const profile = await getOwnedRestaurant(token, AbortSignal.timeout(12_000));
      if (profile) onActivated(profile);
    }
  } catch (error) {
    setBilling({ error: restaurantErrorMessage(error) });
  }
}

function loadBilling(token: string, setBilling: (state: BillingState) => void) {
  void refreshBilling(token, setBilling);
}

async function createCheckout(token: string, data: SubscriptionPayments,
  setBilling: (state: BillingState) => void, planId: string, months: number) {
  setBilling({ data, busy: true });
  try {
    const pending = await beginSubscriptionPayment(token, planId, months);
    setBilling({ data: { ...data, pending } });
  } catch (error) {
    setBilling({ data, error: restaurantErrorMessage(error) });
  }
}

function historyItem(item: SubscriptionPayments["history"][number]) {
  return h("li", { key: item.code }, h("strong", null, item.planName),
    " · " + priceFormat.format(item.amount) + " · " + formatDate(item.paidAt));
}

function BillingPanel({ billing, refresh }: { billing: BillingState; refresh: () => void }) {
  const pending = billing.data?.pending;
  const history = billing.data?.history;
  return h("section", { className: "surface owner-subscription-offer" },
    pending && h("div", { className: "owner-subscription-offer-payment" },
      h("h2", null, "Chờ chuyển khoản"),
      h("p", null, pending.planName + " · " + pending.months + " tháng"),
      h("p", null, "Số tiền " + priceFormat.format(pending.amount)),
      h("p", null, "Nội dung chuyển khoản " + pending.code),
      h("img", { src: pending.qrUrl, width: 220, alt: "VietQR thanh toán gói dịch vụ" }),
      h("p", null, "Gói được kích hoạt sau khi Casso xác nhận chuyển khoản.")),
    billing.error && h("p", { role: "alert" }, billing.error),
    h<ButtonHTMLAttributes<HTMLButtonElement>, HTMLButtonElement>("button",
      { type: "button", className: "button", disabled: billing.busy, onClick: refresh }, "Kiểm tra thanh toán"),
    h("h2", null, "Lịch sử thanh toán"),
    history && (history.length > 0
      ? h("ul", { className: "owner-subscription-features" }, [...history].reverse().map(historyItem))
      : h("p", null, "Chưa có giao dịch thanh toán gói.")));
}

function OwnerSubscriptionContent({ profile, token, onActivated }: SubscriptionPageProps) {
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState("");
  const [plans, setPlans] = useState<PlansState>({});
  const [attempt, setAttempt] = useState(0);
  const [billing, setBilling] = useState<BillingState>({});
  useEffect(startLoadingPlans.bind(null, token, setPlans), [token, attempt]);
  useEffect(loadBilling.bind(null, token, setBilling), [token]);
  const status = subscriptionStatus(profile);
  const canActivate = !profile.subscriptionId && !profile.usedTrial && profile.status !== "inactive"
    && !profile.subscriptionPurchasedDate && !profile.subscriptionExpireTime && !billing.data?.pending;
  const choose = billing.data && !billing.data.pending && !billing.busy && !busy && profile.status !== "inactive"
    ? createCheckout.bind(null, token, billing.data, setBilling) : undefined;
  const header = h("header", { className: "owner-subscription-heading" },
    h("h1", { id: "owner-subscription-title" }, "Gói dịch vụ"),
    h("p", null, profile.name));
  const plan = h("section", { className: "owner-subscription-plan", "aria-label": "Gói hiện tại" },
    h("div", { className: "owner-subscription-plan-summary" },
      h("span", { className: "owner-subscription-plan-icon" }, h(CreditCard, { size: 24, "aria-hidden": true })),
      h("div", null, h("h2", null, "Gói hiện tại"),
        h("p", { className: "owner-subscription-code" },
          plans.data?.current?.name ?? (profile.subscriptionId
            ? "Mã gói " + profile.subscriptionId : "Nhà hàng chưa được cấp gói")))),
    h("span", { className: "owner-subscription-status", "data-tone": status.tone }, status.label));
  const metrics = h("dl", { className: "owner-subscription-metrics" },
    detail(CalendarDays, "Ngày đăng ký", formatDate(profile.subscriptionPurchasedDate)),
    detail(CalendarClock, "Ngày hết hạn", formatDate(profile.subscriptionExpireTime)),
    detail(Building2, "Số suất chi nhánh đã dùng", profile.numberOfBranches ?? "Chưa có thông tin"));
  const trial = canActivate && h("section", { className: "surface owner-subscription-trial" },
    h("span", { className: "owner-subscription-trial-icon" }, h(CalendarClock, { size: 26, "aria-hidden": true })),
    h("div", { className: "owner-subscription-trial-copy" }, h("h2", null, "Dùng thử miễn phí 10 ngày"),
      h("p", null, "Thời gian dùng thử bắt đầu khi bạn kích hoạt."),
      error && h("p", { role: "alert" }, error)),
    h<ButtonHTMLAttributes<HTMLButtonElement>, HTMLButtonElement>("button",
    { className: "button primary owner-subscription-trial-button", type: "button", disabled: busy || billing.busy,
      onClick: activateTrial.bind(null, token, onActivated, setBusy, setError) },
    busy ? "Đang kích hoạt…" : "Kích hoạt dùng thử"));
  const current = plans.data?.current && h(PlanCard, { plan: plans.data.current, showPrices: !plans.data.trial,
    choose: plans.data.trial ? undefined : choose, renewal: true });
  const hasPaidPlan = Boolean(profile.subscriptionId) && !plans.data?.trial;
  const catalog = plans.data && h(PlanCatalog, { plans: plans.data.available, hasPaidPlan,
    choose: hasPaidPlan ? undefined : choose });
  const feedback = plans.error
    ? h("div", null, h("p", { role: "alert" }, plans.error),
      h<ButtonHTMLAttributes<HTMLButtonElement>, HTMLButtonElement>("button",
        { type: "button", className: "button", onClick: setAttempt.bind(null, attempt + 1) }, "Thử lại"))
    : !plans.data && h("p", { role: "status" }, "Đang tải gói dịch vụ…");
  return h("section", { className: "owner-subscription", "aria-labelledby": "owner-subscription-title" },
    header, plan, profile.subscriptionId && metrics, trial, feedback, current, catalog,
    h(BillingPanel, { billing, refresh: refreshBilling.bind(null, token, setBilling, onActivated) }));
}

export default function OwnerSubscriptionPage(props: SubscriptionPageProps) {
  return h(OwnerSubscriptionContent, { ...props, key: props.profile.subscriptionId ?? "no-plan" });
}
