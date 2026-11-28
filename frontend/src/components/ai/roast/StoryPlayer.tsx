import { useEffect, useEffectEvent, useRef, useState, type PointerEvent as ReactPointerEvent } from "react"
import { AnimatePresence, animate, motion, type AnimationPlaybackControls } from "motion/react"
import { useReduceMotion } from "../useReduceMotion"
import { ChevronLeft, ChevronRight, Pause, Play, RotateCcw, X } from "lucide-react"
import { cn } from "../../../lib/utils"
import { buttonClass } from "../../ui/buttonClass"
import { AiBadge } from "../AiStates"
import { ShareButton } from "../ShareButton"
import type { RoastSlide, TasteRoast } from "../../../schemas/aiSchema"

const SLIDE_SECONDS = 6.5

// The Wrapped story: full-screen slides with a progress bar per slide, like the stories format
// people already know. Ways to move, so every input works:
//   tap or click: left third goes back, the rest goes forward
//   swipe left or right (touch or mouse drag)
//   arrow keys, or the visible Previous and Next buttons (keyboard and screen reader users)
//   hold anywhere on the slide: pauses auto-advance until released
// Auto-advance is optional (the pause button), and off from the start under reduced motion, so a
// slide never moves on before someone has finished reading it.
//
// A native <dialog> opened with showModal(): the page behind goes inert, Tab stays inside, Esc
// closes it, and focus returns to the Play button. Carousel semantics follow the WAI-ARIA APG:
// a region with aria-roledescription="carousel", each slide a group labelled "3 of 6", and slide
// changes announced only while auto-advance is off (announcing a timer every few seconds is noise).
export function StoryPlayer({ roast, periodLabel, onClose }: { roast: TasteRoast; periodLabel: string; onClose: () => void }) {
  const ref = useRef<HTMLDialogElement>(null)
  const reduce = useReduceMotion()
  const [index, setIndex] = useState(0)
  const [direction, setDirection] = useState<1 | -1>(1)
  const [autoplay, setAutoplay] = useState(!reduce)
  const [held, setHeld] = useState(false)
  const pointer = useRef<{ x: number; y: number; at: number } | null>(null)
  const total = roast.slides.length + 1
  const last = index === total - 1

  useEffect(() => {
    const dialog = ref.current
    const opener = document.activeElement instanceof HTMLElement ? document.activeElement : null
    if (dialog && !dialog.open) dialog.showModal()
    return () => opener?.focus()
  }, [])

  const go = (to: number) => {
    const next = Math.min(Math.max(to, 0), total - 1)
    if (next === index) return
    setDirection(next > index ? 1 : -1)
    setIndex(next)
  }

  const onKey = useEffectEvent((e: KeyboardEvent) => {
    if (e.altKey || e.ctrlKey || e.metaKey) return
    if (e.key === "ArrowRight") {
      e.preventDefault()
      go(index + 1)
    } else if (e.key === "ArrowLeft") {
      e.preventDefault()
      go(index - 1)
    }
  })
  useEffect(() => {
    const dialog = ref.current
    const listener = (e: KeyboardEvent) => onKey(e)
    dialog?.addEventListener("keydown", listener)
    return () => dialog?.removeEventListener("keydown", listener)
  }, [])

  // A press that ends quickly without moving is a tap; one that moved sideways is a swipe; one held
  // longer only paused. Buttons and links inside a slide (Share, Replay) keep their own clicks.
  const onPointerDown = (e: ReactPointerEvent<HTMLDivElement>) => {
    if ((e.target as HTMLElement).closest("button, a")) return
    pointer.current = { x: e.clientX, y: e.clientY, at: performance.now() }
    setHeld(true)
  }
  const onPointerUp = (e: ReactPointerEvent<HTMLDivElement>) => {
    const start = pointer.current
    pointer.current = null
    setHeld(false)
    if (!start) return
    const dx = e.clientX - start.x
    const dy = e.clientY - start.y
    if (Math.abs(dx) > 48 && Math.abs(dx) > Math.abs(dy)) {
      go(dx < 0 ? index + 1 : index - 1)
      return
    }
    if (performance.now() - start.at < 400 && Math.abs(dx) < 10) {
      const box = e.currentTarget.getBoundingClientRect()
      go(e.clientX - box.left < box.width / 3 ? index - 1 : index + 1)
    }
  }
  const onPointerCancel = () => {
    pointer.current = null
    setHeld(false)
  }

  const paused = held || !autoplay || last
  // The yellow and paper slides are light: the controls drawn over them switch to dark ink.
  const light = !last && (TREATMENTS[index % TREATMENTS.length] === "block" || TREATMENTS[index % TREATMENTS.length] === "paper")

  return (
    <dialog
      ref={ref}
      aria-label={`Your Wrapped, ${periodLabel}`}
      onClose={onClose}
      className="fixed inset-0 m-0 h-[100dvh] max-h-none w-full max-w-none overscroll-contain bg-night p-0 text-ink backdrop:bg-night"
    >
      <div data-surface="stage" className="relative mx-auto flex h-full w-full flex-col overflow-hidden bg-night sm:my-6 sm:h-[calc(100dvh-3rem)] sm:max-w-[30rem] sm:rounded-3xl sm:ring-1 sm:ring-hairline-soft">
        {/* Progress: one bar per slide. Past slides full, the current one filling, later ones empty. */}
        <div aria-hidden="true" className="absolute inset-x-0 top-0 z-20 flex gap-1.5 px-4 pt-[max(0.75rem,env(safe-area-inset-top))]">
          {Array.from({ length: total }, (_, i) => (
            <ProgressBar
              key={i === index ? `active-${index}` : i}
              state={i < index ? "done" : i === index ? "active" : "todo"}
              animated={autoplay && !last}
              paused={paused}
              light={light}
              onDone={() => go(index + 1)}
            />
          ))}
        </div>

        <div className="absolute inset-x-0 top-0 z-20 flex items-center justify-between gap-3 px-3 pt-[max(1.75rem,calc(env(safe-area-inset-top)+1rem))]">
          <div className="flex items-center gap-2 pl-1">
            <AiBadge className={light ? "border-night/25 bg-white/30 text-night" : "border-white/20 bg-black/20 text-white/80"} />
            <span className={cn("text-meta", light ? "text-night/80" : "text-white/80")}>{periodLabel}</span>
          </div>
          <div className="flex items-center gap-1">
            {!last && (
              <button type="button" onClick={() => setAutoplay((a) => !a)} aria-pressed={!autoplay} aria-label={autoplay ? "Pause auto-advance" : "Play auto-advance"} className={chromeOn(light)}>
                {autoplay ? <Pause className="size-5" aria-hidden="true" /> : <Play className="size-5" aria-hidden="true" />}
              </button>
            )}
            <button type="button" onClick={() => ref.current?.close()} aria-label="Close Wrapped" className={chromeOn(light)}>
              <X className="size-5" aria-hidden="true" />
            </button>
          </div>
        </div>

        <div
          role="region"
          aria-roledescription="carousel"
          aria-label={`Your Wrapped, ${periodLabel}`}
          onPointerDown={onPointerDown}
          onPointerUp={onPointerUp}
          onPointerCancel={onPointerCancel}
          onPointerLeave={onPointerCancel}
          className="relative flex-1 cursor-pointer touch-pan-y select-none overscroll-contain [-webkit-tap-highlight-color:transparent]"
        >
          <div aria-live={autoplay ? "off" : "polite"} className="absolute inset-0">
            <AnimatePresence mode="wait" initial={false}>
              <motion.div
                key={index}
                role="group"
                aria-roledescription="slide"
                aria-label={`${index + 1} of ${total}`}
                initial={reduce ? { opacity: 0 } : { opacity: 0, x: direction * 40, scale: 0.98 }}
                animate={{ opacity: 1, x: 0, scale: 1 }}
                exit={reduce ? { opacity: 0 } : { opacity: 0, x: direction * -40 }}
                transition={{ duration: 0.22, ease: [0.16, 1, 0.3, 1] }}
                className="absolute inset-0"
              >
                {last ? (
                  <PersonaSlide roast={roast} periodLabel={periodLabel} onReplay={() => go(0)} onDone={() => ref.current?.close()} />
                ) : (
                  <StatSlide slide={roast.slides[index]} treatment={index % TREATMENTS.length} />
                )}
              </motion.div>
            </AnimatePresence>
          </div>
        </div>

        <div className="relative z-20 flex items-center justify-between gap-3 px-3 pb-[max(0.75rem,env(safe-area-inset-bottom))] pt-2">
          <button type="button" onClick={() => go(index - 1)} disabled={index === 0} aria-label="Previous slide" className={chromeButton}>
            <ChevronLeft className="size-5" aria-hidden="true" />
          </button>
          <p className="text-meta tabular-nums text-white/70">
            {held ? "Paused" : `${index + 1} / ${total}`}
          </p>
          <button type="button" onClick={() => go(index + 1)} disabled={last} aria-label="Next slide" className={chromeButton}>
            <ChevronRight className="size-5" aria-hidden="true" />
          </button>
        </div>
      </div>
    </dialog>
  )
}

