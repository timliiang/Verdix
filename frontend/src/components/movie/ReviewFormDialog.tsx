import { useEffect, useId, useRef, useState, type FormEvent, type ReactNode } from "react"
import { useQueryClient } from "@tanstack/react-query"
import { Loader2, RotateCw, Trash2 } from "lucide-react"
import { buttonClass } from "../ui/buttonClass"
import { FormError } from "../ui/FormError"
import { TierPicker } from "../ranking/TierPicker"
import { HeadToHead, type FilmFace } from "../ranking/HeadToHead"
import { useBinaryRank } from "../ranking/useBinaryRank"
import { WatchDetailsFields } from "../ranking/WatchDetailsFields"
import { draftFrom, toWatchInput, type WatchDraft } from "../ranking/watchDraft"
import { useCreateReview, useRewatchReview, useUpdateReview } from "./useReviewMutations"
import { useAuth } from "../../context/AuthContext"
import { fetchRanking, type RankedFilm, type SavedReview } from "../../api/reviewApi"
import { parseApiError, type ApiError } from "../../api/apiError"
import { rankingKeys } from "../../lib/queryKeys"
import { ordinal, scoreAt, tierMeta, type ReviewTier } from "../../lib/reviewOptions"
import { releaseYear } from "../../lib/format"
import { cn } from "../../lib/utils"

// Year dropdown floor when TMDB has no release date.
const FALLBACK_FROM_YEAR = 1900

// Three jobs, kept apart on purpose:
//   create   first review: tier -> head-to-heads -> details
//   rewatch  "I watched it again": the same three steps, logging a new watch and re-ranking
//   edit     fix the latest watch's details; the rank is never touched here
export type ReviewMode = "create" | "edit" | "rewatch"

type Step = "tier" | "compare" | "details"

interface ReviewFormDialogProps {
  mode: ReviewMode
  tmdbId: number
  title: string
  // ISO release date or null; the date picker's year dropdown starts at its year.
  releaseDate: string | null
  posterPath: string | null
  // The member's existing review: required for edit and rewatch, null for create.
  existing: SavedReview | null
  onClose: () => void
  onSaved: (mode: ReviewMode, saved: SavedReview) => void
  onFailed: (error: ApiError) => void
  // Edit mode's Delete: the parent closes this and opens its confirm dialog for that review.
  onRequestDelete: (reviewId: number) => void
}

