import { useEffect, useEffectEvent } from "react"
import { AnimatePresence, motion } from "motion/react"
import { ArrowLeft, Film, Scale, Undo2 } from "lucide-react"
import { cn } from "../../lib/utils"
import { posterSrcSet, posterUrl } from "../../lib/tmdbImage"
import { tierMeta, type ReviewTier } from "../../lib/reviewOptions"
import type { RankedFilm } from "../../api/reviewApi"
import type { BinaryRank } from "./useBinaryRank"
import { TiebreakerPrompt } from "../ai/TiebreakerPrompt"

export interface FilmFace {
  // TMDB id, for the AI tiebreaker. Optional: the shape is also used for display-only faces.
  tmdbId?: number
  title: string
  releaseYear: number | null
  posterPath: string | null
}

const smallLink =
  "inline-flex cursor-pointer items-center gap-1.5 rounded-inline px-1 py-1 text-link-sm text-slate transition-colors hover:text-ink focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-highlight disabled:cursor-not-allowed disabled:opacity-40"

// One head-to-head: the film being reviewed against the film in the middle of the range still
// open (useBinaryRank). The member taps the one they liked more; the next opponent slides in.
//
// The new film stays on the left every round and only the opponent changes, so the eye has one
// thing to read per question. Arrow keys answer too (left = this film, right = the other), which
// makes a long run of comparisons quick from the keyboard.
export function HeadToHead({
  film,
  opponents,
  rank,
  tier,
  onChangeTier,
}: {
  film: FilmFace
  opponents: RankedFilm[]
  rank: BinaryRank
  tier: ReviewTier
  onChangeTier: () => void
}) {
  const opponent = opponents[rank.opponentIndex]
  const meta = tierMeta(tier)

  // Listened for on the document, not on this element: each step moves focus to the dialog's
  // heading (so screen readers start at the top), which sits outside this subtree, and a keydown
  // handler here would never hear those keys. useEffectEvent reads the latest rank on each press
  // while the listener itself is attached once, for as long as the comparison is on screen.
  // This only runs during the compare step, which has no text fields to steal arrow keys from.
  const onKey = useEffectEvent((e: KeyboardEvent) => {
    if (e.defaultPrevented || e.altKey || e.ctrlKey || e.metaKey) return
    if (e.key === "ArrowLeft") {
      e.preventDefault()
      rank.preferNew()
    } else if (e.key === "ArrowRight") {
      e.preventDefault()
      rank.preferOld()
    }
  })
  useEffect(() => {
    const listener = (e: KeyboardEvent) => onKey(e)
    document.addEventListener("keydown", listener)
    return () => document.removeEventListener("keydown", listener)
  }, [])

  if (!opponent) return null

  return (
    <div className="flex flex-col gap-5">
      <div className="flex flex-wrap items-baseline justify-between gap-x-4 gap-y-1">
        <p className="text-subtitle font-semibold text-ink">Which did you like more?</p>
        {/* Live: each new question is announced, so a screen reader hears the next pairing. */}
        <p className="text-meta tabular-nums text-slate" aria-live="polite">
          Question {rank.asked + 1}
          <span aria-hidden="true"> · </span>
          <span className="sr-only">, </span>
          {rank.questionsLeft === 1 ? "last one" : `at most ${rank.questionsLeft} to go`}
        </p>
      </div>

      {/* Capped width: full-width posters made the dialog taller than a laptop screen, pushing
          the controls below the fold. ~180px posters still read clearly. */}
      <div className="mx-auto grid w-full max-w-[26rem] grid-cols-[1fr_auto_1fr] items-start gap-3 sm:gap-4">
        <Choice film={film} detail="This film" onPick={rank.preferNew} ring={meta.ring} />
        <span aria-hidden="true" className="mt-[30%] text-micro-caps font-semibold uppercase tracking-wide text-slate">
          or
        </span>
        <AnimatePresence mode="popLayout" initial={false}>
          <motion.div
            key={opponent.reviewId}
            initial={{ opacity: 0, x: 16 }}
            animate={{ opacity: 1, x: 0 }}
            exit={{ opacity: 0, x: -16 }}
            transition={{ duration: 0.22, ease: [0.16, 1, 0.3, 1] }}
          >
            <Choice
              film={opponent}
              detail={`Your #${rank.opponentIndex + 1} in “${meta.short}”`}
              score={opponent.score}
              onPick={rank.preferOld}
            />
          </motion.div>
        </AnimatePresence>
      </div>

      {/* "Can't decide?": an AI question between the two films, never a verdict on either. Keyed by
          the pairing, so the next opponent starts with the button again. */}
      {film.tmdbId !== undefined && (
        <div className="mx-auto -mt-1 flex w-full max-w-[26rem] justify-center">
          <TiebreakerPrompt key={opponent.reviewId} movieAId={film.tmdbId} movieBId={opponent.tmdbId} />
        </div>
      )}

      {/* One row for every escape hatch, so the posters stay the focus. */}
      <div className="flex flex-wrap items-center justify-between gap-x-4 gap-y-2">
        <div className="flex items-center gap-3">
          <button type="button" onClick={onChangeTier} className={smallLink}>
            <ArrowLeft className="size-3.5" aria-hidden="true" />
            Change Answer
          </button>
          <button type="button" onClick={rank.undo} disabled={!rank.canUndo} className={smallLink}>
            <Undo2 className="size-3.5" aria-hidden="true" />
            Undo
          </button>
        </div>
        <button type="button" onClick={rank.tooClose} className={smallLink}>
          <Scale className="size-3.5" aria-hidden="true" />
          Too Close to Call
        </button>
      </div>
      <p className="hidden text-center text-meta text-slate sm:block">
        Tip: <kbd className="font-sans">←</kbd> picks this film, <kbd className="font-sans">→</kbd> picks the other.
      </p>
    </div>
  )
}

