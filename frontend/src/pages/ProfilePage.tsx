import "@fontsource-variable/geist"
import { useEffect, useId, useState, type ReactNode } from "react"
import { Link, Navigate, useParams } from "react-router-dom"
import { Clapperboard, Loader2, Lock, MessageSquareText, RotateCw, SlidersHorizontal, Star, UserRoundX } from "lucide-react"
import { HomeFooter, HomeNav } from "../components/home/HomeChrome"
import { useTheme } from "../components/home/useTheme"
import { buttonClass } from "../components/ui/buttonClass"
import { FormError } from "../components/ui/FormError"
import { Toast } from "../components/ui/Toast"
import { useToast } from "../components/ui/useToast"
import { MyReviewCard, MyReviewCardSkeleton } from "../components/reviews/MyReviewCard"
import { SortSelect } from "../components/reviews/SortPanel"
import { AvatarDialog } from "../components/profile/AvatarDialog"
import { ProfileHeader } from "../components/profile/ProfileHeader"
import { AiEntryCards } from "../components/ai/AiEntryCards"
import { ActiveReviewFilters, FilterGroups, ReviewFilterSidebar, type ReviewFilterControls } from "../components/profile/ReviewFilters"
import { useProfile, useProfileMutations, useProfileReviewQuery, useProfileReviews } from "../components/profile/useProfile"
import { useAuth } from "../context/AuthContext"
import { parseApiError } from "../api/apiError"
import type { MyReview } from "../api/reviewApi"
import { cn } from "../lib/utils"

const countFormat = new Intl.NumberFormat()

// /profile: "my profile". Sends the signed-in member to their own /u/:username, so the profile has
// one address whoever's viewing it, and the nav's Profile link needs no username.
export function MyProfileRedirect() {
  const { username } = useAuth()
  return username ? <Navigate to={`/u/${encodeURIComponent(username)}`} replace /> : <Navigate to="/login" replace />
}

// /u/:username, signed-in only (inside ProtectedRoute; the API refuses without a token too).
// Anyone signed in can view anyone's profile; the owner also gets the photo and favourite controls.
// Same frame as /reviews: themed root, ambient glow, HomeNav, HomeFooter.
export default function ProfilePage() {
  const { username = "" } = useParams()
  const { username: me } = useAuth()
  const isOwn = me !== null && me === username
  const { theme, toggleTheme } = useTheme()
  const profile = useProfile(username)
  const { toast, show, dismiss } = useToast()
  const [editingPhoto, setEditingPhoto] = useState(false)
  const { favourite } = useProfileMutations(username)

  useEffect(() => {
    document.title = `${username} | Verdix`
    return () => {
      document.title = "Verdix"
    }
  }, [username])

  const toggleFavourite = (tmdbId: number | null, title?: string) =>
    favourite.mutate(tmdbId, {
      onSuccess: () => show({ tone: "success", title: tmdbId === null ? "Favourite unpinned" : `${title} is your favourite` }),
      onError: (err) => show({ tone: "error", title: "Favourite not saved", body: parseApiError(err).message }),
    })

  const notFound = profile.isError && parseApiError(profile.error).kind === "not-found"

  return (
    <div data-theme={theme} className="flex min-h-[100dvh] flex-col font-display text-ink antialiased">
      <div aria-hidden="true" className="pointer-events-none fixed inset-0 -z-10 overflow-hidden">
        <div className="absolute -left-40 top-0 size-96 rounded-full bg-action/10 blur-[120px]" />
        <div className="absolute -right-40 top-1/2 size-96 rounded-full bg-action/5 blur-[140px]" />
      </div>

      <HomeNav theme={theme} onToggleTheme={toggleTheme} />

      <main id="main" className="mx-auto w-full max-w-page flex-1 px-4 pb-section pt-10 sm:px-6 sm:pt-12 lg:px-12">
        {profile.isPending && <ProfileHeaderSkeleton />}

        {notFound && (
          <StatusPanel
            icon={<UserRoundX className="size-10 text-slate" strokeWidth={1.5} aria-hidden="true" />}
            title="No member by that name"
            body={`Nobody on Verdix is called “${username}”. Check the spelling, or find people through their reviews on film pages.`}
            action={
              <Link to="/movies" className={buttonClass("primary")}>
                Browse Films
              </Link>
            }
            heading="h1"
          />
        )}

        {profile.isError && !notFound && (
          <StatusPanel
            title="This profile could not be loaded"
            body={parseApiError(profile.error, { server: "Something went wrong on our side. Try again in a moment." }).message}
            action={<RetryButton onRetry={() => profile.refetch()} pending={profile.isFetching} />}
            heading="h1"
          />
        )}

        {profile.data && (
          <>
            {isOwn && profile.data.privateProfile && (
              <p className="mb-8 flex flex-wrap items-center gap-x-2 gap-y-1 rounded-xl border border-hairline-soft bg-hairline px-4 py-3 text-meta text-graphite">
                <Lock className="size-4 shrink-0" strokeWidth={1.75} aria-hidden="true" />
                Your profile is private. Other members see only your name and photo.
                <Link to="/settings/privacy" className="font-semibold text-ink underline underline-offset-2 hover:text-highlight">
                  Change in Settings
                </Link>
              </p>
            )}
            <ProfileHeader
              profile={profile.data}
              isOwn={isOwn}
              onEditPhoto={() => setEditingPhoto(true)}
              onClearFavourite={() => toggleFavourite(null)}
              clearingFavourite={favourite.isPending && favourite.variables === null}
            />
            {/* Only on your own profile: the AI pages read the signed-in member's list. */}
            {isOwn && <AiEntryCards className="mt-section" />}
            {!profile.data.stats ? (
              <div className="mt-section">
                <StatusPanel
                  icon={<Lock className="size-10 text-slate" strokeWidth={1.5} aria-hidden="true" />}
                  title="This profile is private"
                  body={`${profile.data.displayName ?? profile.data.username} keeps their reviews to themselves. Their scores still count toward each film's rating.`}
                  heading="h2"
                />
              </div>
            ) : (
            <ReviewsSection
              username={username}
              isOwn={isOwn}
              reviewCount={profile.data.stats.reviewCount}
              genres={profile.data.genres}
              decades={profile.data.decades}
              favouriteTmdbId={profile.data.favourite?.tmdbId ?? null}
              onToggleFavourite={toggleFavourite}
              pendingFavourite={favourite.isPending ? favourite.variables : undefined}
            />
            )}
          </>
        )}

        {/* TMDB's terms require this notice wherever its data is shown (the posters). */}
        <p className="mt-section max-w-[60ch] text-meta text-ash">
          Film data and posters from{" "}
          <a href="https://www.themoviedb.org/" target="_blank" rel="noreferrer" className="underline underline-offset-2 hover:text-ink" translate="no">
            TMDB
          </a>
          . This product uses the TMDB API but is not endorsed or certified by TMDB.
        </p>
      </main>

      <HomeFooter />

      {editingPhoto && profile.data && (
        <AvatarDialog
          username={username}
          imageUrl={profile.data.imageUrl}
          onClose={() => setEditingPhoto(false)}
          onSaved={(title) => {
            setEditingPhoto(false)
            show({ tone: "success", title })
          }}
        />
      )}
      <Toast toast={toast} onDismiss={dismiss} />
    </div>
  )
}

