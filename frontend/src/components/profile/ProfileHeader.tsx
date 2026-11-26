import type { ReactNode } from "react"
import { Link } from "react-router-dom"
import { Camera, Film, Loader2, Star } from "lucide-react"
import { Avatar } from "./Avatar"
import { ScoreNumeral } from "../ui/ScoreNumeral"
import { posterSrcSet, posterUrl } from "../../lib/tmdbImage"
import { cn } from "../../lib/utils"
import type { Profile } from "../../api/profileApi"

const countFormat = new Intl.NumberFormat()
const averageFormat = new Intl.NumberFormat(undefined, { minimumFractionDigits: 1, maximumFractionDigits: 1 })
const monthYearFormat = new Intl.DateTimeFormat(undefined, { month: "long", year: "numeric" })

function memberSince(iso: string | null): string {
  if (!iso) return ""
  // A local date-time with no zone ("2026-11-02T09:14:00"): read as local, which is how it was written.
  const date = new Date(iso)
  return Number.isNaN(date.getTime()) ? "" : monthYearFormat.format(date)
}

interface ProfileHeaderProps {
  profile: Profile
  isOwn: boolean
  onEditPhoto: () => void
  onClearFavourite: () => void
  clearingFavourite: boolean
}

// The top of a profile: who they are on the left, their favourite film on the right (stacked on
// phones). An asymmetric split rather than a centred hero: the identity block is text-heavy and
// the favourite is a poster, so each gets the shape it needs.
export function ProfileHeader({ profile, isOwn, onEditPhoto, onClearFavourite, clearingFavourite }: ProfileHeaderProps) {
  const { stats } = profile
  const since = memberSince(profile.memberSince)
  // A private profile seen by someone else: just who it is. The page explains the rest.
  if (!stats) {
    return (
      <header className="flex items-center gap-5 sm:gap-7">
        <Avatar username={profile.username} imageUrl={profile.imageUrl} size="xl" />
        <Identity profile={profile} since="" />
      </header>
    )
  }

  return (
    <header className="grid gap-10 lg:grid-cols-[minmax(0,1fr)_24rem] lg:items-end lg:gap-12">
      <div className="flex min-w-0 flex-col gap-8">
        <div className="flex items-center gap-5 sm:gap-7">
          <div className="relative shrink-0">
            <Avatar username={profile.username} imageUrl={profile.imageUrl} size="xl" />
            {isOwn && (
              <button
                type="button"
                onClick={onEditPhoto}
                aria-label="Change profile photo"
                title="Change profile photo"
                className={cn(
                  "absolute -bottom-1 -right-1 grid size-10 cursor-pointer place-items-center rounded-full border-2 border-canvas bg-action text-on-action transition-transform duration-150",
                  "hover:scale-105 active:scale-95 motion-reduce:transition-none motion-reduce:hover:scale-100",
                  "focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-highlight",
                )}
              >
                <Camera className="size-4.5" strokeWidth={1.75} aria-hidden="true" />
              </button>
            )}
          </div>
          <Identity profile={profile} since={since} />
        </div>

        {profile.bio && <p className="max-w-[60ch] whitespace-pre-line break-words text-pretty text-body text-graphite">{profile.bio}</p>}

        {/* A stat strip, not three cards: the numbers are one row of facts and read as one. A
            description list, because each value is labelled by its term. */}
        <dl className="grid grid-cols-3 divide-x divide-hairline-soft border-y border-hairline-soft py-5">
          <Stat label="Reviews" value={countFormat.format(stats.reviewCount)} first />
          <Stat
            label="Average score"
            value={
              stats.averageRating === null ? null : (
                <>
                  {averageFormat.format(stats.averageRating)}
                  <span className="text-meta font-normal text-stone">/10</span>
                </>
              )
            }
          />
          <Stat label="Top genre" value={stats.topGenre} />
        </dl>
      </div>

      <FavouriteFilm profile={profile} isOwn={isOwn} onClear={onClearFavourite} clearing={clearingFavourite} />
    </header>
  )
}

// The name block. The display name leads when there is one, with the @username under it (that is
// still the address, and what other members search for); otherwise the username is the heading.
function Identity({ profile, since }: { profile: Profile; since: string }) {
  return (
    <div className="flex min-w-0 flex-col gap-2">
      {/* break-words: usernames have no spaces, and a long one must wrap rather than overflow.
          translate="no": names are identifiers, and browser translation must not "translate"
          a name like film_lover. */}
      <h1 translate="no" className="break-words text-display-sm font-bold text-ink sm:text-display">
        {profile.displayName ?? profile.username}
      </h1>
      {(profile.displayName || since) && (
        <p className="flex flex-wrap gap-x-3 gap-y-1 text-meta text-slate">
          {profile.displayName && (
            <span translate="no" className="break-all">
              @{profile.username}
            </span>
          )}
          {since && <span>Member since {since}</span>}
        </p>
      )}
    </div>
  )
}