function Choice({ film, detail, score, onPick, ring }: { film: FilmFace; detail: string; score?: number; onPick: () => void; ring?: string }) {
  return (
    <button
      type="button"
      onClick={onPick}
      aria-label={`I liked ${film.title} more`}
      className="group flex w-full cursor-pointer touch-manipulation flex-col gap-2 rounded-xl text-left outline-offset-4 focus-visible:outline-2 focus-visible:outline-highlight"
    >
      <span
        className={cn(
          "block overflow-hidden rounded-xl transition-[transform,box-shadow] duration-200 group-hover:-translate-y-1 group-hover:shadow-lg group-active:translate-y-0 motion-reduce:group-hover:translate-y-0",
          // Outer rings: an inset ring is a box-shadow the poster image paints over, so it never showed.
          ring ? cn(ring, "ring-offset-2 ring-offset-canvas") : "ring-1 ring-hairline-soft",
        )}
      >
        {film.posterPath ? (
          <img
            src={posterUrl(film.posterPath, 342)}
            srcSet={posterSrcSet(film.posterPath)}
            sizes="(min-width: 640px) 200px, 40vw"
            alt=""
            width={200}
            height={300}
            className="aspect-[2/3] w-full bg-surface-cool object-cover"
          />
        ) : (
          <span className="grid aspect-[2/3] w-full place-items-center bg-surface-cool text-slate">
            <Film className="size-8" strokeWidth={1.5} />
          </span>
        )}
      </span>
      <span className="flex flex-col gap-0.5">
        <span className="line-clamp-2 text-body-tight font-semibold text-ink">
          {film.title}
          {film.releaseYear && <span className="font-normal text-slate"> ({film.releaseYear})</span>}
        </span>
        <span className="text-meta text-slate">{detail}</span>
        {score !== undefined && <span className="text-meta tabular-nums text-slate">Scored {score.toFixed(1)}</span>}
      </span>
    </button>
  )
}
