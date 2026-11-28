import { useState } from "react"
import { Gauge, HelpCircle, Lightbulb, Quote } from "lucide-react"
import { cn } from "../../lib/utils"
import { Sheet } from "../ui/Sheet"
import { AiBadge, AiFailure, AiLoading, Bone } from "./AiStates"
import { loadingLines } from "./aiCopy"
import { useRankExplanation } from "./useAi"
import type { Confidence, RankExplanation } from "../../schemas/aiSchema"

const triggerClass =
  "inline-flex cursor-pointer items-center gap-1.5 rounded-full border border-hairline-soft px-3 py-1.5 text-link-sm text-slate transition-colors hover:border-highlight/40 hover:text-ink focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-highlight"

// "Why here?" on one of the member's ranked films. Opens a drawer explaining the placement from
// their own reviews and comparisons. The request is made only once the drawer opens (enabled), and
// the answer is cached, so closing and reopening is instant.
export function WhyHereButton({ tmdbId, title, rank, className }: { tmdbId: number; title: string; rank?: number; className?: string }) {
  const [open, setOpen] = useState(false)
  return (
    <>
      <button type="button" onClick={() => setOpen(true)} aria-haspopup="dialog" className={cn(triggerClass, className)}>
        <HelpCircle className="size-3.5" aria-hidden="true" />
        Why Here?
        <span className="sr-only"> Explain where {title} is ranked</span>
      </button>
      {open && <RankExplanationSheet tmdbId={tmdbId} title={title} rank={rank} onClose={() => setOpen(false)} />}
    </>
  )
}

function RankExplanationSheet({ tmdbId, title, rank, onClose }: { tmdbId: number; title: string; rank?: number; onClose: () => void }) {
  const query = useRankExplanation(tmdbId, { enabled: true })
  return (
    <Sheet title={rank !== undefined ? `Why #${rank}?` : "Why here?"} description={title} onClose={onClose}>
      <div aria-live="polite" className="pt-2">
        {query.isPending && (
          <AiLoading label={`Explaining where ${title} sits`} lines={loadingLines.explain}>
            <div className="flex flex-col gap-3">
              <Bone className="h-6 w-full" />
              <Bone className="h-6 w-4/5" />
              <Bone className="mt-4 h-20 w-full rounded-2xl" />
              <Bone className="h-20 w-full rounded-2xl" />
            </div>
          </AiLoading>
        )}
        {query.isError && (
          <AiFailure compact error={query.error} onRetry={() => query.refetch()} retrying={query.isFetching} notFoundTitle="This film isn't ranked yet" />
        )}
        {query.isSuccess && <Explanation answer={query.data} />}
      </div>
    </Sheet>
  )
}

const confidenceMeta: Record<Confidence, { label: string; className: string }> = {
  HIGH: { label: "Confident read", className: "text-tier-liked border-tier-liked/40" },
  MEDIUM: { label: "Fair read", className: "text-tier-fine border-tier-fine/40" },
  LOW: { label: "Rough guess", className: "text-slate border-hairline-soft" },
}

function Explanation({ answer }: { answer: RankExplanation }) {
  const confidence = confidenceMeta[answer.confidence]
  return (
    <div className="flex flex-col gap-6">
      <div className="flex flex-wrap items-center gap-2">
        <AiBadge />
        <span className={cn("inline-flex items-center gap-1 rounded-full border px-2 py-0.5 text-micro-caps font-semibold uppercase tracking-wide", confidence.className)}>
          <Gauge className="size-3" aria-hidden="true" />
          {confidence.label}
        </span>
      </div>

      <p className="text-pretty text-subtitle leading-snug text-ink">{answer.summary}</p>

      {answer.confidence === "LOW" && (
        <p className="rounded-xl bg-hairline px-4 py-3 text-meta text-graphite">
          Not much to go on yet, so take this one lightly. A few words in your reviews make these sharper.
        </p>
      )}

      {answer.reasons.length > 0 && (
        <ol className="flex flex-col gap-3">
          {answer.reasons.map((r, i) => (
            <li key={i} className="flex flex-col gap-2.5 rounded-2xl border border-hairline-soft bg-hairline p-4">
              <p className="text-pretty text-body text-ink">{r.reason}</p>
              <q className="inline-flex max-w-full items-start gap-1.5 self-start rounded-lg bg-canvas px-2.5 py-1.5 text-meta italic text-graphite ring-1 ring-inset ring-hairline-soft [quotes:none]">
                <Quote className="mt-0.5 size-3 shrink-0 text-highlight" aria-hidden="true" />
                <span className="break-words">{r.evidence}</span>
              </q>
            </li>
          ))}
        </ol>
      )}

      {answer.tastePattern && (
        <div className="flex gap-3 rounded-2xl border border-highlight/30 bg-action/10 p-4">
          <Lightbulb className="mt-0.5 size-4 shrink-0 text-highlight" aria-hidden="true" />
          <div className="flex flex-col gap-1">
            <p className="text-micro-caps font-semibold uppercase tracking-wide text-slate">Pattern spotted</p>
            <p className="text-pretty text-body text-ink">{answer.tastePattern}</p>
          </div>
        </div>
      )}
    </div>
  )
}
