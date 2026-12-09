
import { MapPin, Utensils } from "lucide-react";
import { useTranslation } from "react-i18next";
import type { Table } from "@/types/table.type";
import { useHomeFeature } from "@/features/home/context/home-feature.context";

interface HeaderProps {
  table?: Table;
}

const LANGUAGE_OPTIONS = ["en", "vi"] as const;
type Language = (typeof LANGUAGE_OPTIONS)[number];

const getTableLabel = (table: Table | undefined, t: (key: string) => string) => {
  if (!table) return t("header.unknownTable");
  if (table.roomName === "Loading room..." || table.tableName === "Loading table...") {
    return t("header.loadingTable");
  }
  if (table.roomName === "Unknown room" || table.tableName === "Unknown table") {
    return t("header.unknownTable");
  }

  return [table.roomName, table.tableName].join(" · ");
};

export default function Header({ table }: HeaderProps) {
  const { i18n, t } = useTranslation();
  const { restaurant } = useHomeFeature();
  const activeLanguage = (i18n.resolvedLanguage || i18n.language || "vi").startsWith("en") ? "en" : "vi";
  const activeIndex = LANGUAGE_OPTIONS.indexOf(activeLanguage);

  const changeLanguage = (language: Language) => {
    if (activeLanguage === language) return;
    void i18n.changeLanguage(language);
  };

  return (
    <header className="fixed mx-auto w-full top-0 z-40 border-b border-border/70 bg-white/94 px-4 py-3 backdrop-blur">
      <div className="flex items-center justify-between gap-3">
        <div className="flex min-w-0 items-center gap-2.5">
          <div className="flex h-12 w-12 shrink-0 items-center justify-center overflow-hidden rounded-xl bg-primary text-primary-foreground shadow-sm shadow-primary/20">
            {restaurant.data.logoUrl ? (
              <img src={restaurant.data.logoUrl} alt="" className="h-full w-full object-cover" />
            ) : (
              <Utensils className="h-4.5 w-4.5" strokeWidth={2.4} />
            )}
          </div>

          <div className="min-w-0">
            <h1 className="text-[16px] font-extrabold leading-none text-primary">
              {restaurant.data.restaurantName || "Dineaura"}
            </h1>
            <span className="mt-1 flex min-w-0 items-center gap-1 text-[10px] font-semibold leading-none text-stone-500">
              <MapPin className="h-3 w-3 shrink-0" />
              <span className="truncate">
                {[restaurant.data.branchName || restaurant.data.address, getTableLabel(table, t)].filter(Boolean).join(" · ")}
              </span>
            </span>
          </div>
        </div>

        <div
          className="relative grid h-10 w-22 shrink-0 grid-cols-2 overflow-hidden rounded-full bg-app-muted p-1 text-[10px] font-extrabold text-stone-500 shadow-inner shadow-stone-950/5"
          aria-label={t("language.toggle")}
          role="group"
        >
          <span
            aria-hidden="true"
            className="absolute bottom-1 left-1 top-1 w-10 rounded-full bg-white shadow-sm ring-1 ring-black/5 transition-transform duration-300 ease-out"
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
                  (isActive ? "text-primary" : "text-stone-500 hover:text-stone-800")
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
    </header>
  );
}
