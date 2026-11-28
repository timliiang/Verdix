import api from "./axios"
import type { MyReview, MyReviewPage, MyReviewSort } from "./reviewApi"
import type { UserResponse } from "../types/User"
import { tiers, type ReviewTier } from "../lib/reviewOptions"

// Member profiles (backend ProfileController + MyProfileController). Every call needs a token:
// profiles are signed-in only, like the /u/:username route that shows them.

export interface GenreCount {
  genre: string
  count: number
}

// Mirrors ProfileStats. averageRating and topGenre are null until the member has a review.
export interface ProfileStats {
  reviewCount: number
  averageRating: number | null
  topGenre: string | null
}

// Mirrors ProfileResponse: public details only (no email, no id).
// A private profile seen by someone else has privateProfile true and only the name and photo:
// bio, memberSince, stats and favourite are null, genres and decades empty.
export interface Profile {
  username: string
  displayName: string | null
  privateProfile: boolean
  // A path like "/api/uploads/avatars/<uuid>.jpg"; pass it through avatarSrc(). Null: no photo.
  imageUrl: string | null
  bio: string | null
  // ISO local date-time
  memberSince: string | null
  stats: ProfileStats | null
  favourite: MyReview | null
  // The filter options: only genres and decades that match at least one of their reviews.
  genres: GenreCount[]
  decades: number[]
}

// --- Review filters, as the URL and the API spell them ---

// By tier rather than by score range: scores are one-decimal and come from rank, so whole-number
// bands would leave gaps (8.5 is in neither 7-8 nor 9-10), and "what did they love?" is exactly
// what a tier already answers. The URL spells them in lower case (?tier=liked); the API accepts
// either case.
export const tierFilters = tiers.map((t) => ({ value: t.value.toLowerCase() as Lowercase<ReviewTier>, label: t.short, tier: t.value }))

export type TierFilter = Lowercase<ReviewTier>

export function isTierFilter(value: string | null): value is TierFilter {
  return tierFilters.some((t) => t.value === value)
}

export interface ProfileReviewQuery {
  sort: MyReviewSort
  genre: string | null
  tier: TierFilter | null
  // First year of a decade (1990), or null for any.
  decade: number | null
}

export const PROFILE_REVIEWS_PAGE_SIZE = 20

// GET /api/profiles/{username}. 404 when nobody has that name.
export async function fetchProfile(username: string, signal?: AbortSignal): Promise<Profile> {
  const { data } = await api.get<Profile>(`/api/profiles/${encodeURIComponent(username)}`, { signal })
  return data
}

// GET /api/profiles/{username}/reviews. Filters left out of the params when unset, so the request
// (and the server's defaults) stay the same as an unfiltered list.
export async function fetchProfileReviews(username: string, q: ProfileReviewQuery, page: number, signal?: AbortSignal): Promise<MyReviewPage> {
  const { data } = await api.get<MyReviewPage>(`/api/profiles/${encodeURIComponent(username)}/reviews`, {
    params: {
      sort: q.sort,
      genre: q.genre ?? undefined,
      tier: q.tier ?? undefined,
      decade: q.decade ?? undefined,
      page,
      size: PROFILE_REVIEWS_PAGE_SIZE,
    },
    signal,
  })
  return data
}

// GET /api/users/me: the signed-in member, for the avatar in the nav.
export async function fetchMe(signal?: AbortSignal): Promise<UserResponse> {
  const { data } = await api.get<UserResponse>("/api/users/me", { signal })
  return data
}

// PUT /api/users/me/avatar as multipart/form-data, one part named "file".
//
// The Content-Type override is needed, not decoration. The shared Axios instance defaults to
// application/json, and Axios turns a FormData body into JSON when the type says JSON, which would
// send no file at all. Naming multipart/form-data skips that conversion; the browser then fills in
// the real header with its boundary (the marker separating the parts), which only it knows.
export async function uploadAvatar(image: Blob): Promise<UserResponse> {
  const form = new FormData()
  form.append("file", image, "avatar.jpg")
  const { data } = await api.put<UserResponse>("/api/users/me/avatar", form, {
    headers: { "Content-Type": "multipart/form-data" },
  })
  return data
}

export async function removeAvatar(): Promise<void> {
  await api.delete("/api/users/me/avatar")
}

// PUT /api/users/me/favourite. 400 unless the member reviewed the film.
export async function setFavourite(tmdbId: number): Promise<void> {
  await api.put("/api/users/me/favourite", { tmdbId })
}

export async function clearFavourite(): Promise<void> {
  await api.delete("/api/users/me/favourite")
}

// Avatar paths are relative to the API ("/api/uploads/..."). In dev the Vite proxy serves /api, so
// the path works as is; when the API lives elsewhere (VITE_API_BASE_URL) it must be prefixed, the
// same way Axios prefixes requests. Absolute URLs pass through untouched.
export function avatarSrc(imageUrl: string | null | undefined): string | null {
  if (!imageUrl) return null
  if (!imageUrl.startsWith("/")) return imageUrl
  const base = (import.meta.env.VITE_API_BASE_URL ?? "").replace(/\/$/, "")
  return base + imageUrl
}
