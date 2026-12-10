import { Building2, CalendarDays, Check, Globe2, Info, LoaderCircle, Percent, RotateCcw, Save, Store } from "lucide-react";
import { useEffect, useLayoutEffect, useRef, useState } from "react";
import type { FormEvent, ReactNode } from "react";
import RestaurantLogoPreview from "../components/RestaurantLogoPreview";
import { RestaurantApiError, restaurantErrorMessage, updateRestaurant } from "../api/restaurant";
import type { RestaurantProfile } from "../api/restaurant";
import { invoiceSubtotal, sampleInvoiceTax, settingsChanges, settingsDraft, validateRestaurantName, validateTaxRate } from "../restaurantForm";
import type { SettingsDraft } from "../restaurantForm";

const dateFormat = new Intl.DateTimeFormat("vi-VN", { dateStyle: "full", timeZone: "Asia/Ho_Chi_Minh" });
const vnd = new Intl.NumberFormat("vi-VN", { style: "currency", currency: "VND" });
const currencies = { VND: "VND – Việt Nam Đồng", USD: "USD – US Dollar" };
const timezones = ["Asia/Ho_Chi_Minh", "Asia/Bangkok", "Asia/Singapore"];

interface Props {
  profile: RestaurantProfile;
  token: string;
  onSaved: (profile: RestaurantProfile) => void;
  onExpired: (draft: SettingsDraft, saved: SettingsDraft) => void;
  restoredDraft?: Partial<SettingsDraft>;
  onDraftReady: () => void;
  onDirtyChange: (dirty: boolean) => void;
}

function SettingsHeader({ children }: { children?: ReactNode }) {
  const today = new Date();
  return (
    <header className="restaurant-settings-header">
      <div>
        <h1>Cài Đặt Hệ Thống</h1>
        <p className="restaurant-date"><CalendarDays size={16} aria-hidden="true" /><time>{dateFormat.format(today)}</time></p>
      </div>
      {children}
    </header>
  );
}

export function SettingsLoading({ error, onRetry }: { error?: string; onRetry: () => void }) {
  return (
    <section className="restaurant-flow restaurant-settings" aria-busy={!error}>
      <SettingsHeader />
      {error ? <div className="surface restaurant-card restaurant-load-error">
        <p role="alert">{error}</p>
        <button className="button" type="button" onClick={onRetry}><RotateCcw size={15} /> Thử lại</button>
      </div> : <>
        <span className="restaurant-visually-hidden" role="status">Đang tải hồ sơ nhà hàng</span>
        {["brand", "vat", "locale"].map((card) => <div key={card} aria-hidden="true"
          className={`surface restaurant-card restaurant-skeleton restaurant-skeleton-${card}`}>
          <span /><span /><span />
        </div>)}
      </>}
    </section>
  );
}

function Card({ id, icon, title, description, children }: {
  id: string; icon: ReactNode; title: string; description: string; children: ReactNode;
}) {
  return (
    <section className="surface restaurant-card" aria-labelledby={id}>
      <header className="restaurant-card-header">
        <span className="restaurant-icon">{icon}</span>
        <div><h2 id={id}>{title}</h2><p className="restaurant-muted">{description}</p></div>
      </header>
      {children}
    </section>
  );
}

function InvoicePreview({ tax, label }: { tax: number | null; label: string }) {
  return (
    <div className="restaurant-invoice">
      <h3>Xem trước hóa đơn mẫu</h3>
      <dl>
        <div><dt>Tiền hàng</dt><dd>{vnd.format(invoiceSubtotal)}</dd></div>
        <div><dt>{tax === null ? "VAT" : `VAT (${label}%)`}</dt><dd>{tax === null ? "—" : vnd.format(tax)}</dd></div>
        <div className="restaurant-invoice-total"><dt>Khách trả</dt><dd>{tax === null ? "—" : vnd.format(invoiceSubtotal + tax)}</dd></div>
      </dl>
    </div>
  );
}

