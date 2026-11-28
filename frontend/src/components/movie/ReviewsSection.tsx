import { Link } from "react-router-dom"
import { History, Loader2, MessageSquareText, Repeat, RotateCw, SquarePen, Trash2, UserRound } from "lucide-react"
import { cn } from "../../lib/utils"
import { Avatar } from "../profile/Avatar"
import { Section } from "./Section"
import { buttonClass } from "../ui/buttonClass"
import { FormError } from "../ui/FormError"
import { ScoreNumeral } from "../ui/ScoreNumeral"
import { useAuth } from "../../context/AuthContext"
import { TagList, TierLabel, WatchFacts } from "../ranking/WatchMeta"
import { watchFacts } from "../ranking/watchFacts"
import { parseApiError } from "../../api/apiError"
import { useMovieReviews } from "./useMovieDetail"
import type { ReviewEditor } from "./useReviewEditor"
import type { MovieReview } from "../../lib/movieTypes"
import type { SavedReview } from "../../api/reviewApi"
import { WhyHereButton } from "../ai/RankExplanation"

const countFormat = new Intl.NumberFormat()

// Members' reviews, newest first. Until a film has one, this is the placeholder. Every request
// state is shown inline where it happens: a skeleton for the first page, a retry note for a failed
// first page, a retry note under the list for a failed "Show More".
//
// Writing a review starts at the top of the page (the hero's ReviewAction). Here, the member's own
// card offers Edit, Re-review and Delete, and their earlier watches; all go through the page's
// shared ReviewEditor, which owns the popups and toasts (ReviewEditorLayer).
export function ReviewsSection({ tmdbId, title, reviewCount, editor }: { tmdbId: number; title: string; reviewCount: number; editor: ReviewEditor }) {
  const { query, reviews, total } = useMovieReviews(tmdbId, reviewCount)
  const { username } = useAuth()

  // First page failed (after the automatic retries) vs a later page failed: the loaded reviews
  // stay on screen and the error sits where the next page would have appeared.
  const firstPageFailed = query.isError && reviews.length === 0
  const nextPageFailed = query.isFetchNextPageError

  return (
    <Section
      id="reviews"
      title="Reviews"
      aside={reviewCount > 0 && <span className="text-meta tabular-nums text-slate">{countFormat.format(total)} total</span>}
    >
      {reviewCount === 0 && (
        <div className="flex flex-col items-start gap-3 rounded-2xl border border-dashed border-hairline-soft px-6 py-10 sm:flex-row sm:items-center sm:gap-5">
          <MessageSquareText className="size-8 shrink-0 text-slate" strokeWidth={1.5} aria-hidden="true" />
          <div className="flex flex-col gap-1">
            <h3 className="text-body-tight font-semibold text-ink">No reviews of {title} yet</h3>
            <p className="max-w-[52ch] text-pretty text-meta text-slate">
              Reviews from Verdix members show up here, and the film gets its Verdix score with the first one.
            </p>
          </div>
        </div>
      )}

      {reviewCount > 0 && query.isPending && (
        <>
          <p className="sr-only" role="status">
            Loading reviews…
          </p>
          <ul aria-hidden="true" className="flex flex-col gap-4">
            {[0, 1].map((i) => (
              <li key={i} className="h-32 animate-pulse rounded-2xl border border-hairline-soft bg-hairline motion-reduce:animate-none" />
            ))}
          </ul>
        </>
      )}

      {firstPageFailed && (
        <RetryNote message={parseApiError(query.error, { server: "Reviews could not be loaded. Try again in a moment." }).message} onRetry={() => query.refetch()} pending={query.isFetching} />
      )}

      {reviewCount > 0 && reviews.length > 0 && (
        <>
          <ul className="flex flex-col gap-4" aria-busy={query.isFetchingNextPage}>
            {reviews.map((r) => (
              <li key={r.id}>
                <ReviewCard
                  tmdbId={tmdbId}
                  filmTitle={title}
                  review={r}
                  // The full version of their own review (watch history, who with), from /mine.
                  mine={username !== null && r.username === username && editor.mine.review?.id === r.id ? editor.mine.review : null}
                  isOwn={username !== null && r.username === username}
                  signedIn={username !== null}
                  onEdit={() => editor.open("edit")}
                  onRewatch={() => editor.open("rewatch")}
                  onDelete={() => editor.requestDelete(r.id)}
                />
              </li>
            ))}
          </ul>

          {nextPageFailed ? (
            <div className="mt-6">
              <RetryNote message="More reviews could not be loaded." onRetry={() => query.fetchNextPage()} pending={query.isFetchingNextPage} />
            </div>
          ) : (
            query.hasNextPage && (
              <button
                type="button"
                onClick={() => query.fetchNextPage()}
                disabled={query.isFetchingNextPage}
                className={buttonClass("ghost", "mt-6 w-full disabled:cursor-wait disabled:opacity-70")}
              >
                {query.isFetchingNextPage ? (
                  <>
                    <Loader2 className="size-4 animate-spin motion-reduce:animate-none" aria-hidden="true" />
                    Loading…
                  </>
                ) : (
                  "Show More Reviews"
                )}
              </button>
            )
          )}
        </>
      )}
    </Section>
  )
}