// The review popup. The parent renders it only while open, so each opening starts fresh.
//
// The ranking runs entirely in the browser: picking a tier fetches that tier of the member's list,
// the head-to-heads binary-search it (useBinaryRank), and only the result (tier + index) is sent
// with the details. The server then inserts and rescores (ReviewService.place). Fetching with
// staleTime 0 means the index is counted in the list as it is right now, not as it was cached.
//
// Native <dialog> + showModal(), like ConfirmDialog: focus trap, Esc, inert page and focus return
// come from the browser. Pessimistic like the other review writes: it stays open while saving and
// closes only once the server accepted the change and the page has refetched. While saving, Esc
// and Cancel are blocked so a half-sent review can't look cancelled. Failures show inline and as a
// toast (via onFailed).
//
// Signed-in only. The parent shows it only to signed-in members, but the real gate is the backend:
// the write endpoints need a token and take the author from it, never from the request body.
export function ReviewFormDialog(props: ReviewFormDialogProps) {
  const { mode, tmdbId, title, releaseDate, posterPath, existing, onClose, onSaved, onFailed, onRequestDelete } = props
  const ref = useRef<HTMLDialogElement>(null)
  const headingRef = useRef<HTMLHeadingElement>(null)
  const titleId = useId()
  const queryClient = useQueryClient()
  const { username } = useAuth()

  const create = useCreateReview(tmdbId)
  const update = useUpdateReview()
  const rewatch = useRewatchReview()
  const mutation = mode === "create" ? create : mode === "edit" ? update : rewatch

  const latest = existing?.watches[0] ?? null
  const [step, setStep] = useState<Step>(mode === "edit" ? "details" : "tier")
  const [tier, setTier] = useState<ReviewTier | null>(null)
  // The tier's films as fetched for this ranking (this film left out on a rewatch).
  const [opponents, setOpponents] = useState<RankedFilm[]>([])
  const [position, setPosition] = useState<number | null>(null)
  // Bumped on every new ranking, so the comparison remounts with a fresh search.
  const [attempt, setAttempt] = useState(0)
  const [loadingTier, setLoadingTier] = useState<ReviewTier | null>(null)
  const [rankingError, setRankingError] = useState<ApiError | null>(null)
  const [draft, setDraft] = useState<WatchDraft>(() =>
    mode === "edit" ? draftFrom(latest) : { ...draftFrom(null), watchedDate: mode === "rewatch" ? todayIso() : null },
  )

  useEffect(() => {
    const dialog = ref.current
    if (dialog && !dialog.open) dialog.showModal()
  }, [])

  // Each step swaps most of the dialog's content; move focus to its heading so keyboard and screen
  // reader users start at the top of the new step instead of on a button that no longer exists.
  // Skipped on first open: showModal() already focuses the first control.
  const firstStep = useRef(true)
  useEffect(() => {
    if (firstStep.current) {
      firstStep.current = false
      return
    }
    headingRef.current?.focus()
  }, [step, attempt])

  const pending = mutation.isPending
  const error = mutation.error
  const fieldErrors = error?.fieldErrors ?? {}
  // Only a network or server failure might go differently on a second try.
  const retryable = error?.kind === "network" || error?.kind === "server"
  const fromYear = Number(releaseDate?.slice(0, 4)) || FALLBACK_FROM_YEAR
  const film: FilmFace = { tmdbId, title, releaseYear: releaseYear(releaseDate), posterPath }
  // How many times is this? Settable on a first review, or when editing a review's only watch.
  const viewingEditable = mode === "create" || (mode === "edit" && (existing?.watches.length ?? 0) <= 1)
  const fixedViewing = mode === "rewatch" ? (existing?.watchCount ?? 0) + 1 : mode === "edit" ? (latest?.viewingNumber ?? null) : null

  const pickTier = async (picked: ReviewTier) => {
    setLoadingTier(picked)
    setRankingError(null)
    try {
      const list = await queryClient.fetchQuery({
        queryKey: rankingKeys.tier(username ?? "", picked),
        queryFn: ({ signal }) => fetchRanking(picked, signal),
        staleTime: 0,
      })
      const others = existing ? list.filter((f) => f.reviewId !== existing.id) : list
      setTier(picked)
      setOpponents(others)
      setAttempt((a) => a + 1)
      // An empty tier has nothing to compare with: the film simply goes in first.
      if (others.length === 0) {
        setPosition(0)
        setStep("details")
      } else {
        setPosition(null)
        setStep("compare")
      }
    } catch (err) {
      setRankingError(parseApiError(err, { server: "Your list couldn't be loaded. Try again in a moment." }))
    } finally {
      setLoadingTier(null)
    }
  }

  const submit = (e: FormEvent) => {
    e.preventDefault()
    if (pending) return
    const callbacks = {
      onError: (err: unknown) => {
        onFailed(mutation.parseError(err))
        // After React paints the error states: send focus to the first field that needs fixing.
        requestAnimationFrame(() => ref.current?.querySelector<HTMLElement>("[aria-invalid='true']")?.focus())
      },
      onSuccess: (saved: SavedReview) => onSaved(mode, saved),
    }
    if (mode === "edit" && existing) {
      update.mutate({ reviewId: existing.id, watch: toWatchInput(draft, viewingEditable) }, callbacks)
      return
    }
    if (tier === null || position === null) return
    const placement = { tier, position }
    if (mode === "rewatch" && existing) {
      rewatch.mutate({ reviewId: existing.id, placement, watch: toWatchInput(draft, false) }, callbacks)
    } else {
      create.mutate({ placement, watch: toWatchInput(draft, true) }, callbacks)
    }
  }

  const heading =
    mode === "edit" ? `Edit your review of ${title}` : mode === "rewatch" ? `Re-review ${title}` : `Review ${title}`
  const stepNumber = step === "tier" ? 1 : step === "compare" ? 2 : 3

  return (
    <dialog
      ref={ref}
      aria-labelledby={titleId}
      onCancel={(e) => {
        if (pending) e.preventDefault()
      }}
      onClose={onClose}
      className="m-auto max-h-[calc(100dvh-2rem)] w-[min(100%-2rem,36rem)] overflow-y-auto overscroll-contain rounded-2xl border border-hairline-soft bg-canvas p-0 text-ink shadow-2xl backdrop:bg-scrim/60 backdrop:backdrop-blur-sm"
    >
      <form onSubmit={submit} className="flex flex-col gap-6 p-6">
        <header className="flex flex-col gap-1">
          {mode !== "edit" && (
            <p className="text-micro-caps font-semibold uppercase tracking-wide text-slate">
              Step {stepNumber} of 3
              {mode === "rewatch" && ` · your ${ordinal(fixedViewing ?? 2)} watch`}
            </p>
          )}
          <h2 id={titleId} ref={headingRef} tabIndex={-1} className="text-balance text-heading-sm font-bold text-ink outline-none">
            {heading}
          </h2>
        </header>

        {step === "tier" && (
          <section className="flex flex-col gap-4" aria-busy={loadingTier !== null}>
            <p className="text-subtitle font-semibold text-ink">{mode === "rewatch" ? "How was it this time?" : "How was it?"}</p>
            <TierPicker current={loadingTier ?? tier} onPick={pickTier} disabled={loadingTier !== null} />
            <p className="text-meta text-slate" aria-live="polite">
              {loadingTier ? (
                <span className="inline-flex items-center gap-2">
                  <Loader2 className="size-3.5 animate-spin motion-reduce:animate-none" aria-hidden="true" />
                  Finding your {tierMeta(loadingTier).short.toLowerCase()} films…
                </span>
              ) : (
                "Then a few quick this-or-that picks find its exact spot in your list."
              )}
            </p>
            {/* Picking a tier again is the retry, so the message just says so. */}
            {rankingError && <FormError message={`${rankingError.message} Pick an answer to try again.`} />}
          </section>
        )}

        {step === "compare" && tier && (
          <section>
            <Comparison
              key={attempt}
              film={film}
              opponents={opponents}
              tier={tier}
              onChangeTier={() => setStep("tier")}
              onPlaced={(p) => {
                setPosition(p)
                setStep("details")
              }}
            />
          </section>
        )}

        {step === "details" && (
          <>
            {mode === "edit" && existing ? (
              <RankSummary
                tier={existing.tier}
                score={existing.score}
                line={`#${existing.overallRank} of ${existing.rankedCount} in your list`}
                note="Editing changes your words and details, not your ranking. Watched it again? Use Re-review."
              />
            ) : (
              tier &&
              position !== null && (
                <RankSummary
                  tier={tier}
                  score={scoreAt(tier, position, opponents.length + 1)}
                  line={`#${position + 1} of ${opponents.length + 1} you ${tierPhrase[tier]}`}
                  action={
                    <button type="button" onClick={() => setStep("tier")} disabled={pending} className={backLink}>
                      <RotateCw className="size-3.5" aria-hidden="true" />
                      Re-rank
                    </button>
                  }
                />
              )
            )}

            <WatchDetailsFields
              title={title}
              draft={draft}
              onChange={(patch) => setDraft((d) => ({ ...d, ...patch }))}
              viewingEditable={viewingEditable}
              // A rewatch already says which watch this is in the step header.
              fixedViewing={mode === "rewatch" ? null : fixedViewing}
              fromYear={fromYear}
              pending={pending}
              fieldErrors={fieldErrors}
            />

            {/* Field-specific messages sit under their fields; this shows the rest. */}
            <div aria-live="polite">{error && Object.keys(fieldErrors).length === 0 && <FormError message={error.message} />}</div>
          </>
        )}

        {/* Sticky to the dialog's bottom edge: the details step is taller than most screens, and the
            primary action must never scroll out of sight. Negative margins stretch its background to
            the dialog's edges so content scrolls cleanly underneath. */}
        <footer className="sticky bottom-0 z-10 -mx-6 -mb-6 flex flex-col-reverse gap-3 border-t border-hairline-soft bg-canvas px-6 pb-6 pt-5 sm:flex-row sm:items-center">
          {mode === "edit" && existing && (
            <button
              type="button"
              onClick={() => onRequestDelete(existing.id)}
              disabled={pending}
              className="inline-flex cursor-pointer items-center justify-center gap-1.5 rounded-inline px-1 py-2 text-link-sm text-slate transition-colors hover:text-ink focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-highlight disabled:cursor-not-allowed sm:mr-auto"
            >
              <Trash2 className="size-3.5" aria-hidden="true" />
              Delete Review
            </button>
          )}
          <div className="flex flex-col-reverse gap-3 sm:ml-auto sm:flex-row">
            <button type="button" onClick={onClose} disabled={pending} className={buttonClass("ghost")}>
              Cancel
            </button>
            {step === "details" && (
              <button type="submit" disabled={pending} aria-busy={pending} className={buttonClass("primary", "disabled:cursor-wait disabled:opacity-80")}>
                {pending ? (
                  <>
                    <Loader2 className="size-4 animate-spin motion-reduce:animate-none" aria-hidden="true" />
                    Saving…
                  </>
                ) : retryable ? (
                  "Try Again"
                ) : mode === "edit" ? (
                  "Save Changes"
                ) : mode === "rewatch" ? (
                  "Save Re-review"
                ) : (
                  "Post Review"
                )}
              </button>
            )}
          </div>
        </footer>
      </form>
    </dialog>
  )
}

