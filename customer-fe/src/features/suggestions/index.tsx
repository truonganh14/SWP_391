import {
  ArrowRight,
  Check,
  ChefHat,
  Clock3,
  Flame,
  Home,
  Leaf,
  LoaderCircle,
  Minus,
  Plus,
  RefreshCw,
  SendHorizontal,
  Sparkles,
  Star,
  Users,
  WandSparkles,
} from "lucide-react";
import type { TFunction } from "i18next";
import { useState } from "react";
import { useTranslation } from "react-i18next";
import { useLocation, useNavigate } from "react-router-dom";

import { TABS } from "@/constants/tab";
import { useHomeFeature } from "@/features/home/context/home-feature.context";
import { DISH_IMAGE_FALLBACK } from "@/features/home/constants/menu.constants";
import { useCustomerSession } from "@/features/home/hooks/useCustomerSession";
import { useSyncHomeSession } from "@/features/home/hooks/useSyncHomeSession";
import { suggestMenu } from "@/features/home/services/menu.service";
import HomeShell from "@/features/home/layouts/HomeShell";
import type { MenuItem } from "@/features/home/types/menu.type";
import { formatCurrency } from "@/features/home/utils/order.utils";


type Mood = "comfort" | "adventure" | "light";
type Appetite = "light" | "balanced" | "feast";
type Dietary = "noPreference" | "vegetarian" | "noSeafood" | "noAlcohol";
type ChatRole = "assistant" | "user";

interface ChatMessage {
  id: string;
  role: ChatRole;
  content: string;
}

const MOODS: Array<{
  value: Mood;
  icon: typeof ChefHat;
}> = [
  { value: "comfort", icon: ChefHat },
  { value: "adventure", icon: Flame },
  { value: "light", icon: Leaf },
];

const APPETITES: Array<{ value: Appetite; count: number }> = [
  { value: "light", count: 2 },
  { value: "balanced", count: 3 },
  { value: "feast", count: 4 },
];

const DIETARY_OPTIONS: Dietary[] = ["noPreference", "vegetarian", "noSeafood", "noAlcohol"];

const createChatId = () => Date.now() + "-" + Math.random().toString(16).slice(2);

const formatInlineMessage = (value: string) => {
  const [title, detail] = value.split(/\s+[–—-]\s+(.+)/, 2);
  const cleanTitle = title.trim();
  const cleanDetail = detail?.trim();

  if (cleanDetail && cleanTitle.length <= 60) {
    return (
      <>
        <strong className="font-extrabold text-stone-950">{cleanTitle}</strong>
        <span> - {cleanDetail}</span>
      </>
    );
  }

  return value;
};

const formatAiMessage = (message: string) => {
  const normalized = message.replace(/\s+(?=\d+\.\s+)/g, "\n").trim();
  const sections = normalized.split(/\n+/).map((section) => section.trim()).filter(Boolean);
  const listItems: string[] = [];
  const paragraphs: string[] = [];

  sections.forEach((section) => {
    const match = section.match(/^\d+\.\s+(.+)$/);
    if (match) {
      listItems.push(match[1].trim());
      return;
    }

    paragraphs.push(section);
  });

  return (
    <div className="space-y-3">
      {paragraphs.map((paragraph, index) => (
        <p key={"paragraph-" + index} className="text-sm font-medium leading-6 text-stone-700">
          {paragraph}
        </p>
      ))}

      {listItems.length > 0 && (
        <ol className="space-y-2 pl-5 text-sm font-medium leading-6 text-stone-700 list-decimal marker:font-extrabold marker:text-primary">
          {listItems.map((item, index) => (
            <li key={"item-" + index} className="pl-1">
              {formatInlineMessage(item)}
            </li>
          ))}
        </ol>
      )}
    </div>
  );
};

const getItemRoleKey = (item: MenuItem, index: number, total: number) => {
  const category = item.category.toLowerCase();
  if (category.includes("drink") || category.includes("cocktail")) return "perfectPairing";
  if (category.includes("starter") || index === 0) return "startWith";
  if (index === total - 1 && total > 3) return "tableFavorite";
  return "mainMoment";
};

