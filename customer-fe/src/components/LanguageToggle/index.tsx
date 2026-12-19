import { useTranslation } from "react-i18next";

/** Nut doi ngon ngu EN / VI, dung chung cho dau trang va man nhap ten. */
export default function LanguageToggle() {
  const { i18n, t } = useTranslation();
  const active = i18n.resolvedLanguage?.startsWith("en") ? "en" : "vi";

  return (
    <div role="group" aria-label={t("language.toggle")} className="flex shrink-0 rounded-full bg-app-muted p-1 text-[10px] font-extrabold">
      {(["en", "vi"] as const).map((language) => (
        <button
          key={language}
          type="button"
          onClick={() => void i18n.changeLanguage(language)}
          aria-pressed={active === language}
          aria-label={t("language." + language)}
          className={"h-8 w-10 rounded-full " + (active === language ? "bg-white text-primary shadow-sm" : "text-stone-500")}
        >
          {language.toUpperCase()}
        </button>
      ))}
    </div>
  );
}
