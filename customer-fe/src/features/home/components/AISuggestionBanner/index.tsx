import { ArrowRight, Bot, Utensils } from "lucide-react"
import { useEffect, useMemo, useState } from "react"
import { useTranslation } from "react-i18next"
import { Link, type To } from "react-router-dom"

interface AISuggestionBannerProps {
  aiSuggestionTarget: To
}

const AISuggestionBanner = ({ aiSuggestionTarget }: AISuggestionBannerProps) => {
  const { t } = useTranslation()
  const aiMessage = t("ai.banner.message")
  const prefersReducedMotion = useMemo(
    () => window.matchMedia("(prefers-reduced-motion: reduce)").matches,
    [],
  )
  const [typedMessage, setTypedMessage] = useState(() => prefersReducedMotion ? aiMessage : "")

  useEffect(() => {
    let characterIndex = prefersReducedMotion ? aiMessage.length : 0
    const typingTimer = window.setInterval(() => {
      setTypedMessage(aiMessage.slice(0, characterIndex))

      if (characterIndex >= aiMessage.length) {
        window.clearInterval(typingTimer)
      }

      characterIndex += 1
    }, prefersReducedMotion ? 0 : 32)

    return () => window.clearInterval(typingTimer)
  }, [aiMessage, prefersReducedMotion])

  return (
    <section className="px-4 pt-4">
      <Link
        to={aiSuggestionTarget}
        className="group relative block overflow-hidden rounded-4xl border border-[#e5cbb5] bg-white px-5 py-5 text-stone-950 shadow-[0_16px_40px_rgba(112,55,20,0.10)] transition duration-300 hover:-translate-y-0.5 hover:shadow-[0_20px_48px_rgba(112,55,20,0.15)] active:scale-[0.99]"
      >
        <span className="absolute inset-y-0 left-0 w-1.5 bg-primary" />

        <div className="relative">
          <div className="flex items-center justify-between gap-3">
            <div className="flex items-center gap-2 text-[10px] font-extrabold uppercase tracking-[0.18em] text-primary">
              <span className="flex h-7 w-7 items-center justify-center rounded-full bg-primary text-white">
                <Utensils className="h-3 w-3" strokeWidth={2.4} />
              </span>
              {t("ai.banner.eyebrow")}
            </div>
          </div>

          <h2 className="mt-4 max-w-70 text-xl font-black leading-[1.04] tracking-[-0.02em] text-[#3d2518]">
            {t("ai.banner.title")}
          </h2>
          <p className="mt-4 flex items-start gap-3">
            <Bot className="mt-3 h-7 w-7 shrink-0 text-primary" />
            <span className="flex min-h-17.5 flex-1 items-start rounded-[14px] bg-primary px-4 py-3 text-sm font-semibold leading-relaxed text-white">
              <span className="sr-only">{aiMessage}</span>
              <span aria-hidden="true">
                {typedMessage}
                <span className="ml-0.5 inline-block h-2.5 w-px translate-y-0.5 animate-pulse bg-white/90" />
              </span>
            </span>
          </p>

          <div className="mt-4 flex items-center justify-end gap-2 text-xs font-extrabold text-primary">
            <span>{t("ai.banner.cta")}</span>
            <ArrowRight className="h-3.5 w-3.5" strokeWidth={2.5} />
          </div>
        </div>
      </Link>
    </section>
  )
}

export default AISuggestionBanner