const buildSuggestionPrompt = (
  mood: Mood,
  appetite: Appetite,
  dietary: Dietary,
  guestCount: number,
  preferenceNote: string,
  t: TFunction,
) => {
  const selectedAppetite = APPETITES.find((option) => option.value === appetite);
  const dishCount = selectedAppetite?.count ?? 3;
  const note = preferenceNote.trim().replace(/[.!?]+$/, "");
  const moodLabel = t("ai.moods." + mood + ".label");
  const moodHint = t("ai.moods." + mood + ".hint", { defaultValue: t("ai.prompt.tailoredFlavor") });
  const appetiteLabel = t("ai.appetites." + appetite);
  const dietaryLabel = t("ai.dietary." + dietary);

  return [
    "Suggest " + dishCount + " dishes for " + guestCount + " guest" + (guestCount > 1 ? "s" : "") + ".",
    "The guest wants a " + moodLabel + " mood (" + moodHint + ").",
    "Appetite level is " + appetiteLabel + ".",
    "Dietary preference is " + dietaryLabel + ".",
    note ? "Additional note from the guest: " + note + "." : t("ai.prompt.noAdditionalNote"),
    "Return dishes that fit these choices and are available on today's menu.",
    t("ai.prompt.responseLanguage"),
  ].join(" ");
};

const buildFollowUpPrompt = (
  message: string,
  history: ChatMessage[],
  mood: Mood,
  appetite: Appetite,
  dietary: Dietary,
  guestCount: number,
  preferenceNote: string,
  t: TFunction,
) => {
  const basePrompt = buildSuggestionPrompt(mood, appetite, dietary, guestCount, preferenceNote, t);
  const conversation = history
    .map((chat) => (chat.role === "assistant" ? "AI" : "Guest") + ": " + chat.content)
    .join("\n");

  return [
    basePrompt,
    "Continue this menu recommendation conversation.",
    conversation ? "Conversation so far:\n" + conversation : "No previous conversation.",
    "Guest follow-up: " + message.trim(),
    "Answer conversationally. If there are matching dishes, return them in data; otherwise explain why.",
    t("ai.prompt.responseLanguage"),
  ].join("\n\n");
};