const chromeButton =
  "grid size-10 cursor-pointer place-items-center rounded-full text-white/85 transition-colors hover:bg-white/10 hover:text-white focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-white disabled:cursor-not-allowed disabled:opacity-30"

function chromeOn(light: boolean) {
  return light ? cn(chromeButton, "text-night hover:bg-night/10 hover:text-night focus-visible:outline-night") : chromeButton
}

// One segment of the progress strip. The active segment's fill is an imperative Motion animation
// (scaleX, so it stays on the compositor) that can be paused mid-way and resumed, which a CSS
// transition can't do. Its end moves the story on.
function ProgressBar({ state, animated, paused, light, onDone }: { state: "done" | "active" | "todo"; animated: boolean; paused: boolean; light: boolean; onDone: () => void }) {
  const fill = useRef<HTMLSpanElement>(null)
  const controls = useRef<AnimationPlaybackControls | null>(null)
  const done = useEffectEvent(onDone)

  useEffect(() => {
    const el = fill.current
    if (state !== "active" || !animated || !el) return
    let cancelled = false
    const run = animate(el, { scaleX: [0, 1] }, { duration: SLIDE_SECONDS, ease: "linear" })
    controls.current = run
    run.then(() => {
      if (!cancelled) done()
    })
    return () => {
      cancelled = true
      run.stop()
      controls.current = null
    }
  }, [state, animated])

  useEffect(() => {
    if (paused) controls.current?.pause()
    else controls.current?.play()
  }, [paused])

  const full = state === "done" || (state === "active" && !animated)
  return (
    <span className={cn("h-1 flex-1 overflow-hidden rounded-full", light ? "bg-night/20" : "bg-white/25")}>
      <span ref={fill} className={cn("block h-full origin-left rounded-full", light ? "bg-night" : "bg-white")} style={{ transform: `scaleX(${full ? 1 : 0})` }} />
    </span>
  )
}

