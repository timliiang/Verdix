import api from "./axios"
import type { ReviewTier } from "../lib/reviewOptions"

// The signed-in review endpoints (backend ReviewController, MyReviewsController). All need a token;
// the Axios interceptor adds it, and signs the user out if the backend answers 401.

// Mirrors WatchInput: the details of one viewing. Every field is optional. reviewText may be ""
// (a score with no words); watchedDate is ISO (YYYY-MM-DD) or null; platform and tags use the values
// in lib/reviewOptions.ts. viewingNumber counts viewings including this one (1 = first watch); the
// server ignores it on a rewatch, where it counts for itself.
export interface WatchInput {
  viewingNumber: number | null
  watchedDate: string | null
  platform: string | null
  watchedWith: string | null
  reviewText: string
  tags: string[]
}

// Mirrors WatchResponse: one logged viewing, as its author sees it.
export interface Watch {
  id: number
  viewingNumber: number
  watchedDate: string | null
  platform: string | null
  // Only ever sent to the author.
  watchedWith: string | null
  reviewText: string
  tags: string[]
  createdAt: string
}

// Mirrors ReviewDetailResponse: the member's own review in full, from GET /mine and every write.
export interface SavedReview {
  id: number
  movieId: number
  tier: ReviewTier
  // 0.0-10.0, one decimal, from where the film sits in their list.
  score: number
  // 1-based, within the tier and across their whole list.
  tierRank: number
  tierSize: number
  overallRank: number
  rankedCount: number
  watchCount: number
  // Newest first: watches[0] is the current one, the one Edit changes.
  watches: Watch[]
  createdAt: string
}

// Mirrors RankedFilm: an opponent for the head-to-heads.
export interface RankedFilm {
  reviewId: number
  tmdbId: number
  title: string
  releaseYear: number | null
  posterPath: string | null
  score: number
}

// GET /api/reviews/mine?tmdbId=. The signed-in member's review of this film, or null. The backend
// answers 204 No Content (empty body) when there is none; Axios turns an empty body into "".
export async function fetchMyReview(tmdbId: number, signal?: AbortSignal): Promise<SavedReview | null> {
  const { data } = await api.get<SavedReview | "">("/api/reviews/mine", { params: { tmdbId }, signal })
  return data || null
}

// GET /api/users/me/rankings?tier=. One tier of the member's list, best first, unpaged: the
// binary search needs to reach any position.
export async function fetchRanking(tier: ReviewTier, signal?: AbortSignal): Promise<RankedFilm[]> {
  const { data } = await api.get<RankedFilm[]>("/api/users/me/rankings", { params: { tier }, signal })
  return data
}

// Where the head-to-heads put the film: its tier, and its index in that tier's list as fetched
// (0 = above everything), without the film itself for a rewatch.
export interface Placement {
  tier: ReviewTier
  position: number
}

// POST /api/reviews. The first review of a film is what stores the film in the Verdix database.
// 409 if this member already reviewed the film (one review per member per film).
export async function createReview(tmdbId: number, placement: Placement, watch: WatchInput): Promise<SavedReview> {
  const { data } = await api.post<SavedReview>("/api/reviews", { tmdbId, ...placement, watch })
  return data
}

// PUT /api/reviews/{id}: Edit, the latest watch's details only. The rank never changes here.
// 403 if it is someone else's review, 404 if it was deleted meanwhile.
export async function updateReview(reviewId: number, watch: WatchInput): Promise<SavedReview> {
  const { data } = await api.put<SavedReview>(`/api/reviews/${reviewId}`, watch)
  return data
}

// POST /api/reviews/{id}/rewatch: Re-review, a new watch and a new rank. Same 403/404 as update.
export async function rewatchReview(reviewId: number, placement: Placement, watch: WatchInput): Promise<SavedReview> {
  const { data } = await api.post<SavedReview>(`/api/reviews/${reviewId}/rewatch`, { ...placement, watch })
  return data
}

// DELETE /api/reviews/{id}. 204 on success; same 403/404 cases as update.
export async function deleteReview(reviewId: number): Promise<void> {
  await api.delete(`/api/reviews/${reviewId}`)
}

// --- "Your reviews" (/reviews, signed-in only) ---

// The orders GET /api/users/me/reviews accepts (backend MyReviewSort). Anything else is a 400.
export const myReviewSorts = [
  { value: "rating-desc", label: "Highest ranked" },
  { value: "rating-asc", label: "Lowest ranked" },
  { value: "newest", label: "Newest reviews" },
  { value: "oldest", label: "Oldest reviews" },
  { value: "watched", label: "Recently watched" },
  { value: "title", label: "Title A–Z" },
] as const

export type MyReviewSort = (typeof myReviewSorts)[number]["value"]
export const DEFAULT_MY_REVIEW_SORT: MyReviewSort = "rating-desc"

export function isMyReviewSort(value: string | null): value is MyReviewSort {
  return myReviewSorts.some((s) => s.value === value)
}

// Mirrors MyReviewResponse: a review's rank and latest watch, plus the film it is about.
export interface MyReview {
  id: number
  tmdbId: number
  title: string
  releaseYear: number | null
  posterPath: string | null
  tier: ReviewTier
  score: number
  reviewText: string
  watchedDate: string | null
  platform: string | null
  tags: string[]
  watchCount: number
  // ISO local date-time
  createdAt: string
}

export interface MyReviewPage {
  content: MyReview[]
  totalElements: number
  last: boolean
  number: number
}

export const MY_REVIEWS_PAGE_SIZE = 20

// GET /api/users/me/reviews. "me" is the token's user, so this only ever lists the caller's own.
export async function fetchMyReviews(sort: MyReviewSort, page: number, signal?: AbortSignal): Promise<MyReviewPage> {
  const { data } = await api.get<MyReviewPage>("/api/users/me/reviews", {
    params: { sort, page, size: MY_REVIEWS_PAGE_SIZE },
    signal,
  })
  return data
}