export default function SuggestionPage() {
  const { t } = useTranslation();
  const navigate = useNavigate();
  const location = useLocation();
  const routeSession = useCustomerSession();
  useSyncHomeSession(routeSession);

  const { menu, cart } = useHomeFeature();
  const [mood, setMood] = useState<Mood>("comfort");
  const [appetite, setAppetite] = useState<Appetite>("balanced");
  const [dietary, setDietary] = useState<Dietary>("noPreference");
  const [preferenceNote, setPreferenceNote] = useState("");
  const [guestCount, setGuestCount] = useState(2);
  const [isCreating, setIsCreating] = useState(false);
  const [showResults, setShowResults] = useState(false);
  const [suggestedItems, setSuggestedItems] = useState<MenuItem[]>([]);
  const [chatMessages, setChatMessages] = useState<ChatMessage[]>([]);
  const [chatInput, setChatInput] = useState("");
  const [isChatting, setIsChatting] = useState(false);
  const [suggestionError, setSuggestionError] = useState("");

  const recommendationCount =
    APPETITES.find((option) => option.value === appetite)?.count ?? 3;

  const recommendations = suggestedItems;
  const estimatedTotal = recommendations.reduce((sum, item) => sum + item.price, 0);
  const emptySuggestionMessage = suggestionError || t("ai.page.emptyMessage");
  const hasAssistantMessage = chatMessages.some((message) => message.role === "assistant");

  const scrollToResults = () => {
    window.requestAnimationFrame(() => {
      document.getElementById("ai-results")?.scrollIntoView({
        behavior: "smooth",
        block: "start",
      });
    });
  };

  const createSuggestions = async () => {
    setIsCreating(true);
    setSuggestionError("");
    setChatMessages([]);
    setChatInput("");

    try {
      const prompt = buildSuggestionPrompt(mood, appetite, dietary, guestCount, preferenceNote, t);
      const result = await suggestMenu(
        routeSession.restaurantId,
        routeSession.branchId,
        prompt,
        menu.items,
      );
      const aiItems = result.items.slice(0, recommendationCount);

      setChatMessages(result.message ? [{ id: createChatId(), role: "assistant", content: result.message }] : []);
      setSuggestedItems(aiItems);

      if (aiItems.length === 0) {
        setSuggestionError(t("ai.errors.noMatch"));
      }
    } catch (error) {
      console.warn("Failed to fetch AI suggestions", error);
      setSuggestedItems([]);
      setChatMessages([]);
      setSuggestionError(t("ai.errors.unavailable"));
    } finally {
      setShowResults(true);
      setIsCreating(false);
      scrollToResults();
    }
  };

  const sendFollowUpMessage = async () => {
    const message = chatInput.trim();
    if (!message || isChatting) return;

    const userMessage: ChatMessage = { id: createChatId(), role: "user", content: message };
    const nextHistory = [...chatMessages, userMessage];
    setChatMessages(nextHistory);
    setChatInput("");
    setIsChatting(true);
    setSuggestionError("");

    try {
      const prompt = buildFollowUpPrompt(message, chatMessages, mood, appetite, dietary, guestCount, preferenceNote, t);
      const result = await suggestMenu(
        routeSession.restaurantId,
        routeSession.branchId,
        prompt,
        menu.items,
      );
      const aiItems = result.items.slice(0, recommendationCount);
      const assistantMessage: ChatMessage = {
        id: createChatId(),
        role: "assistant",
        content: result.message || t("ai.errors.noBetterMatch"),
      };

      setChatMessages([...nextHistory, assistantMessage]);
      setSuggestedItems(aiItems);

      if (aiItems.length === 0) {
        setSuggestionError(t("ai.errors.noMatch"));
      }
    } catch (error) {
      console.warn("Failed to continue AI suggestion chat", error);
      setSuggestionError(t("ai.errors.chatUnavailable"));
      setChatMessages([...nextHistory, {
        id: createChatId(),
        role: "assistant",
        content: t("ai.errors.chatUnavailable"),
      }]);
    } finally {
      setIsChatting(false);
      scrollToResults();
    }
  };

  const goBackToMenu = () => {
    navigate({
      pathname: "/customer/menu/" + routeSession.restaurantId + "/" + routeSession.branchId,
      search: location.search,
    });
  };

  const openItem = (item: MenuItem) => {
    navigate({
      pathname: "/customer/menu/" + routeSession.restaurantId + "/" + routeSession.branchId + "/item/" + item.id,
      search: location.search,
    });
  };

  return (
    <HomeShell
      activeTab={TABS.MENU}
      cartCount={cart.totalCount}
      cartTotal={cart.totalPrice}
      showCartSummary
      customerSession={routeSession}
    >
      <main className="flex flex-1 flex-col bg-app-surface">
        <section className="relative overflow-hidden px-5 pb-6 pt-5 border">
          <div className="absolute inset-x-0 bottom-0 h-px bg-white/12" />

          <button
            type="button"
            onClick={goBackToMenu}
            aria-label={t("ai.page.backToMenu")}
            className="absolute right-6 top-8 z-10 flex h-10 w-10 items-center justify-center rounded-full border border-primary bg-white text-primary shadow-sm shadow-primary backdrop-blur transition active:scale-95"
          >
            <Home className="h-4 w-4" />
          </button>

          <div className="relative max-w-77.5 pt-4">
            <div className="inline-flex items-center gap-2 rounded-full border border-primary bg-white px-3 py-1.5 text-[10px] font-extrabold uppercase tracking-[0.18em] text-primary">
              <Sparkles className="h-3.5 w-3.5 text-primary" />
              {t("ai.page.eyebrow")}
            </div>
            <h1 className="mt-6 text-[30px] font-black leading-[1.02] text-black">
              {t("ai.page.titleLine1")} <br />{t("ai.page.titleLine2")}
            </h1>
            <p className="mt-3 text-[13px] font-medium leading-6 text-black/80">
              {t("ai.page.description")}
            </p>
          </div>

          <div className="relative mt-5 grid grid-cols-2 gap-2.5">
            <span className="flex items-center gap-2 rounded-2xl bg-[#651d00] px-3 py-2 text-[11px] font-bold text-white">
              <Clock3 className="h-3.5 w-3.5 text-white" />
              {t("ai.page.under30Sec")}
            </span>
            <span className="flex items-center gap-2 rounded-2xl bg-[#651d00] px-3 py-2 text-[11px] font-bold text-white">
              <Star className="h-3.5 w-3.5 fill-pritext-primary text-white" />
              {t("ai.page.tailoredPicks")}
            </span>
          </div>
        </section>

        <section className="space-y-6 px-4 py-6">
          <div>
            <div className="flex items-end justify-between gap-3">
              <div>
                <p className="text-[10px] font-extrabold uppercase tracking-[0.18em] text-primary">
                  {t("ai.page.step01")}
                </p>
                <h2 className="mt-1 text-xl font-black tracking-[-0.02em] text-stone-950">
                  {t("ai.page.cravingTitle")}
                </h2>
              </div>
              <span className="text-[11px] font-semibold text-stone-400">{t("ai.page.pickOne")}</span>
            </div>

            <div className="mt-4 grid grid-cols-3 gap-2.5">
              {MOODS.map((option) => {
                const Icon = option.icon;
                const selected = option.value === mood;

                return (
                  <button
                    key={option.value}
                    type="button"
                    onClick={() => setMood(option.value)}
                    aria-pressed={selected}
                    className={"relative flex min-h-29 flex-col items-start justify-between overflow-hidden rounded-[18px] border p-3 text-left transition active:scale-[0.98] " + (selected
                      ? "border-primary bg-primary text-white shadow-[0_12px_28px_rgba(162,58,4,0.20)]"
                      : "border-border/80 bg-white text-stone-900 shadow-[0_8px_22px_rgba(28,25,23,0.04)]")}
                  >
                    {selected && (
                      <span className="absolute right-2 top-2 flex h-5 w-5 items-center justify-center rounded-full bg-white text-primary">
                        <Check className="h-3 w-3" strokeWidth={3} />
                      </span>
                    )}
                    <span
                      className={"flex h-9 w-9 items-center justify-center rounded-full " + (selected ? "bg-white/15" : "bg-app-soft text-primary")}
                    >
                      <Icon className="h-4 w-4" />
                    </span>
                    <span>
                      <strong className="block text-[12px] font-extrabold leading-tight">
                        {t("ai.moods." + option.value + ".label")}
                      </strong>
                      <span
                        className={"mt-1 block text-[9px] font-medium leading-tight " + (selected ? "text-white/70" : "text-stone-400")}
                      >
                        {t("ai.moods." + option.value + ".hint")}
                      </span>
                    </span>
                  </button>
                );
              })}
            </div>
          </div>

          <div className="rounded-[22px] border border-border/80 bg-white p-4 shadow-[0_12px_34px_rgba(28,25,23,0.05)]">
            <div className="flex items-center justify-between gap-4">
              <div>
                <p className="text-[10px] font-extrabold uppercase tracking-[0.18em] text-primary">
                  {t("ai.page.yourTable")}
                </p>
                <h2 className="mt-1 text-base font-extrabold text-stone-950">{t("ai.page.guestQuestion")}</h2>
              </div>
              <div className="flex items-center gap-3 rounded-full bg-app-soft p-1">
                <button
                  type="button"
                  onClick={() => setGuestCount((count) => Math.max(1, count - 1))}
                  className="flex h-8 w-8 items-center justify-center rounded-full bg-white text-stone-600 shadow-sm transition active:scale-95 disabled:opacity-40"
                  disabled={guestCount === 1}
                  aria-label={t("ai.page.decreaseGuests")}
                >
                  <Minus className="h-3.5 w-3.5" />
                </button>
                <span className="flex min-w-10 items-center justify-center gap-1 text-sm font-black text-stone-900">
                  <Users className="h-3.5 w-3.5 text-primary" />
                  {guestCount}
                </span>
                <button
                  type="button"
                  onClick={() => setGuestCount((count) => Math.min(12, count + 1))}
                  className="flex h-8 w-8 items-center justify-center rounded-full bg-primary text-white shadow-sm transition active:scale-95 disabled:opacity-40"
                  disabled={guestCount === 12}
                  aria-label={t("ai.page.increaseGuests")}
                >
                  <Plus className="h-3.5 w-3.5" />
                </button>
              </div>
            </div>

            <div className="my-4 h-px bg-border/70" />

            <p className="text-xs font-extrabold text-stone-800">{t("ai.page.hungerQuestion")}</p>
            <div className="mt-3 grid grid-cols-3 rounded-[14px] bg-app-soft p-1">
              {APPETITES.map((option) => (
                <button
                  key={option.value}
                  type="button"
                  onClick={() => setAppetite(option.value)}
                  className={"rounded-[11px] px-2 py-2.5 text-[10px] font-extrabold transition " + (appetite === option.value
                    ? "bg-white text-primary shadow-sm"
                    : "text-stone-500")}
                >
                  {t("ai.appetites." + option.value)}
                </button>
              ))}
            </div>
          </div>

          <div>
            <div className="flex items-center justify-between gap-3">
              <h2 className="text-sm font-extrabold text-stone-950">{t("ai.page.preferencesTitle")}</h2>
              <span className="text-[10px] font-semibold text-stone-400">{t("common.optional")}</span>
            </div>
            <div className="mt-3 flex flex-wrap gap-2">
              {DIETARY_OPTIONS.map((option) => (
                <button
                  key={option}
                  type="button"
                  onClick={() => setDietary(option)}
                  className={"rounded-full border px-3.5 py-2 text-[11px] font-bold transition active:scale-95 " + (dietary === option
                    ? "border-primary bg-[#f5e5d8] text-primary"
                    : "border-border bg-white text-stone-500")}
                >
                  {t("ai.dietary." + option)}
                </button>
              ))}
            </div>

            <div className="mt-4 rounded-[18px] border border-[#ead3bf] bg-white p-3.5 shadow-[0_10px_26px_rgba(71,38,20,0.05)]">
              <label className="text-xs font-extrabold text-stone-900" htmlFor="preference-note">
                {t("ai.page.noteLabel")}
              </label>
              <textarea
                id="preference-note"
                value={preferenceNote}
                onChange={(event) => setPreferenceNote(event.target.value)}
                rows={3}
                maxLength={220}
                placeholder={t("ai.page.notePlaceholder")}
                className="mt-2 min-h-[84px] w-full resize-none rounded-[14px] border border-border bg-[#fffaf6] px-3 py-2 text-xs font-medium leading-5 text-stone-800 outline-none transition placeholder:text-stone-400 focus:border-primary focus:bg-white focus:ring-2 focus:ring-primary/10"
              />
              <div className="mt-1 flex justify-end text-[10px] font-semibold text-stone-400">
                {preferenceNote.length}/220
              </div>
            </div>
          </div>

          <button
            type="button"
            onClick={createSuggestions}
            disabled={isCreating || menu.loading}
            className="group flex h-14 w-full items-center justify-between rounded-[18px] bg-primary px-5 text-white shadow-[0_14px_30px_rgba(162,58,4,0.28)] transition hover:bg-brand-deep active:scale-[0.99] disabled:cursor-wait disabled:opacity-70"
          >
            <span className="flex items-center gap-3">
              <span className="flex h-9 w-9 items-center justify-center rounded-full bg-white/15">
                {isCreating || menu.loading ? (
                  <LoaderCircle className="h-4 w-4 animate-spin" />
                ) : (
                  <WandSparkles className="h-4 w-4" />
                )}
              </span>
              <span className="text-left">
                <strong className="block text-[13px] font-extrabold">
                  {isCreating ? t("ai.page.composing") : t("ai.page.create")}
                </strong>
                <span className="mt-0.5 block text-[9px] font-semibold text-white/65">
                  {t("ai.page.curated")}
                </span>
              </span>
            </span>
            <ArrowRight className="h-5 w-5 transition group-hover:translate-x-0.5" />
          </button>
        </section>

        {showResults && (
          <section
            id="ai-results"
            className="scroll-mt-4 border-t border-border/70 bg-[#f4ede5] px-4 pb-7 pt-7 animate-fade-in-up"
          >
            <div className="flex items-start justify-between gap-4">
              <div>
                <div className="flex items-center gap-2 text-[10px] font-extrabold uppercase tracking-[0.18em] text-primary">
                  <Sparkles className="h-3.5 w-3.5" />
                  {t("ai.page.selectionEyebrow")}
                </div>
                <h2 className="mt-2 text-[26px] font-black leading-tight tracking-[-0.03em] text-stone-950">
                  {t("ai.page.selectionTitle")}
                </h2>
                <p className="mt-1 text-[11px] font-medium text-stone-500">
                  {recommendations.length > 0
                    ? t("ai.page.resultSummary", { count: recommendations.length, guestCount })
                    : t("ai.page.noMatches")}
                </p>
              </div>
              <button
                type="button"
                onClick={createSuggestions}
                disabled={isCreating}
                className="flex h-10 w-10 shrink-0 items-center justify-center rounded-full border border-border bg-white text-primary shadow-sm transition active:scale-95"
                aria-label={t("ai.page.refresh")}
              >
                <RefreshCw className={"h-4 w-4 " + (isCreating ? "animate-spin" : "")} />
              </button>
            </div>

            <div className="mt-5 space-y-3">
              {chatMessages.map((message) => (
                <div
                  key={message.id}
                  className={"flex items-start gap-3 " + (message.role === "user" ? "justify-end" : "")}
                >
                  <div className={"max-w-full rounded-[18px] px-4 py-3 shadow-[0_12px_30px_rgba(71,38,20,0.06)] " + (message.role === "assistant"
                    ? "rounded-tl-md bg-white text-stone-700 ring-1 ring-primary/10"
                    : "rounded-tr-md bg-primary text-white")}
                  >
                    {message.role === "assistant" ? (
                      <div>
                        <div className="prose prose-sm prose-invert prose-headings:font-bold prose-p:my-1 prose-ul:my-1 prose-li:my-0 prose-a:text-primary prose-a:no-underline">{formatAiMessage(message.content)}</div>
                        <div className="mt-3 flex flex-col gap-2">
                          {recommendations.map((item, index) => (
                            <article
                              key={item.id}
                              className="group relative grid grid-cols-[88px_1fr] gap-3 overflow-hidden rounded-[18px] border border-white/80 bg-white p-2.5 shadow-[0_12px_30px_rgba(71,38,20,0.08)]"
                            >
                              <button
                                type="button"
                                onClick={() => openItem(item)}
                                className="relative h-26 w-22 overflow-hidden rounded-[12px] bg-stone-100 text-left"
                                aria-label={t("ai.page.viewItem", { name: item.name })}
                              >
                                <img
                                  src={item.image}
                                  alt={item.name}
                                  onError={(event) => {
                                    event.currentTarget.onerror = null;
                                    event.currentTarget.src = DISH_IMAGE_FALLBACK;
                                  }}
                                  className="h-full w-full object-cover transition duration-500 group-hover:scale-105"
                                />
                                <span className="absolute left-2 top-2 flex h-6 min-w-6 items-center justify-center rounded-full bg-white/90 px-1.5 text-[10px] font-black text-primary shadow-sm backdrop-blur">
                                  {index + 1}
                                </span>
                              </button>

                              <div className="flex min-w-0 flex-col py-0.5">
                                <button
                                  type="button"
                                  onClick={() => openItem(item)}
                                  className="min-w-0 text-left"
                                >
                                  <span className="text-[9px] font-extrabold uppercase tracking-[0.14em] text-primary/70">
                                    {t("ai.roles." + getItemRoleKey(item, index, recommendations.length))}
                                  </span>
                                  <h3 className="mt-1 line-clamp-2 text-[14px] font-black leading-tight text-stone-950">
                                    {item.name}
                                  </h3>
                                </button>
                                <p className="mt-1 line-clamp-1 text-[10px] text-stone-400">
                                  {item.ingredients.slice(0, 3).join(" · ") || item.category}
                                </p>

                                <div className="mt-auto flex items-end justify-between gap-2 pt-2">
                                  <span className="text-[14px] font-black text-primary">
                                    {formatCurrency(item.price)}
                                  </span>
                                  <button
                                    type="button"
                                    onClick={() => cart.addToCart(item)}
                                    disabled={Boolean(item.isSoldOut)}
                                    className={`flex h-9 items-center gap-1.5 rounded-full px-3 text-[10px] font-extrabold shadow-sm transition active:scale-95 ${
                                      item.isSoldOut
                                        ? "cursor-not-allowed bg-stone-200 text-stone-500"
                                        : "bg-stone-950 text-white hover:bg-primary"
                                    }`}
                                  >
                                    {item.isSoldOut ? (
                                      t("menu.soldOut")
                                    ) : (
                                      <>
                                        <Plus className="h-3.5 w-3.5" />
                                        {t("ai.page.add")}
                                      </>
                                    )}
                                  </button>
                                </div>
                              </div>
                            </article>
                          ))}
                        </div>
                        {recommendations.length > 0 && (
                          <div className="mt-4 flex items-center justify-between rounded-[16px] border border-primary/10 bg-[#ead8c7] px-4 py-3">
                            <div>
                              <span className="block text-[9px] font-extrabold uppercase tracking-[0.14em] text-primary/70">
                                {t("ai.page.estimatedTotal")}
                              </span>
                              <strong className="mt-0.5 block text-lg font-black text-[#51200b]">
                                {formatCurrency(estimatedTotal)}
                              </strong>
                            </div>
                            <div className="text-right text-[9px] font-semibold leading-4 text-stone-500">
                              {t("ai.page.beforeTax")}
                              <br />
                              {t("ai.page.portionsMayVary")}
                            </div>
                          </div>
                        )}
                      </div>
                    ) : (
                      <p className="text-sm font-semibold leading-6">{message.content}</p>
                    )}
                  </div>
                </div>
              ))}

              {recommendations.length === 0 && !hasAssistantMessage && (
                <div className="rounded-[18px] border border-primary/10 bg-white px-5 py-7 text-center shadow-[0_12px_30px_rgba(71,38,20,0.06)]">
                  <Sparkles className="mx-auto h-5 w-5 text-primary/70" />
                  <p className="mt-3 text-sm font-extrabold text-stone-900">
                    {t("ai.page.noSuitableTitle")}
                  </p>
                  <p className="mx-auto mt-2 max-w-[260px] text-xs font-medium leading-5 text-stone-500">
                    {emptySuggestionMessage}
                  </p>
                </div>
              )}
            </div>

            {showResults && (
              <form
                className="mt-4 rounded-[18px] border border-white/80 bg-white p-2.5 shadow-[0_12px_30px_rgba(71,38,20,0.06)]"
                onSubmit={(event) => {
                  event.preventDefault();
                  void sendFollowUpMessage();
                }}
              >
                <div className="grid grid-cols-[1fr_auto] items-center gap-2">
                  <label className="sr-only" htmlFor="ai-follow-up">{t("ai.page.followUpLabel")}</label>
                  <textarea
                    id="ai-follow-up"
                    value={chatInput}
                    onChange={(event) => setChatInput(event.target.value)}
                    rows={2}
                    maxLength={240}
                    placeholder={t("ai.page.followUpPlaceholder")}
                    className="max-h-28 min-h-12 resize-none rounded-[14px] border border-border bg-[#fffaf6] px-3 py-2 text-xs font-medium leading-5 text-stone-800 outline-none transition placeholder:text-stone-400 focus:border-primary focus:bg-white focus:ring-2 focus:ring-primary/10"
                    disabled={isChatting}
                  />
                  <button
                    type="submit"
                    disabled={!chatInput.trim() || isChatting}
                    className="flex h-14 w-14 items-center justify-center rounded-[14px] bg-primary text-white shadow-sm transition active:scale-95 disabled:cursor-not-allowed disabled:opacity-50"
                    aria-label={t("ai.page.sendMessage")}
                  >
                    {isChatting ? (
                      <LoaderCircle className="h-5 w-5 animate-spin" />
                    ) : (
                      <SendHorizontal className="h-5 w-5" />
                    )}
                  </button>
                </div>
              </form>
            )}
          </section>
        )}
      </main>
    </HomeShell>
  );
}