export default function RestaurantSettingsPage({
  profile, token, onSaved, onExpired, restoredDraft, onDraftReady, onDirtyChange,
}: Props) {
  const [saved, setSaved] = useState(() => settingsDraft(profile));
  const [draft, setDraft] = useState(() => ({ ...saved, ...restoredDraft }));
  const [serverError, setServerError] = useState("");
  const [pending, setPending] = useState(false);
  const [logoVersion, setLogoVersion] = useState(0);
  const request = useRef<AbortController>(null);

  useEffect(() => () => request.current?.abort(), []);

  const nameChanged = draft.name !== saved.name;
  const rateChanged = draft.taxRate !== saved.taxRate;
  const nameError = nameChanged ? validateRestaurantName(draft.name) : "";
  const rateError = rateChanged ? validateTaxRate(draft.taxRate) : "";
  const changes = settingsChanges(saved, draft);
  const dirty = Boolean(Object.keys(changes).length || nameError || rateError);
  const canSave = dirty && !nameError && !rateError && !pending;
  const rate = Number(draft.taxRate.replace(",", "."));
  const tax = rateError || draft.taxRate === "" || !Number.isFinite(rate) || rate < 0 || rate > 100
    ? null : sampleInvoiceTax(rate);

  useLayoutEffect(() => onDirtyChange(dirty), [dirty, onDirtyChange]);
  useEffect(onDraftReady, [onDraftReady]);
  useEffect(() => {
    if (!dirty) return;
    const warn = (event: BeforeUnloadEvent) => {
      event.preventDefault();
      event.returnValue = true;
    };
    window.addEventListener("beforeunload", warn);
    return () => window.removeEventListener("beforeunload", warn);
  }, [dirty]);

  async function save(event: FormEvent) {
    event.preventDefault();
    if (!canSave || request.current) return;
    const controller = new AbortController();
    request.current = controller;
    setPending(true);
    setServerError("");
    try {
      const result = await updateRestaurant(token, changes, controller.signal);
      if (controller.signal.aborted) return;
      const snapshot = settingsDraft(result);
      setSaved(snapshot);
      setDraft(snapshot);
      onSaved(result);
    } catch (error) {
      if (controller.signal.aborted) return;
      if (error instanceof RestaurantApiError && error.status === 401) onExpired(draft, saved);
      else setServerError(restaurantErrorMessage(error));
    } finally {
      request.current = null;
      if (!controller.signal.aborted) setPending(false);
    }
  }

  function undo() {
    setDraft(saved);
    setServerError("");
    setLogoVersion((version) => version + 1);
  }

  return (
    <form className="restaurant-flow restaurant-settings" noValidate onSubmit={save} aria-busy={pending}>
      <SettingsHeader>
        <div className="restaurant-settings-actions">
          <p className={`restaurant-save-status${dirty ? " restaurant-unsaved" : ""}`} aria-live="polite">
            {!dirty && <Check size={15} aria-hidden="true" />}
            {dirty ? "Có thay đổi chưa lưu" : "Đã lưu"}
          </p>
          <div>
            <button type="button" className="button" disabled={!dirty || pending} onClick={undo}>
              <RotateCcw size={16} aria-hidden="true" /> Hoàn tác
            </button>
            <button type="submit" className="button restaurant-primary" disabled={!canSave}>
              {pending ? <LoaderCircle className="restaurant-spin" size={16} aria-hidden="true" /> : <Save size={16} aria-hidden="true" />}
              {pending ? "Đang lưu..." : "Lưu cài đặt"}
            </button>
          </div>
        </div>
      </SettingsHeader>
      {serverError && <p className="restaurant-error restaurant-save-error" role="alert">{serverError}</p>}
      <Card id="brand-heading" icon={<Store size={21} aria-hidden="true" />} title="Thương hiệu"
        description="Logo và tên hiển thị trên hóa đơn, menu QR và giao diện quản lý.">
        <RestaurantLogoPreview key={logoVersion} logoLink={profile.logoLink} />
        <div className="restaurant-field">
          <label htmlFor="settings-name">Tên nhà hàng</label>
          <input id="settings-name" value={draft.name} required readOnly={pending} aria-invalid={Boolean(nameError)}
            aria-describedby={nameError ? "settings-name-error" : nameChanged ? "settings-name-note" : undefined}
            onChange={(event) => setDraft({ ...draft, name: event.target.value })} />
          {nameError && <p className="restaurant-error" id="settings-name-error" role="alert">{nameError}</p>}
          {nameChanged && <p className="restaurant-muted" id="settings-name-note">Thay đổi tên nhà hàng có thể làm thay đổi đường dẫn truy cập Dashboard.</p>}
        </div>
      </Card>
      <Card id="vat-heading" icon={<Percent size={21} aria-hidden="true" />} title="Thuế VAT mặc định"
        description="Áp dụng cho món chưa đặt thuế suất riêng. Món có thuế riêng vẫn giữ mức của nó.">
        <div className="restaurant-settings-grid">
          <div className="restaurant-field">
            <label htmlFor="settings-vat">Thuế suất (%)</label>
            <input id="settings-vat" type="text" inputMode="decimal" value={draft.taxRate} readOnly={pending}
              aria-invalid={Boolean(rateError)} aria-describedby={rateError ? "settings-vat-error" : "settings-vat-note"}
              onChange={(event) => setDraft({ ...draft, taxRate: event.target.value })} />
            {rateError ? <p className="restaurant-error" id="settings-vat-error" role="alert">{rateError}</p>
              : <p className="restaurant-muted" id="settings-vat-note">Từ 0 đến 100%, theo bước 0,5%.</p>}
          </div>
          <InvoicePreview tax={tax} label={Number.isFinite(rate) ? rate.toLocaleString("vi-VN") : ""} />
        </div>
      </Card>
      <Card id="locale-heading" icon={<Globe2 size={21} aria-hidden="true" />} title="Vùng và tiền tệ"
        description="Lưu ở cấp nhà hàng, áp dụng cho các chi nhánh.">
        <div className="restaurant-settings-grid">
          <div className="restaurant-field">
            <label htmlFor="settings-currency">Tiền tệ</label>
            <select id="settings-currency" value={draft.currency} disabled={pending}
              onChange={(event) => setDraft({ ...draft, currency: event.target.value })}>
              {!saved.currency && <option value="" disabled>Chưa cấu hình</option>}
              {saved.currency && !Object.hasOwn(currencies, saved.currency) && <option>{saved.currency}</option>}
              {Object.entries(currencies).map(([value, label]) => <option key={value} value={value}>{label}</option>)}
            </select>
          </div>
          <div className="restaurant-field">
            <label htmlFor="settings-timezone">Múi giờ</label>
            <select id="settings-timezone" value={draft.timezone} disabled={pending}
              onChange={(event) => setDraft({ ...draft, timezone: event.target.value })}>
              {!saved.timezone && <option value="" disabled>Chưa cấu hình</option>}
              {saved.timezone && !timezones.includes(saved.timezone) && <option>{saved.timezone}</option>}
              {timezones.map((value) => <option key={value}>{value}</option>)}
            </select>
          </div>
        </div>
        <p className="restaurant-branch-count"><Building2 size={17} aria-hidden="true" />
          <span>Số chi nhánh đang sử dụng cấu hình nhà hàng</span>
          <strong>{profile.visibleBranchCount ?? "Chưa có dữ liệu"}</strong>
        </p>
        <p className="restaurant-callout"><Info size={17} aria-hidden="true" />
          Giao diện hiện vẫn hiển thị theo định dạng Việt Nam – đổi ở đây chưa làm hóa đơn và báo cáo đổi cách hiển thị.
        </p>
      </Card>
    </form>
  );
}
