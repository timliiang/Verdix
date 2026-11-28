import { useEffect, useState, type ReactNode } from "react"
import { Link } from "react-router-dom"
import { Clapperboard, Hourglass, RotateCw, Sparkles, Popcorn } from "lucide-react"
import { AnimatePresence, motion } from "motion/react"
import { useReduceMotion } from "./useReduceMotion"
import { buttonClass } from "../ui/buttonClass"
import { cn } from "../../lib/utils"
import { clockAt, retryPhrase } from "./aiCopy"
import type { AiRequestError } from "../../api/aiError"

// The shared pieces every AI screen uses: the badge, the loading state, and one failure component
// that picks the right screen for a 422, 429, 404 or 5xx. Each feature supplies only its own
// skeleton and copy, so the five features fail and wait the same way.

// "AI" label for anything the model wrote, so nobody mistakes a generated line for a fact Verdix
// stored. Icon plus word: never colour or icon alone.
export function AiBadge({ className }: { className?: string }) {
  return (
    <span
      className={cn(
        "inline-flex items-center gap-1 rounded-full border border-hairline-soft bg-canvas/60 px-2 py-0.5 text-micro-caps font-semibold uppercase tracking-wide text-slate",
        className,
      )}
    >
      <Sparkles className="size-3 text-highlight" strokeWidth={2} aria-hidden="true" />
      AI
      <span className="sr-only">generated</span>
    </span>
  )
}

// Skeleton plus a rotating line of copy. The skeleton (children) matches the final layout so
// nothing jumps when the answer lands. The rotating line is decorative (aria-hidden): a screen
// reader hears the label once, not a new sentence every two seconds.
export function AiLoading({ label, lines, children, className }: { label: string; lines: readonly string[]; children?: ReactNode; className?: string }) {
  const [index, setIndex] = useState(0)
  const reduce = useReduceMotion()

  useEffect(() => {
    const timer = window.setInterval(() => setIndex((i) => (i + 1) % lines.length), 2400)
    return () => window.clearInterval(timer)
  }, [lines.length])

  return (
    <div role="status" aria-busy="true" className={cn("flex flex-col gap-6", className)}>
      <span className="sr-only">{label}</span>
      <div aria-hidden="true" className="flex min-h-6 items-center gap-2 text-body-tight text-graphite">
        <Sparkles className="size-4 shrink-0 text-highlight motion-safe:animate-pulse" strokeWidth={1.75} />
        <AnimatePresence mode="wait" initial={false}>
          <motion.span
            key={index}
            initial={reduce ? false : { opacity: 0, y: 6 }}
            animate={{ opacity: 1, y: 0 }}
            exit={reduce ? undefined : { opacity: 0, y: -6 }}
            transition={{ duration: 0.25, ease: [0.16, 1, 0.3, 1] }}
          >
            {lines[index]}
          </motion.span>
        </AnimatePresence>
      </div>
      {children && <div aria-hidden="true">{children}</div>}
    </div>
  )
}

// A grey block for skeletons. Pulses only when motion is allowed.
export function Bone({ className }: { className?: string }) {
  return <div className={cn("rounded-lg bg-surface-cool motion-safe:animate-pulse", className)} />
}

interface AiFailureProps {
  error: AiRequestError
  onRetry: () => void
  retrying?: boolean
  // compact: inside a drawer or the tiebreaker card, rather than a whole page.
  compact?: boolean
  // What "not enough data" should send them to do. Defaults to ranking more films.
  emptyAction?: ReactNode
  // Overrides for this feature's 404 (the rank explanation: "not on your list").
  notFoundTitle?: string
}