const backLink =
  "inline-flex cursor-pointer items-center gap-1.5 rounded-inline px-1 py-1 text-link-sm text-slate transition-colors hover:text-ink focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-highlight disabled:cursor-not-allowed"

const tierPhrase: Record<ReviewTier, string> = {
  LIKED: "liked",
  FINE: "thought were fine",
  DISLIKED: "didn't like",
}

// Owns one run of the binary search. Keyed by attempt in the parent, so every new ranking starts
// over with a fresh range instead of inheriting the last one's answers.
function Comparison({
  film,
  opponents,
  tier,
  onPlaced,
  onChangeTier,
}: {
  film: FilmFace
  opponents: RankedFilm[]
  tier: ReviewTier
  onPlaced: (position: number) => void
  onChangeTier: () => void
}) {
  const rank = useBinaryRank(opponents.length, onPlaced)
  return <HeadToHead film={film} opponents={opponents} rank={rank} tier={tier} onChangeTier={onChangeTier} />
}

// Where the film lands (or sits, when editing): its tier, the score that position earns, and its
// place in the list.
function RankSummary({ tier, score, line, note, action }: { tier: ReviewTier; score: number; line: string; note?: string; action?: ReactNode }) {
  const meta = tierMeta(tier)
  const Icon = meta.icon
  return (
    <div className={cn("flex flex-col gap-2 rounded-2xl border p-4", meta.fill)}>
      <div className="flex items-center gap-3">
        <Icon className={cn("size-6 shrink-0", meta.text)} strokeWidth={1.75} aria-hidden="true" />
        <div className="min-w-0 flex-1">
          <p className="text-body-tight font-semibold text-ink">{meta.label}</p>
          <p className="text-meta tabular-nums text-graphite">{line}</p>
        </div>
        <p className={cn("text-heading-sm font-bold tabular-nums", meta.text)}>
          {score.toFixed(1)}
          <span className="sr-only"> out of 10</span>
        </p>
      </div>
      {(note || action) && (
        <div className="flex flex-wrap items-center justify-between gap-2">
          {note && <p className="text-meta text-graphite">{note}</p>}
          {action}
        </div>
      )}
    </div>
  )
}

// Today in the member's own timezone, as the API's ISO date (a rewatch is most likely today).
function todayIso(): string {
  const d = new Date()
  const pad = (n: number) => String(n).padStart(2, "0")
  return `${d.getFullYear()}-${pad(d.getMonth() + 1)}-${pad(d.getDate())}`
}
