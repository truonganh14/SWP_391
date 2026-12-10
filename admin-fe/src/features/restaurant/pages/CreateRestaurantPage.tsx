import { ArrowRight, ChartNoAxesCombined, Info, LoaderCircle, SquareMenu, Store, UtensilsCrossed } from "lucide-react";
import { useEffect, useRef, useState } from "react";
import type { FormEvent } from "react";
import {
  createRestaurant, getOwnedRestaurant, RestaurantApiError, restaurantErrorMessage,
} from "../api/restaurant";
import type { RestaurantProfile } from "../api/restaurant";
import { validateRestaurantName } from "../restaurantForm";

interface Props {
  token: string;
  onCreated: (profile: RestaurantProfile) => void;
  onExisting: (profile: RestaurantProfile) => void;
  onExpired: () => void;
}

const benefits = [
  { icon: Store, label: "Thiết lập nhà hàng trong tích tắc." },
  { icon: SquareMenu, label: "Quản lý thực đơn linh hoạt." },
  { icon: ChartNoAxesCombined, label: "Theo dõi doanh thu và đơn hàng." },
];

function Brand() {
  return <div className="onboarding-brand"><span><UtensilsCrossed size={25} /></span><strong>DineAura</strong></div>;
}

export default function CreateRestaurantPage({ token, onCreated, onExisting, onExpired }: Props) {
  const [name, setName] = useState("");
  const [fieldError, setFieldError] = useState("");
  const [error, setError] = useState("");
  const [pending, setPending] = useState(false);
  const request = useRef<AbortController>(null);
  const input = useRef<HTMLInputElement>(null);

  useEffect(() => {
    document.title = "Tạo nhà hàng mới | DineAura";
    return () => request.current?.abort();
  }, []);

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (request.current) return;
    setError("");
    const validation = validateRestaurantName(name);
    setFieldError(validation);
    if (validation) {
      input.current?.focus();
      return;
    }
    const controller = new AbortController();
    request.current = controller;
    setPending(true);
    try {
      let profile: RestaurantProfile;
      try {
        profile = await createRestaurant(token, name.trim(), controller.signal);
      } catch (failure) {
        if (!(failure instanceof RestaurantApiError) || failure.status !== 409
          || failure.code !== "ALREADY_OWNED_RESTAURANT") throw failure;
        const existing = await getOwnedRestaurant(token, controller.signal);
        if (!existing) throw failure;
        if (!controller.signal.aborted) onExisting(existing);
        return;
      }
      if (!controller.signal.aborted) onCreated(profile);
    } catch (failure) {
      if (controller.signal.aborted) return;
      if (failure instanceof RestaurantApiError && failure.status === 401) onExpired();
      else if (failure instanceof RestaurantApiError && failure.status === 400) setFieldError(failure.message);
      else setError(restaurantErrorMessage(failure));
    } finally {
      request.current = null;
      if (!controller.signal.aborted) setPending(false);
    }
  }

  return (
    <main className="restaurant-flow onboarding-page">
      <div className="onboarding-panel">
        <div className="onboarding-story">
          <Brand />
          <p>Tạo nhà hàng của bạn trên DineAura – chỉ trong vài giây.</p>
          <ul>{benefits.map(({ icon: Icon, label }) => (
            <li key={label}><span><Icon size={17} aria-hidden="true" /></span>{label}</li>
          ))}</ul>
        </div>
      </div>
      <div className="onboarding-main">
        <div className="onboarding-mobile"><Brand /></div>
        <form className="surface onboarding-card" noValidate onSubmit={submit} aria-busy={pending}>
          <span className="restaurant-icon"><Store size={23} aria-hidden="true" /></span>
          <div>
            <h1>Tạo nhà hàng mới</h1>
            <p className="restaurant-muted">Đặt tên cho nhà hàng của bạn để bắt đầu</p>
          </div>
          <p className="restaurant-callout"><Info size={17} aria-hidden="true" />
            Sau khi tạo, bạn có thể tùy chỉnh thực đơn, quản lý đơn hàng và nhiều tính năng khác.
          </p>
          <div className="restaurant-field">
            <label htmlFor="onboarding-name">Tên nhà hàng</label>
            <div className="restaurant-input-icon">
              <Store size={17} aria-hidden="true" />
              <input id="onboarding-name" ref={input} name="name" required value={name} readOnly={pending}
                placeholder="VD: Phở Hà Nội, Cơm Tấm Sài Gòn..." aria-invalid={Boolean(fieldError)}
                aria-describedby={fieldError ? "onboarding-name-error" : undefined}
                onChange={(event) => {
                  setName(event.target.value);
                  if (fieldError) setFieldError(validateRestaurantName(event.target.value));
                  setError("");
                }} />
            </div>
            {fieldError && <p className="restaurant-error" id="onboarding-name-error" role="alert">{fieldError}</p>}
          </div>
          {error && <p className="restaurant-error" role="alert">{error}</p>}
          <button className="button restaurant-primary" type="submit" disabled={pending}>
            {pending ? <><LoaderCircle className="restaurant-spin" size={17} /> Đang tạo nhà hàng...</>
              : <>Tạo nhà hàng <ArrowRight size={17} /></>}
          </button>
          <p className="restaurant-muted onboarding-limit">Mỗi tài khoản chỉ có thể tạo một nhà hàng.</p>
        </form>
      </div>
    </main>
  );
}