interface ReviewsSectionProps {
  username: string
  isOwn: boolean
  reviewCount: number
  genres: ReviewFilterControls["genres"]
  decades: number[]
  favouriteTmdbId: number | null
  onToggleFavourite: (tmdbId: number | null, title?: string) => void
  // The tmdbId (or null for "unpin") a favourite change is in flight for; undefined when idle.
  pendingFavourite: number | null | undefined
}

function ReviewsSection({ username, isOwn, reviewCount, genres, decades, favouriteTmdbId, onToggleFavourite, pendingFavourite }: ReviewsSectionProps) {
  const filters = useProfileReviewQuery()
  const { query, reviews, total } = useProfileReviews(username, filters.query)
  const [filtersOpen, setFiltersOpen] = useState(false)
  const panelId = useId()
  const controls: ReviewFilterControls = { ...filters, genres, decades }
  const filtered = filters.activeFilterCount > 0
  const busy = query.isPlaceholderData

  // "12 of 40 reviews" when filtered, so the gap between the two is visible; "40 reviews" otherwise.
  const countLabel = !query.isSuccess
    ? ""
    : filtered
      ? `${countFormat.format(total)} of ${countFormat.format(reviewCount)} ${reviewCount === 1 ? "review" : "reviews"}`
      : `${countFormat.format(total)} ${total === 1 ? "review" : "reviews"}`

  return (
    <section aria-labelledby="profile-reviews" className="mt-section">
      <div className="flex flex-wrap items-baseline justify-between gap-x-6 gap-y-2">
        <h2 id="profile-reviews" className="text-heading-md font-bold text-ink">
          Reviews
        </h2>
        <p className="text-meta tabular-nums text-slate" aria-live="polite">
          {countLabel}
        </p>
      </div>

      <div className="mt-8 flex items-start gap-8">
        {reviewCount > 0 && (
          <div className="hidden lg:block">
            <ReviewFilterSidebar {...controls} />
          </div>
        )}

        <div className="min-w-0 flex-1">
          {reviewCount > 0 && (
            <div className="mb-5 flex flex-col gap-4 lg:hidden">
              <div className="flex items-center justify-between gap-3">
                <button
                  type="button"
                  aria-expanded={filtersOpen}
                  aria-controls={panelId}
                  onClick={() => setFiltersOpen((o) => !o)}
                  className={buttonClass("ghost", "h-10 px-4 sm:h-10 skin:px-4")}
                >
                  <SlidersHorizontal className="size-4" aria-hidden="true" />
                  Filters
                  {filters.activeFilterCount > 0 && (
                    <span className="grid size-5 place-items-center rounded-full bg-action text-micro-caps tabular-nums text-on-action">
                      {filters.activeFilterCount}
                      <span className="sr-only"> active</span>
                    </span>
                  )}
                </button>
                <SortSelect sort={filters.query.sort} onChange={filters.setSort} />
              </div>
              {/* An inline disclosure, not a modal sheet: the filters push the list down rather
                  than covering it, so each tap's effect on the count is visible right away. */}
              <div id={panelId} hidden={!filtersOpen} className="rounded-2xl border border-hairline-soft bg-hairline p-5">
                <FilterGroups {...controls} />
              </div>
              <ActiveReviewFilters {...controls} />
            </div>
          )}

          <ReviewList
            username={username}
            isOwn={isOwn}
            reviewCount={reviewCount}
            reviews={reviews}
            query={query}
            busy={busy}
            filtered={filtered}
            onClearFilters={filters.clearFilters}
            favouriteTmdbId={favouriteTmdbId}
            onToggleFavourite={onToggleFavourite}
            pendingFavourite={pendingFavourite}
          />
        </div>
      </div>
    </section>
  )
}