// Four looks, cycled by slide number, so no two neighbours share a treatment. All from the theme:
// the night stage, the yellow action colour and the paper white.
const TREATMENTS = ["spotlight", "block", "paper", "outline"] as const

function StatSlide({ slide, treatment }: { slide: RoastSlide; treatment: number }) {
  const kind = TREATMENTS[treatment]

  if (kind === "block") {
    return (
      <div className="flex h-full flex-col justify-end gap-6 bg-action px-7 pb-10 pt-24 text-on-action">
        <span className="self-start rounded-full border-2 border-on-action/80 px-4 py-1.5 text-body-tight font-semibold">{slide.referencedStat}</span>
        <h2 className="text-balance text-[clamp(2.4rem,9vw,3.5rem)] break-words font-black leading-[0.95] tracking-tight">{slide.headline}</h2>
        <p className="max-w-[34ch] text-pretty text-body text-on-action/85">{slide.body}</p>
      </div>
    )
  }

  if (kind === "paper") {
    return (
      <div className="relative flex h-full flex-col justify-center gap-5 bg-paper px-7 pb-10 pt-24 text-night">
        <span className="absolute right-6 top-28 rotate-6 rounded-xl bg-action px-4 py-2 text-body-tight font-bold text-on-action shadow-lg">
          {slide.referencedStat}
        </span>
        <h2 className="mt-16 text-balance text-[clamp(2.2rem,8.5vw,3.25rem)] break-words font-bold leading-[1] tracking-tight">{slide.headline}</h2>
        <p className="max-w-[34ch] text-pretty text-body text-night/75">{slide.body}</p>
      </div>
    )
  }

  if (kind === "outline") {
    return (
      <div className="flex h-full flex-col justify-between gap-6 bg-night-raised px-7 pb-10 pt-24">
        {/* Top-anchored caps with a rule beneath: a different silhouette from the spotlight slide. */}
        <p className="break-words border-b-4 border-action pb-4 text-[clamp(2.75rem,13vw,4.75rem)] font-black uppercase leading-[0.9] tracking-tight text-action">
          {slide.referencedStat}
        </p>
        <div className="flex flex-col gap-4">
          <h2 className="text-balance text-[clamp(1.9rem,7vw,2.75rem)] break-words font-bold leading-[1.02] tracking-tight text-white">{slide.headline}</h2>
          <p className="max-w-[34ch] text-pretty text-body text-white/75">{slide.body}</p>
        </div>
      </div>
    )
  }

  return (
    <div className="flex h-full flex-col justify-center gap-5 bg-night px-7 pb-10 pt-24">
      <p className="text-balance text-[clamp(3rem,14vw,5rem)] break-words font-black leading-[0.9] tracking-tight text-action">{slide.referencedStat}</p>
      <h2 className="text-balance text-[clamp(1.8rem,7vw,2.5rem)] break-words font-bold leading-[1.05] tracking-tight text-white">{slide.headline}</h2>
      <p className="max-w-[34ch] text-pretty text-body text-white/75">{slide.body}</p>
    </div>
  )
}

