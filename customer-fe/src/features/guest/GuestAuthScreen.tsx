import { ArrowRight, Loader2, MapPin } from "lucide-react";
import { useState, type FormEvent } from "react";
import toast from "react-hot-toast";
import { useTranslation } from "react-i18next";

import LanguageToggle from "@/shared/LanguageToggle";
import { useGuestApp, type CustomerSession } from "@/shared/useGuestApp";
import { getTableLabel } from "@/shared/utils";

/** Man dau tien sau khi quet QR: khach nhap ten de vao phien cua ban. */
export default function GuestAuthScreen({ session }: { session: CustomerSession }) {
  const { t } = useTranslation();
  const { guest } = useGuestApp();
  const [name, setName] = useState("");

  // Nut vao ban: gui ten khach, nhan guest token
  const submitGuestName = async (event: FormEvent) => {
    event.preventDefault();
    if (!name.trim() || guest.authenticating) return;

    try {
      await guest.authenticateGuest(session, name.trim());
      toast.success(t("guest.welcome", { name: name.trim() }));
    } catch (error) {
      console.warn("Failed to create customer guest", error);
      toast.error(t("guest.authError"));
    }
  };

  return (
    <main className="bg-white">
      <img src="/images/ribeye.png" alt="" className="h-56 w-full object-cover" />

      <form onSubmit={submitGuestName} className="px-5 py-6">
        <div className="flex items-center justify-between gap-3">
          <p className="flex items-center gap-1.5 text-xs font-bold text-primary">
            <MapPin className="h-3.5 w-3.5" />
            {getTableLabel(session.table, t)}
          </p>
          <LanguageToggle />
        </div>

        <label className="mt-5 block text-2xl font-black text-stone-950" htmlFor="guest-name">{t("guest.title")}</label>
        <input
          id="guest-name"
          value={name}
          onChange={(event) => setName(event.target.value)}
          maxLength={60}
          autoComplete="name"
          autoFocus
          placeholder={t("guest.namePlaceholder")}
          className="mt-4 h-14 w-full rounded-[14px] border border-border bg-app-soft px-4 text-[15px] font-semibold text-stone-950 outline-none focus:border-primary"
        />
        <button
          type="submit"
          disabled={!name.trim() || guest.authenticating}
          className="mt-4 flex h-14 w-full items-center justify-center gap-2 rounded-full bg-primary text-sm font-extrabold text-white disabled:opacity-60"
        >
          {guest.authenticating ? t("guest.creating") : t("guest.continue")}
          {guest.authenticating ? <Loader2 className="h-4 w-4 animate-spin" /> : <ArrowRight className="h-4 w-4" />}
        </button>
      </form>
    </main>
  );
}
