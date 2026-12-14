import type { Plan } from "@/features/admin/AdminPlansPage";
import { rightNames } from "@/features/admin/AdminPlansPage";
import { formatDate, formatMoney, useAdminData } from "@/features/admin/adminApi";
import type { RestaurantProfile } from "@/features/restaurant/restaurant";

type OwnerPlan = Omit<Plan, "restaurantCount"> & { isCurrent: boolean };
type Props = { token: string; restaurant: RestaurantProfile; onExpired: () => void };

/** WF1: OWNER xem cac goi dich vu ADMIN dang ban va goi cua nha hang. Mua/gia han: lien he ADMIN (spec muc 2.2). */
export default function SubscriptionPage({ token, restaurant, onExpired }: Props) {
  const plans = useAdminData<{ data: OwnerPlan[] }>("/api/plans", token, onExpired);
  const list = plans.data?.data ?? [];
  const current = list.find((p) => p.isCurrent);
  const expire = restaurant.subscriptionExpireTime;
  const expired = !!expire && new Date(expire).getTime() < Date.now();

  return (
    <section className="wf1-page">
      <header className="wf1-header">
        <div><h1>Gói dịch vụ</h1><p>Gói của nhà hàng {restaurant.name} và các gói đang bán.</p></div>
      </header>
      <article className="surface wf1-plan">
        <header>
          <h2>Gói hiện tại</h2>
          {restaurant.subscriptionId && (
            <span className={`pill ${expired ? "status-inactive" : "status-active"}`}>{expired ? "Hết hạn" : "Còn hạn"}</span>
          )}
        </header>
        {restaurant.subscriptionId
          ? <p><strong>{current?.name ?? "Gói đã ngừng cung cấp"}</strong> · hết hạn {formatDate(expire)}</p>
          : <p className="panel-note">Nhà hàng chưa có gói dịch vụ.</p>}
        <p className="panel-note">Để mua hoặc gia hạn gói, vui lòng liên hệ quản trị viên DineAura để được kích hoạt.</p>
      </article>
      {plans.error && <p className="login-error" role="alert">{plans.error}</p>}
      {plans.loading && !plans.data && <p className="panel-note">Đang tải…</p>}
      {plans.data && list.length === 0 && <p className="panel-note">Hiện chưa có gói nào đang bán.</p>}
      <div className="wf1-plan-grid">
        {list.map((p) => (
          <article key={p.id} className={`surface wf1-plan ${p.isActive ? "" : "inactive"}`}>
            <header>
              <h2>{p.name}</h2>
              {p.isCurrent && <span className="pill status-active">Đang dùng</span>}
              {!p.isActive && <span className="pill status-inactive">Ngừng bán</span>}
            </header>
            {p.description && <p className="panel-note">{p.description}</p>}
            <p><strong>{p.numberOfBranch}</strong> chi nhánh</p>
            <ul className="wf1-list">
              {p.price.map((price) => (
                <li key={price.numberOfMonths}><span>{price.numberOfMonths} tháng</span><strong>{formatMoney(price.price)}</strong></li>
              ))}
            </ul>
            <div className="wf1-tags">
              {p.allowedRightKeys.map((key) => <span key={key} className="pill">{rightNames[key] ?? key}</span>)}
            </div>
          </article>
        ))}
      </div>
    </section>
  );
}
