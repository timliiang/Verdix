import { useMutation, useQuery } from "@tanstack/react-query"
import { fetchCharacterMatch, fetchMovieNight, fetchRankExplanation, fetchTasteRoast, fetchTiebreaker } from "../../api/aiApi"
import { retryAiRead, type AiRequestError } from "../../api/aiError"
import { useAuth } from "../../context/AuthContext"
import { aiKeys } from "../../lib/queryKeys"
import type { MovieNightRequest } from "../../schemas/aiSchema"

// TanStack Query hooks for the five AI features. Settings shared by the reads, and why:
// - staleTime 30 minutes: an answer only changes when the ranked list does, and review writes
//   already mark every AI answer stale (useReviewMutations). Re-opening a drawer or the Wrapped
//   page within that window costs nothing.
// - gcTime 1 hour: keep the answer in memory after the screen closes, for the same reason.
// - No refetch on focus or reconnect: a background model call nobody asked for is slow and paid.
// - retryAiRead: only a request that never arrived is repeated; never a 422 or a 429.
const AI_READ = {
  staleTime: 30 * 60_000,
  gcTime: 60 * 60_000,
  refetchOnWindowFocus: false,
  refetchOnReconnect: false,
  retry: retryAiRead,
} as const

// The protected routes guarantee a username; "" only covers the instant before AuthContext settles.
function useUsername() {
  return useAuth().username ?? ""
}

// period: "2026-11" (a month) or "2026" (a year).
export function useTasteRoast(period: string) {
  const username = useUsername()
  return useQuery<Awaited<ReturnType<typeof fetchTasteRoast>>, AiRequestError>({
    queryKey: aiKeys.roast(username, period),
    queryFn: ({ signal }) => fetchTasteRoast(period, signal),
    ...AI_READ,
  })
}

// enabled: false until the drawer opens, so a list of 40 films never fires 40 model calls.
export function useRankExplanation(tmdbId: number, { enabled }: { enabled: boolean }) {
  const username = useUsername()
  return useQuery<Awaited<ReturnType<typeof fetchRankExplanation>>, AiRequestError>({
    queryKey: aiKeys.explanation(username, tmdbId),
    queryFn: ({ signal }) => fetchRankExplanation(tmdbId, signal),
    enabled,
    ...AI_READ,
  })
}

export function useCharacterMatch() {
  const username = useUsername()
  return useQuery<Awaited<ReturnType<typeof fetchCharacterMatch>>, AiRequestError>({
    queryKey: aiKeys.character(username),
    queryFn: ({ signal }) => fetchCharacterMatch(signal),
    ...AI_READ,
  })
}

// Mutations, not queries: each is asked at a moment (a pair of films, a filled-in form) rather
// than read as a standing fact, and the backend doesn't cache the tiebreaker at all. Mutations are
// never retried (queryClient.ts), which suits a paid call.
export function useTiebreaker() {
  return useMutation<Awaited<ReturnType<typeof fetchTiebreaker>>, AiRequestError, { movieAId: number; movieBId: number }>({
    mutationFn: ({ movieAId, movieBId }) => fetchTiebreaker(movieAId, movieBId),
  })
}

export function useMovieNight() {
  return useMutation<Awaited<ReturnType<typeof fetchMovieNight>>, AiRequestError, MovieNightRequest>({
    mutationFn: fetchMovieNight,
  })
}