type ReviewsQuery = ReturnType<typeof useProfileReviews>["query"]

function ReviewList({
  username,
  isOwn,
  reviewCount,
  reviews,
  query,
  busy,
  filtered,
  onClearFilters,
  favouriteTmdbId,
  onToggleFavourite,
  pendingFavourite,
}: {
  username: string
  isOwn: boolean
  reviewCount: number
  reviews: MyReview[]
  query: ReviewsQuery
  busy: boolean
  filtered: boolean
  onClearFilters: () => void
  favouriteTmdbId: number | null
  onToggleFavourite: (tmdbId: number | null, title?: string) => void
  pendingFavourite: number | null | undefined
}) {
  if (reviewCount === 0) {
    return isOwn ? (
      <StatusPanel
        icon={<MessageSquareText className="size-10 text-slate" strokeWidth={1.5} aria-hidden="true" />}
        title="No reviews yet"
        body="Find a film you've seen and rate it. Your reviews collect here for others to read."
        action={
          <Link to="/movies" className={buttonClass("primary")}>
            Browse Films
          </Link>
        }
      />
    ) : (
      <StatusPanel
        icon={<MessageSquareText className="size-10 text-slate" strokeWidth={1.5} aria-hidden="true" />}
        title="No reviews yet"
        body={`${username} hasn't reviewed any films yet.`}
      />
    )
  }

  if (query.isPending) {
    return (
      <ul className="flex flex-col gap-4" aria-busy="true" aria-label="Loading reviews">
        {[0, 1, 2].map((i) => (
          <li key={i}>
            <MyReviewCardSkeleton />
          </li>
        ))}
      </ul>
    )
  }

  if (query.isError && reviews.length === 0) {
    return (
      <StatusPanel
        title="Reviews could not be loaded"
        body={parseApiError(query.error, { server: "Something went wrong on our side. Try again in a moment." }).message}
        action={<RetryButton onRetry={() => query.refetch()} pending={query.isFetching} />}
      />
    )
  }

  if (reviews.length === 0 && filtered) {
    return (
      <StatusPanel
        icon={<Clapperboard className="size-10 text-slate" strokeWidth={1.5} aria-hidden="true" />}
        title="No reviews match these filters"
        body="Try a different genre, feeling or decade, or clear the filters to see every review."
        action={
          <button type="button" onClick={onClearFilters} className={buttonClass("primary")}>
            Clear Filters
          </button>
        }
      />
    )
  }

  return (
    <>
      {/* Dimmed, not replaced, while a new sort or filter loads: the list stays readable and stable. */}
      <ol className={cn("flex flex-col gap-4 transition-opacity", busy && "opacity-60")} aria-busy={busy || query.isFetchingNextPage}>
        {reviews.map((r, i) => {
          const isFavourite = r.tmdbId === favouriteTmdbId
          return (
            <li key={r.id}>
              <MyReviewCard
                review={r}
                eager={i < 2}
                favourite={isFavourite}
                explain={isOwn}
                action={
                  isOwn ? (
                    <FavouriteToggle
                      title={r.title}
                      active={isFavourite}
                      pending={pendingFavourite !== undefined && (pendingFavourite === r.tmdbId || (isFavourite && pendingFavourite === null))}
                      disabled={pendingFavourite !== undefined}
                      onToggle={() => onToggleFavourite(isFavourite ? null : r.tmdbId, r.title)}
                    />
                  ) : undefined
                }
              />
            </li>
          )
        })}
      </ol>

      {query.isFetchNextPageError ? (
        <div className="mt-6 flex flex-col items-start gap-3 rounded-2xl border border-dashed border-hairline-soft px-6 py-6 sm:flex-row sm:items-center sm:justify-between">
          <FormError message="More reviews could not be loaded." />
          <button type="button" onClick={() => query.fetchNextPage()} className={buttonClass("ghost", "shrink-0")}>
            <RotateCw className="size-4" aria-hidden="true" />
            Try Again
          </button>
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
  )
}

// The owner's star on each card. A toggle button (aria-pressed), so a screen reader hears
// "Favourite, toggle button, pressed" and knows pressing again un-pins it.
function FavouriteToggle({ title, active, pending, disabled, onToggle }: { title: string; active: boolean; pending: boolean; disabled: boolean; onToggle: () => void }) {
  return (
    <button
      type="button"
      aria-pressed={active}
      aria-label={active ? `${title} is your favourite. Unpin it` : `Make ${title} your favourite`}
      onClick={onToggle}
      disabled={disabled}
      className={cn(
        "inline-flex cursor-pointer items-center gap-1.5 rounded-inline px-1 py-1 text-link-sm transition-colors",
        "focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-highlight disabled:cursor-wait",
        active ? "text-highlight hover:text-ink" : "text-slate hover:text-ink",
        disabled && !pending && "opacity-60",
      )}
    >
      {pending ? (
        <Loader2 className="size-4 animate-spin motion-reduce:animate-none" aria-hidden="true" />
      ) : (
        <Star className={cn("size-4", active && "fill-current")} strokeWidth={1.75} aria-hidden="true" />
      )}
      {active ? "Favourite" : "Make Favourite"}
    </button>
  )
}

function RetryButton({ onRetry, pending }: { onRetry: () => void; pending: boolean }) {
  return (
    <button type="button" onClick={onRetry} disabled={pending} className={buttonClass("primary", "disabled:cursor-wait")}>
      {pending ? <Loader2 className="size-4 animate-spin motion-reduce:animate-none" aria-hidden="true" /> : <RotateCw className="size-4" aria-hidden="true" />}
      {pending ? "Retrying…" : "Try Again"}
    </button>
  )
}

function StatusPanel({ title, body, action, icon, heading = "h3" }: { title: string; body: string; action?: ReactNode; icon?: ReactNode; heading?: "h1" | "h2" | "h3" }) {
  const Heading = heading
  return (
    <div className="flex flex-col items-center gap-4 rounded-2xl border border-dashed border-hairline-soft px-6 py-16 text-center">
      {icon ?? <Clapperboard className="size-10 text-slate" strokeWidth={1.5} aria-hidden="true" />}
      <div className="flex flex-col gap-2">
        <Heading className="text-balance text-heading-sm font-semibold text-ink">{title}</Heading>
        <p className="max-w-[48ch] text-pretty text-body text-graphite">{body}</p>
      </div>
      {action}
    </div>
  )
}

// Matches ProfileHeader's shape (avatar, name, stat strip, favourite) so nothing jumps on load.
function ProfileHeaderSkeleton() {
  return (
    <div aria-busy="true" aria-label="Loading profile" className="grid gap-10 lg:grid-cols-[minmax(0,1fr)_24rem] lg:items-end lg:gap-12">
      <div className="flex flex-col gap-8">
        <div className="flex items-center gap-5 sm:gap-7">
          <div className="size-28 shrink-0 animate-pulse rounded-full bg-surface-cool motion-reduce:animate-none sm:size-32" />
          <div className="flex flex-1 flex-col gap-3">
            <div className="h-10 w-48 max-w-full rounded-lg bg-surface-cool" />
            <div className="h-3 w-32 rounded bg-surface-cool" />
          </div>
        </div>
        <div className="h-[5.25rem] border-y border-hairline-soft" />
      </div>
      <div className="flex h-44 gap-5 rounded-2xl border border-hairline-soft bg-hairline p-5">
        <div className="aspect-[2/3] w-24 rounded-lg bg-surface-cool" />
        <div className="flex flex-1 flex-col gap-3 pt-1">
          <div className="h-3 w-24 rounded bg-surface-cool" />
          <div className="h-4 w-3/4 rounded bg-surface-cool" />
        </div>
      </div>
    </div>
  )
}
