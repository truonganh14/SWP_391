
import { ArrowRight, Loader2, MapPin, Utensils } from "lucide-react";
import { useState } from "react";
import toast from "react-hot-toast";
import { useTranslation } from "react-i18next";

import type { CustomerSession } from "../../context/home-feature.context";
import { useHomeFeature } from "../../context/home-feature.context";

interface GuestAuthScreenProps {
  session: CustomerSession;
}

const LANGUAGE_OPTIONS = ["en", "vi"] as const;
type Language = (typeof LANGUAGE_OPTIONS)[number];

const getTableLabel = (session: CustomerSession, t: (key: string) => string) => {
  const { table } = session;
  if (table.roomName === "Loading room..." || table.tableName === "Loading table...") {
    return t("header.loadingTable");
  }
  if (table.roomName === "Unknown room" || table.tableName === "Unknown table") {
    return t("header.unknownTable");
  }

  return [table.roomName, table.tableName].join(" · ");
};

export default function GuestAuthScreen({ session }: GuestAuthScreenProps) {
  const { i18n, t } = useTranslation();
  const { guest } = useHomeFeature();
  const [name, setName] = useState("");
  const activeLanguage = (i18n.resolvedLanguage || i18n.language || "vi").startsWith("en") ? "en" : "vi";
  const activeIndex = LANGUAGE_OPTIONS.indexOf(activeLanguage);
  const trimmedName = name.trim();

  const changeLanguage = (language: Language) => {
    if (activeLanguage === language) return;
    void i18n.changeLanguage(language);
  };

  const submitGuestName = async (event: React.FormEvent<HTMLFormElement>) => {
    event.preventDefault();
    if (!trimmedName || guest.authenticating) return;

    try {
      await guest.authenticateGuest({
        restaurantId: session.restaurantId,
        branchId: session.branchId,
        tableId: session.tableId,
        name: trimmedName,
      });
      toast.success(t("guest.welcome", { name: trimmedName }));
    } catch (error) {
      console.warn("Failed to create customer guest", error);
      toast.error(t("guest.authError"));
    }
  };

  return (
    <main className="bg-white text-stone-950 overflow-hidden">
      <section className="relative min-h-[330px] overflow-hidden bg-stone-950 px-5 pb-9 pt-5 text-white">
        <img
          src="/images/ribeye.png"
          alt=""
          className="absolute inset-0 h-full w-full object-cover opacity-88"
        />
        <div className="absolute inset-0 bg-linear-to-b from-stone-950/45 via-stone-950/32 to-stone-950/88" />

        <div className="relative z-10 flex items-center justify-between gap-3">
          <div className="flex items-center gap-2.5">
            <span className="flex h-10 w-10 items-center justify-center rounded-[8px] bg-white text-primary shadow-sm">
              <Utensils className="h-[18px] w-[18px]" strokeWidth={2.4} />
            </span>
            <div>
              <h1 className="text-[16px] font-extrabold leading-none text-white">Dineaura</h1>
              <p className="mt-1 text-[10px] font-semibold text-white/72">{t("guest.tableReady")}</p>
            </div>
          </div>

          <div
            className="relative grid h-10 w-[88px] shrink-0 grid-cols-2 overflow-hidden rounded-full bg-white/16 p-1 text-[10px] font-extrabold text-white/70 shadow-inner backdrop-blur"
            aria-label={t("language.toggle")}
            role="group"
          >
            <span
              aria-hidden="true"
              className="absolute bottom-1 left-1 top-1 w-10 rounded-full bg-white shadow-sm transition-transform duration-300 ease-out"
              style={{ transform: "translateX(" + activeIndex * 40 + "px)" }}
            />
            {LANGUAGE_OPTIONS.map((language) => {
              const isActive = activeLanguage === language;

              return (
                <button
                  key={language}
                  type="button"
                  onClick={() => changeLanguage(language)}
                  className={
                    "relative z-10 flex h-8 w-10 items-center justify-center rounded-full transition-colors duration-300 active:scale-[0.96] " +
                    (isActive ? "text-primary" : "text-white/78 hover:text-white")
                  }
                  aria-pressed={isActive}
                  aria-label={t("language." + language)}
                >
                  {language.toUpperCase()}
                </button>
              );
            })}
          </div>
        </div>

        <div className="relative z-10 mt-24 max-w-[290px]">
          <span className="inline-flex items-center gap-1.5 rounded-full bg-white/14 px-3 py-1.5 text-[10px] font-extrabold uppercase text-white backdrop-blur">
            <MapPin className="h-3 w-3" />
            {getTableLabel(session, t)}
          </span>
          <p className="mt-4 text-[10px] font-extrabold uppercase tracking-[0.18em] text-amber-200">
            {t("guest.eyebrow")}
          </p>
          <h2 className="mt-2 text-[30px] font-black leading-[1.02] text-white">
            {t("guest.title")}
          </h2>
        </div>
      </section>

      <section className="relative -mt-7 rounded-t-[28px] bg-white px-5 pb-7 pt-6 shadow-[0_-18px_42px_rgba(28,25,23,0.16)]">
        <p className="max-w-[300px] text-sm font-medium leading-6 text-stone-500">
          {t("guest.subtitle")}
        </p>

        <form className="mt-6" onSubmit={submitGuestName}>
          <label className="text-xs font-extrabold text-stone-900" htmlFor="guest-name">
            {t("guest.nameLabel")}
          </label>
          <input
            id="guest-name"
            value={name}
            onChange={(event) => setName(event.target.value)}
            maxLength={60}
            autoComplete="name"
            autoFocus
            placeholder={t("guest.namePlaceholder")}
            className="mt-2 h-14 w-full rounded-[14px] border border-border bg-[#fbfaf8] px-4 text-[15px] font-semibold text-stone-950 outline-none transition placeholder:text-stone-400 focus:border-primary focus:bg-white focus:ring-2 focus:ring-primary/10"
          />

          <button
            type="submit"
            disabled={!trimmedName || guest.authenticating}
            className="mt-4 flex h-14 w-full items-center justify-center gap-2 rounded-full bg-primary text-sm font-extrabold text-white shadow-[0_14px_30px_rgba(162,58,4,0.26)] transition hover:bg-brand-deep active:scale-[0.99] disabled:cursor-not-allowed disabled:opacity-60"
          >
            {guest.authenticating ? t("guest.creating") : t("guest.continue")}
            {guest.authenticating ? (
              <Loader2 className="h-4 w-4 animate-spin" />
            ) : (
              <ArrowRight className="h-4 w-4" />
            )}
          </button>
        </form>
      </section>
    </main>
  );
}
