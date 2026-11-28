import { useMutation, useQueryClient } from "@tanstack/react-query"
import { createReview, deleteReview, rewatchReview, updateReview, type Placement, type WatchInput } from "../../api/reviewApi"
import { parseApiError, type ApiError, type ApiErrorKind } from "../../api/apiError"
import { movieKeys, myReviewKeys, profileKeys, rankingKeys, aiKeys } from "../../lib/queryKeys"

// Review writes, pessimistic: nothing on screen changes until the server has accepted the write.
// The server can genuinely refuse (validation, someone else's review, a review already deleted),
// and the score is computed server-side, so showing a guess first would only have to be undone.
//
// Each hook's onSuccess returns the invalidation promise. TanStack Query waits for a promise
// returned there, so isPending stays true until the film's score and review list have been
// refetched: the button stops spinning at the moment the page shows the new numbers.
//
// Writes are never retried automatically (queryClient.ts). The error is parsed once here, so
// components get copy that fits the action and a kind to branch on.

function useInvalidateFilm() {
  const queryClient = useQueryClient()
  // Ranking one film rescores its whole tier (a new favourite pushes the others' scores down), so
  // a write can change other films' Verdix scores too, not just this one's. Hence the broad
  // prefixes: every film (['movie']), the ranked lists, "Your reviews" and profiles. Only queries
  // on screen refetch now; the rest are marked stale and refetch when next shown, so this costs a
  // request or two, not one per cached film. No separate movieKeys.all(tmdbId): ['movie'] already
  // covers it, and a second overlapping invalidation would cancel and restart its refetch.
  return () =>
    Promise.all([
      queryClient.invalidateQueries({ queryKey: movieKeys.everyFilm }),
      queryClient.invalidateQueries({ queryKey: rankingKeys.all }),
      queryClient.invalidateQueries({ queryKey: myReviewKeys.all }),
      queryClient.invalidateQueries({ queryKey: profileKeys.all }),
      // Every AI answer is computed from the ranked list. Marked stale but not refetched now
      // (refetchType "none"): each one is a slow, paid model call, made only when next opened.
      queryClient.invalidateQueries({ queryKey: aiKeys.all, refetchType: "none" }),
    ])
}

// Create and rewatch nest the watch fields, so their @Valid errors arrive keyed "watch.reviewText";
// edit sends them bare ("reviewText"). One spelling for the form: the path prefix is dropped.
function withoutWatchPrefix(error: ApiError): ApiError {
  const fieldErrors = Object.fromEntries(Object.entries(error.fieldErrors).map(([k, v]) => [k.replace(/^watch\./, ""), v]))
  return { ...error, fieldErrors }
}

function withParsedError<T extends { error: unknown }>(mutation: T, overrides: Partial<Record<ApiErrorKind, string>>) {
  const parseError = (err: unknown): ApiError => withoutWatchPrefix(parseApiError(err, overrides))
  const error: ApiError | null = mutation.error ? parseError(mutation.error) : null
  // parseError too, for per-call onError callbacks (the toast) to word errors the same way.
  return { ...mutation, error, parseError }
}

export function useCreateReview(tmdbId: number) {
  const invalidate = useInvalidateFilm()
  const mutation = useMutation({
    mutationFn: ({ placement, watch }: { placement: Placement; watch: WatchInput }) => createReview(tmdbId, placement, watch),
    onSuccess: invalidate,
    // 409: they already reviewed it (another tab, a double-click). Refresh so the page swaps
    // "Rate This Film" for "Edit Your Review".
    onError: (err) => (parseApiError(err).kind === "conflict" ? invalidate() : undefined),
  })
  return withParsedError(mutation, {
    conflict: "You've already reviewed this film. Edit your existing review instead.",
    unauthorized: "Your session ended. Sign in again to post your review.",
    server: "Your review couldn't be posted. Try again in a moment.",
    "not-found": "This film is no longer available to review.",
  })
}

export function useUpdateReview() {
  const invalidate = useInvalidateFilm()
  const mutation = useMutation({
    mutationFn: ({ reviewId, watch }: { reviewId: number; watch: WatchInput }) => updateReview(reviewId, watch),
    onSuccess: invalidate,
    // A 404 means it was deleted elsewhere (another tab): refresh so the stale card disappears.
    onError: (err) => (parseApiError(err).kind === "not-found" ? invalidate() : undefined),
  })
  return withParsedError(mutation, {
    forbidden: "You can only edit your own reviews.",
    "not-found": "This review was deleted, so it can't be edited.",
    unauthorized: "Your session ended. Sign in again to save your changes.",
    server: "Your changes couldn't be saved. Try again in a moment.",
  })
}

// Re-review: a new watch and a new place in the list.
export function useRewatchReview() {
  const invalidate = useInvalidateFilm()
  const mutation = useMutation({
    mutationFn: ({ reviewId, placement, watch }: { reviewId: number; placement: Placement; watch: WatchInput }) =>
      rewatchReview(reviewId, placement, watch),
    onSuccess: invalidate,
    onError: (err) => (parseApiError(err).kind === "not-found" ? invalidate() : undefined),
  })
  return withParsedError(mutation, {
    forbidden: "You can only re-review your own reviews.",
    "not-found": "This review was deleted, so it can't be re-reviewed.",
    unauthorized: "Your session ended. Sign in again to save your re-review.",
    server: "Your re-review couldn't be saved. Try again in a moment.",
  })
}

export function useDeleteReview() {
  const invalidate = useInvalidateFilm()
  const mutation = useMutation({
    mutationFn: (reviewId: number) => deleteReview(reviewId),
    onSuccess: invalidate,
    onError: (err) => (parseApiError(err).kind === "not-found" ? invalidate() : undefined),
  })
  return withParsedError(mutation, {
    forbidden: "You can only delete your own reviews.",
    "not-found": "This review was already deleted.",
    unauthorized: "Your session ended. Sign in again to delete your review.",
    server: "Your review couldn't be deleted. Try again in a moment.",
  })
}