function RetryNote({ message, onRetry, pending }: { message: string; onRetry: () => void; pending: boolean }) {
  return (
    <div className="flex flex-col items-start gap-3 rounded-2xl border border-dashed border-hairline-soft px-6 py-6 sm:flex-row sm:items-center sm:justify-between">
      <FormError message={message} />
      <button type="button" onClick={onRetry} disabled={pending} className={buttonClass("ghost", "shrink-0 disabled:cursor-wait")}>
        {pending ? (
          <Loader2 className="size-4 animate-spin motion-reduce:animate-none" aria-hidden="true" />
        ) : (
          <RotateCw className="size-4" aria-hidden="true" />
        )}
        {pending ? "Retrying…" : "Try Again"}
      </button>
    </div>
  )
}

const cardAction =
  "inline-flex cursor-pointer items-center gap-1.5 rounded-inline px-1 py-1 text-link-sm text-slate transition-colors hover:text-ink focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-highlight"

// signedIn: profiles are signed-in only, so the author's name links to theirs only for members.
// A signed-out reader would just be bounced to the login page.
//
// mine: the author's own full review, when this card is theirs. It adds who they watched with
// (never in the public list) and the watches before this one.
function ReviewCard({
  tmdbId,
  filmTitle,
  review,
  mine,
  isOwn,
  signedIn,
  onEdit,
  onRewatch,
  onDelete,
}: {
  tmdbId: number
  filmTitle: string
  review: MovieReview
  mine: SavedReview | null
  isOwn: boolean
  signedIn: boolean
  onEdit: () => void
  onRewatch: () => void
  onDelete: () => void
}) {
  // Hidden authors arrive with no username: a neutral name, a neutral avatar, no profile link.
  const author = review.username
  const name = review.displayName ?? author ?? "A Verdix member"
  const facts = watchFacts({ ...review, watchedWith: mine?.watches[0]?.watchedWith })
  const earlier = mine?.watches.slice(1) ?? []
  return (
    <article className="flex flex-col gap-3 rounded-2xl border border-hairline-soft bg-hairline p-5">
      <header className="flex items-center justify-between gap-4">
        <div className="flex min-w-0 items-center gap-3">
          {author ? (
            <Avatar username={review.displayName ?? author} imageUrl={review.userImageUrl} />
          ) : (
            <span aria-hidden="true" className="grid size-9 shrink-0 place-items-center rounded-full bg-surface-cool text-slate ring-1 ring-inset ring-hairline-soft">
              <UserRound className="size-4" strokeWidth={1.75} />
            </span>
          )}
          <div className="min-w-0">
            <p translate={author ? "no" : undefined} className={cn("truncate text-body-tight font-semibold", author ? "text-ink" : "text-graphite")}>
              {signedIn && author ? (
                <Link
                  to={`/u/${encodeURIComponent(author)}`}
                  className="rounded-inline underline-offset-4 hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-highlight"
                >
                  {name}
                </Link>
              ) : (
                name
              )}
              {isOwn && <span className="font-normal text-slate"> (you)</span>}
            </p>
            <TierLabel tier={review.tier} />
          </div>
        </div>
        <ScoreNumeral score={review.score} size="sm" tone={review.tier} className="shrink-0" />
      </header>
      <WatchFacts facts={facts} />
      {review.reviewText && <p className="whitespace-pre-line break-words text-pretty text-body text-graphite">{review.reviewText}</p>}
      <TagList tags={review.tags} />

      {earlier.length > 0 && (
        // Native disclosure: keyboard, state and announcement for free, collapsed by default so a
        // long diary doesn't push the other reviews down.
        <details className="group rounded-xl border border-hairline-soft bg-canvas/60 px-4 py-3">
          <summary className="flex cursor-pointer list-none items-center gap-2 text-link-sm text-slate hover:text-ink [&::-webkit-details-marker]:hidden">
            <History className="size-3.5" aria-hidden="true" />
            Your earlier {earlier.length === 1 ? "watch" : `${earlier.length} watches`}
            <span className="text-meta font-normal">(only you see these)</span>
          </summary>
          <ol className="mt-3 flex flex-col gap-4">
            {earlier.map((w) => (
              <li key={w.id} className="flex flex-col gap-1.5 border-t border-hairline-soft pt-3 first:border-t-0 first:pt-0">
                <WatchFacts facts={watchFacts({ ...w, watchCount: w.viewingNumber }, true)} />
                {w.reviewText && <p className="whitespace-pre-line break-words text-pretty text-meta text-graphite">{w.reviewText}</p>}
                <TagList tags={w.tags} />
              </li>
            ))}
          </ol>
        </details>
      )}

      {isOwn && (
        <div className="flex flex-wrap justify-end gap-2">
          {mine && (
            <>
              <WhyHereButton tmdbId={tmdbId} title={filmTitle} className="mr-auto" />
              <button type="button" onClick={onEdit} className={cardAction}>
                <SquarePen className="size-3.5" aria-hidden="true" />
                Edit Review
              </button>
              <button type="button" onClick={onRewatch} className={cardAction}>
                <Repeat className="size-3.5" aria-hidden="true" />
                Re-review
              </button>
            </>
          )}
          <button type="button" onClick={onDelete} className={cardAction}>
            <Trash2 className="size-3.5" aria-hidden="true" />
            Delete Review
          </button>
        </div>
      )}
    </article>
  )
}