function PersonaSlide({ roast, periodLabel, onReplay, onDone }: { roast: TasteRoast; periodLabel: string; onReplay: () => void; onDone: () => void }) {
  const reduce = useReduceMotion()
  return (
    <div className="relative flex h-full flex-col justify-center gap-6 overflow-hidden bg-night px-7 pb-10 pt-24">
      <div aria-hidden="true" className="pointer-events-none absolute -right-24 -top-10 size-80 rounded-full bg-action/25 blur-[90px]" />
      <p className="text-eyebrow uppercase text-white/70">Your {periodLabel} persona</p>
      <motion.h2
        initial={reduce ? false : { opacity: 0, y: 24, scale: 0.96 }}
        animate={{ opacity: 1, y: 0, scale: 1 }}
        transition={{ type: "spring", stiffness: 180, damping: 18, delay: 0.15 }}
        className="text-balance break-words text-[clamp(2.5rem,10vw,3.75rem)] font-black leading-[0.95] tracking-tight text-action"
      >
        {roast.personaTitle}
      </motion.h2>
      <p className="max-w-[34ch] text-pretty text-subtitle leading-snug text-white/85">{roast.personaReason}</p>
      <div className="mt-2 flex flex-wrap items-start gap-3">
        <ShareButton
          variant="primary"
          title="My Verdix Wrapped"
          text={`My Verdix Wrapped for ${periodLabel}: I'm “${roast.personaTitle}”. ${roast.personaReason}`}
          url={`${window.location.origin}/`}
        />
        <button type="button" onClick={onReplay} className={buttonClass("ghost")}>
          <RotateCcw className="size-4" aria-hidden="true" />
          Replay
        </button>
        <button type="button" onClick={onDone} className={cn(buttonClass("text-link"), "h-12 px-3 text-white/80 sm:h-10")}>
          Done
        </button>
      </div>
    </div>
  )
}
