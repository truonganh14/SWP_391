// Cai dat ngon ngu app khach: tieng Viet (mac dinh) va tieng Anh, nho lua chon trong localStorage.
import i18n from "i18next";
import { initReactI18next } from "react-i18next";
import LanguageDetector from "i18next-browser-languagedetector";

import en from "@/i18n/locales/en/translation.json";
import vi from "@/i18n/locales/vi/translation.json";

export const resources = {
  en: {
    translation: en,
  },
  vi: {
    translation: vi,
  },
} as const;

i18n
  .use(LanguageDetector)
  .use(initReactI18next)
  .init({
    resources,
    supportedLngs: ["en", "vi"],
    nonExplicitSupportedLngs: true,
    fallbackLng: "vi",
    detection: {
      order: ["localStorage", "navigator", "htmlTag"],
      caches: ["localStorage"],
    },
    debug: import.meta.env.VITE_APP_ENV === "development",
    interpolation: {
      escapeValue: false,
    },
  });

export default i18n;