// Picks the screen for an AI failure. Never shows raw server text for a 5xx; a 422 shows the
// backend's sentence because it was written for people ("You need at least 5 ranked films").
export function AiFailure({ error, onRetry, retrying = false, compact = false, emptyAction, notFoundTitle }: AiFailureProps) {
  switch (error.kind) {
    case "not-enough-data":
      return (
        <AiPanel
          compact={compact}
          icon={<Popcorn />}
          title="Not enough to go on yet"
          body={error.serverMessage ?? "Rank a few more films and this unlocks."}
          action={
            emptyAction ?? (
              <Link to="/movies" className={buttonClass("primary")}>
                Rank More Films
              </Link>
            )
          }
        />
      )
    case "rate-limited":
      return <RateLimited compact={compact} seconds={error.retryAfterSeconds} onRetry={onRetry} />
    case "not-found":
      return <AiPanel compact={compact} icon={<Clapperboard />} title={notFoundTitle ?? "Nothing here yet"} body={error.serverMessage ?? "That film isn't on your ranked list."} />
    case "forbidden":
      return <AiPanel compact={compact} icon={<Clapperboard />} title="That's not your guest list" body={error.serverMessage ?? "You can only invite people whose reviews you can see."} />
    case "invalid":
      return <AiPanel compact={compact} icon={<Clapperboard />} title="Something in that request was off" body={error.serverMessage ?? "Check the details and try again."} />
    default:
      return (
        <AiPanel
          compact={compact}
          icon={<Clapperboard />}
          title={error.kind === "network" ? "We lost the signal" : "Our critic walked out mid-screening"}
          body={
            error.kind === "network"
              ? "Verdix couldn't be reached. Check your connection and try again."
              : "Sorry about that. The answer came back garbled, which is on us, not you. Another try usually works."
          }
          action={<RetryButton onRetry={onRetry} retrying={retrying} />}
        />
      )
  }
}

export function RetryButton({ onRetry, retrying, disabled = false, label = "Try Again" }: { onRetry: () => void; retrying?: boolean; disabled?: boolean; label?: string }) {
  return (
    <button type="button" onClick={onRetry} disabled={disabled || retrying} className={buttonClass("primary", "disabled:cursor-not-allowed")}>
      <RotateCw className={cn("size-4", retrying && "motion-safe:animate-spin")} aria-hidden="true" />
      {retrying ? "Retrying…" : label}
    </button>
  )
}

// 429. Says when, as a clock time and a relative phrase, and keeps the retry button disabled until
// then: pressing it sooner would only spend another request on the same 429.
function RateLimited({ seconds, onRetry, compact }: { seconds: number | null; onRetry: () => void; compact: boolean }) {
  const wait = seconds ?? 60
  const [readyAt] = useState(() => Date.now() + wait * 1000)
  const [ready, setReady] = useState(false)

  useEffect(() => {
    const timer = window.setTimeout(() => setReady(true), Math.max(0, readyAt - Date.now()))
    return () => window.clearTimeout(timer)
  }, [readyAt])

  return (
    <AiPanel
      compact={compact}
      icon={<Hourglass />}
      title="Slow down, critic."
      body={
        ready
          ? "You're clear to go again."
          : `You've used this hour's AI requests. Try again ${retryPhrase(wait)}, around ${clockAt(readyAt)}.`
      }
      action={<RetryButton onRetry={onRetry} disabled={!ready} label={ready ? "Try Again" : `Back at ${clockAt(readyAt)}`} />}
    />
  )
}

function AiPanel({ icon, title, body, action, compact }: { icon: ReactNode; title: string; body: string; action?: ReactNode; compact: boolean }) {
  return (
    <div
      role="alert"
      className={cn(
        "flex flex-col items-start gap-4 rounded-2xl border border-dashed border-hairline-soft",
        compact ? "p-5" : "px-6 py-10 sm:px-10 sm:py-14",
      )}
    >
      <span aria-hidden="true" className={cn("text-slate [&_svg]:stroke-[1.5]", compact ? "[&_svg]:size-7" : "[&_svg]:size-10")}>
        {icon}
      </span>
      <div className="flex max-w-[52ch] flex-col gap-2">
        {compact ? (
          <h3 className="text-balance text-body-tight font-bold text-ink">{title}</h3>
        ) : (
          <h2 className="text-balance text-heading-sm font-bold text-ink">{title}</h2>
        )}
        <p className="text-pretty text-body text-graphite">{body}</p>
      </div>
      {action}
    </div>
  )
}
