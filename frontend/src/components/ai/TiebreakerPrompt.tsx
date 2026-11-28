import { useId, useState } from "react"
import { AnimatePresence, motion } from "motion/react"
import { useReduceMotion } from "./useReduceMotion"
import { ChevronDown, Sparkles, X } from "lucide-react"
import { cn } from "../../lib/utils"
import { AiBadge, AiFailure, AiLoading, Bone } from "./AiStates"
import { loadingLines } from "./aiCopy"
import { useTiebreaker } from "./useAi"

const quietButton =
  "inline-flex cursor-pointer items-center gap-1.5 rounded-inline px-1 py-1 text-link-sm text-slate transition-colors hover:text-ink focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-highlight disabled:cursor-not-allowed disabled:opacity-40"

// "Can't decide?" for a head-to-head. Asks the model for one question that might separate the two
// films, and shows it in a neutral card between them. It never answers for the member and never
// marks either film: the point is a better question, not a verdict.
//
// movieAId and movieBId are TMDB ids. The parent keys this by the pair, so a new pairing starts
// with the button again rather than a question about the previous two films.
export function TiebreakerPrompt({ movieAId, movieBId }: { movieAId: number; movieBId: number }) {
  const tiebreaker = useTiebreaker()
  const [open, setOpen] = useState(false)
  const [showFollowUp, setShowFollowUp] = useState(false)
  const followUpId = useId()
  const reduce = useReduceMotion()

  const ask = () => {
    setOpen(true)
    setShowFollowUp(false)
    tiebreaker.mutate({ movieAId, movieBId })
  }

  if (!open) {
    return (
      <button type="button" onClick={ask} className={quietButton}>
        <Sparkles className="size-3.5 text-highlight" aria-hidden="true" />
        Can't Decide?
      </button>
    )
  }

  return (
    <motion.section
      aria-label="Tiebreaker question"
      initial={reduce ? false : { opacity: 0, y: -8, scale: 0.98 }}
      animate={{ opacity: 1, y: 0, scale: 1 }}
      transition={{ type: "spring", stiffness: 420, damping: 32 }}
      className="relative w-full rounded-2xl border border-hairline-soft bg-canvas p-4 shadow-lg sm:p-5"
    >
      {/* A notch pointing up at the gap between the posters: the question is about both, equally. */}
      <span aria-hidden="true" className="absolute -top-1.5 left-1/2 size-3 -translate-x-1/2 rotate-45 border-l border-t border-hairline-soft bg-canvas" />
      <div className="mb-3 flex items-center justify-between gap-3">
        <AiBadge />
        <button type="button" onClick={() => setOpen(false)} aria-label="Hide tiebreaker" className={cn(quietButton, "p-1.5")}>
          <X className="size-4" aria-hidden="true" />
        </button>
      </div>

      <div aria-live="polite">
        {tiebreaker.isPending && (
          <AiLoading label="Thinking of a tiebreaker question" lines={loadingLines.tiebreaker} className="gap-3">
            <div className="flex flex-col gap-2">
              <Bone className="h-5 w-full" />
              <Bone className="h-5 w-3/5" />
            </div>
          </AiLoading>
        )}

        {tiebreaker.isError && <AiFailure compact error={tiebreaker.error} onRetry={ask} />}

        {tiebreaker.isSuccess && (
          <div className="flex flex-col gap-3">
            <p className="text-balance text-subtitle font-semibold leading-snug text-ink">{tiebreaker.data.question}</p>
            {tiebreaker.data.followUp && (
              <div className="flex flex-col gap-2">
                <button
                  type="button"
                  onClick={() => setShowFollowUp((v) => !v)}
                  aria-expanded={showFollowUp}
                  aria-controls={followUpId}
                  className={cn(quietButton, "self-start")}
                >
                  Still Stuck?
                  <ChevronDown className={cn("size-3.5 transition-transform", showFollowUp && "rotate-180")} aria-hidden="true" />
                </button>
                <AnimatePresence initial={false}>
                  {showFollowUp && (
                    <motion.p
                      id={followUpId}
                      initial={reduce ? false : { opacity: 0, y: -4 }}
                      animate={{ opacity: 1, y: 0 }}
                      exit={reduce ? undefined : { opacity: 0 }}
                      className="text-pretty text-body text-graphite"
                    >
                      {tiebreaker.data.followUp}
                    </motion.p>
                  )}
                </AnimatePresence>
              </div>
            )}
          </div>
        )}
      </div>
    </motion.section>
  )
}
