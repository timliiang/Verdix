import { useMemo, useState } from "react"
import { useSearchParams } from "react-router-dom"
import { motion } from "motion/react"
import { useReduceMotion } from "../components/ai/useReduceMotion"
import { Play, RotateCcw } from "lucide-react"
import { AiPageFrame } from "../components/ai/AiPageFrame"
import { AiBadge, AiFailure, AiLoading, Bone } from "../components/ai/AiStates"
import { loadingLines } from "../components/ai/aiCopy"
import { StoryPlayer } from "../components/ai/roast/StoryPlayer"
import { isPeriodChoice, periodsFor, type Period } from "../components/ai/roast/periods"
import { useTasteRoast } from "../components/ai/useAi"
import { buttonClass } from "../components/ui/buttonClass"
import { cn } from "../lib/utils"

// /wrapped, signed-in only. A Spotify-Wrapped-style roast of the member's taste for a month or a
// year. The page itself is the cover: pick a period, then Play opens the full-screen story
// (StoryPlayer). It never starts on its own, so arriving here doesn't trap anyone in a dialog.
//
// The period lives in the URL (?period=last-month), so Back and a shared link land on the same one.
export default function WrappedPage() {
  const [params, setParams] = useSearchParams()
  const periods = useMemo(() => periodsFor(), [])
  const raw = params.get("period")
  const period = periods.find((p) => p.choice === (isPeriodChoice(raw) ? raw : "this-month")) ?? periods[0]
  const roast = useTasteRoast(period.value)
  const [playing, setPlaying] = useState(false)
  const [played, setPlayed] = useState(false)

  const choose = (p: Period) => {
    const next = new URLSearchParams(params)
    next.set("period", p.choice)
    setParams(next, { replace: true })
  }

  return (
    <AiPageFrame documentTitle="Wrapped">
      <header className="flex flex-col gap-4">
        <AiBadge className="self-start" />
        <h1 className="text-balance text-display-sm font-bold text-ink sm:text-display">Wrapped</h1>
        <p className="max-w-[52ch] text-pretty text-body text-graphite">
          Your viewing, summed up and gently roasted. Pick a stretch of time.
        </p>
      </header>

      <PeriodPicker periods={periods} value={period} onChange={choose} />

      <section aria-labelledby="wrapped-cover" className="mt-8">
        <h2 id="wrapped-cover" className="sr-only">
          {period.long}
        </h2>

        {roast.isPending && (
          <AiLoading label={`Writing your Wrapped for ${period.long}`} lines={loadingLines.roast}>
            <CoverSkeleton />
          </AiLoading>
        )}

        {roast.isError && <AiFailure error={roast.error} onRetry={() => roast.refetch()} retrying={roast.isFetching} />}

        {roast.isSuccess && (
          <Cover
            period={period}
            slides={roast.data.slides.length}
            persona={played ? roast.data.personaTitle : null}
            onPlay={() => setPlaying(true)}
          />
        )}
      </section>

      {playing && roast.isSuccess && (
        <StoryPlayer
          roast={roast.data}
          periodLabel={period.long}
          onClose={() => {
            setPlaying(false)
            setPlayed(true)
          }}
        />
      )}
    </AiPageFrame>
  )
}

// Three periods as a radio group: native radios (arrow keys move between them, the group is one
// tab stop), drawn as a segmented control.
function PeriodPicker({ periods, value, onChange }: { periods: Period[]; value: Period; onChange: (p: Period) => void }) {
  return (
    <fieldset className="mt-8">
      <legend className="sr-only">Period</legend>
      <div className="inline-flex flex-wrap gap-1 rounded-2xl border border-hairline-soft bg-hairline p-1">
        {periods.map((p) => (
          <label
            key={p.choice}
            className={cn(
              "relative cursor-pointer rounded-xl px-4 py-2.5 text-link-sm transition-colors has-[:focus-visible]:outline-2 has-[:focus-visible]:outline-offset-2 has-[:focus-visible]:outline-highlight",
              p.choice === value.choice ? "bg-action text-on-action" : "text-slate hover:text-ink",
            )}
          >
            <input
              type="radio"
              name="period"
              value={p.choice}
              checked={p.choice === value.choice}
              onChange={() => onChange(p)}
              aria-label={`${p.label}, ${p.long}`}
              className="sr-only"
            />
            {p.label}
          </label>
        ))}
      </div>
    </fieldset>
  )
}

function Cover({ period, slides, persona, onPlay }: { period: Period; slides: number; persona: string | null; onPlay: () => void }) {
  const reduce = useReduceMotion()
  return (
    <motion.div
      data-surface="stage"
      initial={reduce ? false : { opacity: 0, y: 16 }}
      animate={{ opacity: 1, y: 0 }}
      transition={{ type: "spring", stiffness: 220, damping: 26 }}
      className="relative isolate grid overflow-hidden rounded-3xl bg-night text-white md:grid-cols-[1.4fr_1fr]"
    >
      <div aria-hidden="true" className="pointer-events-none absolute -left-20 -top-24 -z-10 size-96 rounded-full bg-action/30 blur-[110px]" />
      <div className="flex flex-col gap-6 p-7 sm:p-10 lg:p-14">
        <p className="text-eyebrow uppercase text-white/70">{period.long}</p>
        <p className="text-balance text-[clamp(2.5rem,7vw,4.5rem)] font-black leading-[0.92] tracking-tight">
          Your {period.choice === "this-year" ? "year" : "month"},{" "}
          <br />
          <span className="text-action">roasted.</span>
        </p>
        <p className="max-w-[40ch] text-pretty text-body text-white/75">
          {persona ? (
            <>
              You came out as <strong className="font-semibold text-white">{persona}</strong>. Watch it again, or share it.
            </>
          ) : (
            `${slides} slides and a persona at the end. Tap through at your own pace, or let it play.`
          )}
        </p>
        <button type="button" onClick={onPlay} className={buttonClass("primary", "self-start")}>
          {persona ? <RotateCcw className="size-4" aria-hidden="true" /> : <Play className="size-4 fill-current" aria-hidden="true" />}
          {persona ? "Play Again" : "Play Wrapped"}
        </button>
      </div>
      {/* A fanned stack of blank story cards: a hint of the format, not a fake screenshot. */}
      <div aria-hidden="true" className="relative hidden min-h-72 md:block">
        <div className="absolute right-[38%] top-1/2 h-64 w-40 -translate-y-1/2 -rotate-12 rounded-2xl bg-paper/90 shadow-2xl" />
        <div className="absolute right-[24%] top-1/2 h-64 w-40 -translate-y-[54%] rotate-3 rounded-2xl bg-night-raised ring-1 ring-white/10 shadow-2xl" />
        <div className="absolute right-[10%] top-1/2 h-64 w-40 -translate-y-1/2 rotate-[14deg] rounded-2xl bg-action shadow-2xl" />
      </div>
    </motion.div>
  )
}

function CoverSkeleton() {
  return (
    <div className="grid gap-6 rounded-3xl border border-hairline-soft bg-hairline p-7 sm:p-10 md:grid-cols-[1.4fr_1fr]">
      <div className="flex flex-col gap-5">
        <Bone className="h-4 w-28" />
        <Bone className="h-14 w-4/5" />
        <Bone className="h-14 w-2/5" />
        <Bone className="h-4 w-3/5" />
        <Bone className="h-10 w-40 rounded-xl" />
      </div>
      <Bone className="hidden h-64 md:block" />
    </div>
  )
}
