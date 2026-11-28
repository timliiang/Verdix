import { useId } from "react"
import { X } from "lucide-react"
import { Chip } from "../catalog/FilterPanel"
import { SortOptions } from "../reviews/SortPanel"
import { buttonClass } from "../ui/buttonClass"
import { tierFilters, type GenreCount, type ProfileReviewQuery } from "../../api/profileApi"
import { tierMeta } from "../../lib/reviewOptions"
import { cn } from "../../lib/utils"
import type { MyReviewSort } from "../../api/reviewApi"

const countFormat = new Intl.NumberFormat()

export interface ReviewFilterControls {
  query: ProfileReviewQuery
  genres: GenreCount[]
  decades: number[]
  activeFilterCount: number
  setSort: (sort: MyReviewSort) => void
  setGenre: (genre: string | null) => void
  setTier: (tier: ProfileReviewQuery["tier"]) => void
  setDecade: (decade: number | null) => void
  clearFilters: () => void
}

// The three filters as chip groups. How they felt and Release come first: they are short fixed lists, so
// they stay in view at the top of the sidebar, while Genre can run to twenty chips and goes last.
// (Genre first pushed the other two below the fold of the sticky, internally scrolling panel.)
// Each group is single-choice (radios with an "Any" chip): one genre at
// a time reads simply ("their Horror reviews"), and every option listed is guaranteed to match at
// least one review, because the backend sends only the genres and decades this member has.
export function FilterGroups({ query, genres, decades, setGenre, setTier, setDecade }: ReviewFilterControls) {
  const genreName = useId()
  const tierName = useId()
  const decadeName = useId()
  return (
    <div className="flex flex-col gap-7">
      <fieldset>
        <legend className="text-link-sm text-ink">How they felt</legend>
        <div className="mt-3 flex flex-wrap gap-2">
          <Chip type="radio" name={tierName} checked={query.tier === null} onChange={() => setTier(null)}>
            Any
          </Chip>
          {tierFilters.map((t) => {
            const Icon = tierMeta(t.tier).icon
            return (
              <Chip key={t.value} type="radio" name={tierName} checked={query.tier === t.value} onChange={() => setTier(t.value)}>
                <Icon className={cn("size-3.5", tierMeta(t.tier).text)} strokeWidth={2} aria-hidden="true" />
                {t.label}
              </Chip>
            )
          })}
        </div>
      </fieldset>

      {decades.length > 0 && (
        <fieldset>
          <legend className="text-link-sm text-ink">Release</legend>
          <div className="mt-3 flex flex-wrap gap-2">
            <Chip type="radio" name={decadeName} checked={query.decade === null} onChange={() => setDecade(null)}>
              Any year
            </Chip>
            {decades.map((d) => (
              <Chip key={d} type="radio" name={decadeName} checked={query.decade === d} onChange={() => setDecade(d)}>
                <span className="tabular-nums">{d}s</span>
              </Chip>
            ))}
          </div>
        </fieldset>
      )}

      {genres.length > 0 && (
        <fieldset>
          <legend className="text-link-sm text-ink">Genre</legend>
          <div className="mt-3 flex flex-wrap gap-2">
            <Chip type="radio" name={genreName} checked={query.genre === null} onChange={() => setGenre(null)}>
              Any genre
            </Chip>
            {genres.map((g) => (
              <Chip key={g.genre} type="radio" name={genreName} checked={query.genre === g.genre} onChange={() => setGenre(g.genre)}>
                {g.genre}
                <span className="tabular-nums text-slate">{countFormat.format(g.count)}</span>
              </Chip>
            ))}
          </div>
        </fieldset>
      )}
    </div>
  )
}

// lg and up: sort and filters in one sticky column beside the list, like /reviews' sort sidebar.
// It scrolls internally when a member with many genres makes it taller than the screen.
export function ReviewFilterSidebar(controls: ReviewFilterControls) {
  const titleId = useId()
  return (
    <aside
      aria-labelledby={titleId}
      className="sticky top-24 flex max-h-[calc(100dvh-7rem)] w-72 shrink-0 flex-col gap-5 self-start overflow-y-auto overscroll-contain rounded-2xl border border-hairline-soft bg-hairline p-5"
    >
      <h3 id={titleId} className="sr-only">
        Sort and filter reviews
      </h3>
      <SortOptions sort={controls.query.sort} onChange={controls.setSort} />
      <div className="h-px bg-hairline-soft" aria-hidden="true" />
      <div className="flex items-center justify-between">
        <span className="text-body-tight font-semibold text-ink">Filters</span>
        <button
          type="button"
          onClick={controls.clearFilters}
          disabled={controls.activeFilterCount === 0}
          className={buttonClass("text-link", "text-slate hover:text-ink")}
        >
          Clear All
        </button>
      </div>
      <FilterGroups {...controls} />
    </aside>
  )
}

const removeChip =
  "inline-flex h-8 cursor-pointer items-center gap-1.5 rounded-full border border-action/60 bg-action/15 pl-3 pr-2 text-meta text-highlight transition-colors hover:bg-action/25 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-highlight"

// Below lg the filter panel is collapsed, so the filters in force would be invisible. This row
// keeps each one on screen and removable in one tap, so a short list always shows why it's short.
export function ActiveReviewFilters({ query, setGenre, setTier, setDecade, clearFilters, activeFilterCount }: ReviewFilterControls) {
  if (activeFilterCount === 0) return null
  return (
    <div className="flex flex-wrap items-center gap-2">
      {query.genre && (
        <button type="button" onClick={() => setGenre(null)} className={removeChip} aria-label={`Remove ${query.genre} filter`}>
          {query.genre}
          <X className="size-3.5" strokeWidth={2} aria-hidden="true" />
        </button>
      )}
      {query.tier && (
        <button type="button" onClick={() => setTier(null)} className={removeChip} aria-label={`Remove ${tierLabelOf(query.tier)} filter`}>
          {tierLabelOf(query.tier)}
          <X className="size-3.5" strokeWidth={2} aria-hidden="true" />
        </button>
      )}
      {query.decade !== null && (
        <button type="button" onClick={() => setDecade(null)} className={removeChip} aria-label={`Remove ${query.decade}s filter`}>
          {query.decade}s
          <X className="size-3.5" strokeWidth={2} aria-hidden="true" />
        </button>
      )}
      <button type="button" onClick={clearFilters} className={buttonClass("text-link", "ml-1 text-slate hover:text-ink")}>
        Clear All
      </button>
    </div>
  )
}

function tierLabelOf(value: ProfileReviewQuery["tier"]): string {
  return tierFilters.find((t) => t.value === value)?.label ?? ""
}