function Stat({ label, value, first = false }: { label: string; value: ReactNode; first?: boolean }) {
  return (
    <div className={cn("flex min-w-0 flex-col gap-1.5 px-3 sm:px-5", first && "pl-0 sm:pl-0")}>
      <dt className="text-meta text-slate">{label}</dt>
      {/* Wraps rather than truncating: "Science Fiction" in a third of a phone screen would
          otherwise end in an ellipsis, hiding the very fact the tile is there to show. */}
      <dd className="break-words text-balance text-heading-sm font-semibold leading-tight tabular-nums text-ink">
        {value ?? <span className="text-body font-normal text-slate">None yet</span>}
      </dd>
    </div>
  )
}

function FavouriteFilm({ profile, isOwn, onClear, clearing }: { profile: Profile; isOwn: boolean; onClear: () => void; clearing: boolean }) {
  const fav = profile.favourite

  if (!fav) {
    // Owners get a pointer to the star on their review cards; visitors a plain statement. With no
    // reviews at all there is nothing to pick from, so the owner's hint says so.
    const body = !isOwn
      ? `${profile.displayName ?? profile.username} hasn't picked a favourite film yet.`
      : profile.stats?.reviewCount === 0
        ? "Review a film, then star it here as your favourite."
        : "Star one of your reviews below to pin it here."
    return (
      <div className="flex items-center gap-4 rounded-2xl border border-dashed border-hairline-soft p-5">
        <div className="grid aspect-[2/3] w-16 shrink-0 place-items-center rounded-lg bg-surface-cool text-slate">
          <Star className="size-5" strokeWidth={1.5} aria-hidden="true" />
        </div>
        <div className="flex min-w-0 flex-col gap-1">
          <h2 className="text-body-tight font-semibold text-ink">Favourite film</h2>
          <p className="text-pretty text-meta text-slate">{body}</p>
        </div>
      </div>
    )
  }

  const href = `/movies/${fav.tmdbId}`
  return (
    <section aria-labelledby="favourite-film" className="flex gap-5 rounded-2xl border border-hairline-soft bg-hairline p-5">
      <Link to={href} tabIndex={-1} aria-hidden="true" className="w-24 shrink-0 self-start">
        {fav.posterPath ? (
          <img
            src={posterUrl(fav.posterPath, 185)}
            srcSet={posterSrcSet(fav.posterPath)}
            sizes="96px"
            alt=""
            width={96}
            height={144}
            fetchPriority="high"
            className="aspect-[2/3] w-full rounded-lg object-cover ring-1 ring-inset ring-ink/10"
          />
        ) : (
          <div className="grid aspect-[2/3] w-full place-items-center rounded-lg bg-surface-cool text-slate">
            <Film className="size-6" strokeWidth={1.5} />
          </div>
        )}
      </Link>
      <div className="flex min-w-0 flex-1 flex-col gap-2">
        <h2 id="favourite-film" className="inline-flex items-center gap-1.5 text-meta text-highlight">
          <Star className="size-3.5 fill-current" strokeWidth={1.75} aria-hidden="true" />
          Favourite film
        </h2>
        <p className="text-balance text-body-tight font-semibold text-ink">
          <Link to={href} className="rounded-inline underline-offset-4 hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-highlight">
            {fav.title}
          </Link>
          {fav.releaseYear && <span className="font-normal text-slate"> ({fav.releaseYear})</span>}
        </p>
        <ScoreNumeral score={fav.rating} size="sm" tone="accent" digits={0} />
        {fav.reviewText && <p className="line-clamp-3 break-words text-pretty text-meta text-graphite">{fav.reviewText}</p>}
        {isOwn && (
          <button
            type="button"
            onClick={onClear}
            disabled={clearing}
            className="mt-auto inline-flex cursor-pointer items-center gap-1.5 self-start rounded-inline py-1 text-link-sm text-slate transition-colors hover:text-ink focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-highlight disabled:cursor-wait disabled:opacity-60"
          >
            {clearing && <Loader2 className="size-3.5 animate-spin motion-reduce:animate-none" aria-hidden="true" />}
            {clearing ? "Unpinning…" : "Unpin Favourite"}
          </button>
        )}
      </div>
    </section>
  )
}
