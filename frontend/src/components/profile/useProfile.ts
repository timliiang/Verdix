import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from "@tanstack/react-query"
import { useSearchParams } from "react-router-dom"
import {
  clearFavourite,
  fetchMe,
  fetchProfile,
  fetchProfileReviews,
  isScoreBand,
  removeAvatar,
  setFavourite,
  uploadAvatar,
  type ProfileReviewQuery,
} from "../../api/profileApi"
import { DEFAULT_MY_REVIEW_SORT, isMyReviewSort, type MyReviewSort } from "../../api/reviewApi"
import { parseApiError } from "../../api/apiError"
import { useAuth } from "../../context/AuthContext"
import { meKeys, profileKeys, settingsKeys } from "../../lib/queryKeys"

export function useProfile(username: string) {
  return useQuery({
    queryKey: profileKeys.detail(username),
    queryFn: ({ signal }) => fetchProfile(username, signal),
  })
}

// The list's sort and filters live in the URL (?sort=newest&genre=Drama&score=9-10&decade=1990),
// like /reviews and /movies: refresh-safe, Back steps through changes, a link opens the same view.
// Every param is validated on the way in; anything unrecognised (an old link, a typo) is dropped
// rather than sent to the API to fail.
export function useProfileReviewQuery() {
  const [params, setParams] = useSearchParams()
  const rawSort = params.get("sort")
  const rawScore = params.get("score")
  const rawDecade = Number(params.get("decade"))

  const query: ProfileReviewQuery = {
    sort: isMyReviewSort(rawSort) ? rawSort : DEFAULT_MY_REVIEW_SORT,
    genre: params.get("genre") || null,
    score: isScoreBand(rawScore) ? rawScore : null,
    decade: Number.isInteger(rawDecade) && rawDecade > 0 && rawDecade % 10 === 0 ? rawDecade : null,
  }

  // One writer for all four: the default (or null) is the bare URL, so /u/x and "highest rated,
  // no filters" are one address. preventScrollReset: the list changes in place, the page stays put.
  const update = (patch: Partial<ProfileReviewQuery>) => {
    setParams(
      (prev) => {
        const p = new URLSearchParams(prev)
        const next = { ...query, ...patch }
        const set = (key: string, value: string | null) => (value === null ? p.delete(key) : p.set(key, value))
        set("sort", next.sort === DEFAULT_MY_REVIEW_SORT ? null : next.sort)
        set("genre", next.genre)
        set("score", next.score)
        set("decade", next.decade === null ? null : String(next.decade))
        return p
      },
      { preventScrollReset: true },
    )
  }

  const activeFilterCount = [query.genre, query.score, query.decade].filter((v) => v !== null).length

  return {
    query,
    activeFilterCount,
    setSort: (sort: MyReviewSort) => update({ sort }),
    setGenre: (genre: string | null) => update({ genre }),
    setScore: (score: ProfileReviewQuery["score"]) => update({ score }),
    setDecade: (decade: number | null) => update({ decade }),
    clearFilters: () => update({ genre: null, score: null, decade: null }),
  }
}

export function useProfileReviews(username: string, q: ProfileReviewQuery) {
  const query = useInfiniteQuery({
    queryKey: profileKeys.reviews(username, q),
    queryFn: ({ pageParam, signal }) => fetchProfileReviews(username, q, pageParam, signal),
    initialPageParam: 0,
    getNextPageParam: (last) => (last.last ? undefined : last.number + 1),
    // Previous results stay on screen (dimmed) while a new sort or filter loads.
    placeholderData: (previous) => previous,
  })
  const reviews = query.data?.pages.flatMap((p) => p.content) ?? []
  const total = query.data?.pages.at(-1)?.totalElements ?? 0
  return { query, reviews, total }
}

// The signed-in member's own account, for the nav avatar. Long staleTime: it only changes when
// they change it, and that mutation updates this cache directly.
export function useMe() {
  const { username } = useAuth()
  return useQuery({
    queryKey: meKeys.detail(username ?? ""),
    queryFn: ({ signal }) => fetchMe(signal),
    enabled: username !== null,
    staleTime: 10 * 60_000,
  })
}

// Photo and favourite writes. Each refreshes everything that shows the changed data:
// - the profile (photo, favourite) and its review list (the favourite marker),
// - the nav avatar (meKeys),
// - after a photo change, film pages too: their review cards show reviewers' photos.
// Errors are parsed here once so components just render error.message.
export function useProfileMutations(username: string) {
  const client = useQueryClient()
  // Settings shows the photo too, so it is refreshed alongside the profile.
  const refreshProfile = () => {
    client.invalidateQueries({ queryKey: settingsKeys.detail(username) })
    return client.invalidateQueries({ queryKey: profileKeys.detail(username) })
  }

  const upload = useMutation({
    mutationFn: uploadAvatar,
    onSuccess: (me) => {
      client.setQueryData(meKeys.detail(username), me)
      client.invalidateQueries({ queryKey: ["movie"] })
      return refreshProfile()
    },
  })

  const remove = useMutation({
    mutationFn: removeAvatar,
    onSuccess: () => {
      client.invalidateQueries({ queryKey: meKeys.detail(username) })
      client.invalidateQueries({ queryKey: ["movie"] })
      return refreshProfile()
    },
  })

  // Returning the invalidation promise keeps the mutation pending until the refetch lands, so the
  // star doesn't flicker back to its old state between "saved" and "list refreshed".
  const favourite = useMutation({
    mutationFn: (tmdbId: number | null) => (tmdbId === null ? clearFavourite() : setFavourite(tmdbId)),
    onSuccess: refreshProfile,
  })

  return { upload, remove, favourite, parseError: (e: unknown) => parseApiError(e) }
}
