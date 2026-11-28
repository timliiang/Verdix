import { useState } from "react"
import { useMyReview } from "./useMovieDetail"
import { useDeleteReview } from "./useReviewMutations"
import { useToast } from "../ui/useToast"
import { reviewQuips } from "../../lib/reviewQuips"
import type { ApiError } from "../../api/apiError"
import type { SavedReview } from "../../api/reviewApi"
import type { ReviewMode } from "./ReviewFormDialog"

// Everything about writing, editing, re-reviewing and deleting the member's own review of a film,
// in one place.
//
// Lifted to the film page (MovieContent) because two distant parts of the page drive it: the hero's
// "Rate This Film" / "Edit Your Review" button at the top, and the Edit / Delete links on the
// member's own card down in Reviews. State lives in their closest common ancestor; both just call
// open() or requestDelete(id). ReviewEditorLayer renders the popups and the toast once per page.
export function useReviewEditor(tmdbId: number) {
  const mine = useMyReview(tmdbId)
  const remove = useDeleteReview()
  const toast = useToast()
  // Which flow is open, if any. Edit and Re-review are separate on purpose: Edit fixes the latest
  // watch's details and never moves the film; Re-review logs another watch and re-ranks it.
  const [editorMode, setEditorMode] = useState<ReviewMode | null>(null)
  // The id of the review awaiting delete confirmation. Held here, not in a card, so the dialog
  // survives the card disappearing when the list refetches (e.g. after "already deleted").
  const [confirming, setConfirming] = useState<number | null>(null)

  return {
    mine,
    remove,
    toast,
    editorMode,
    confirming,
    // "create" when they have no review yet; the hero and cards ask for "edit" or "rewatch".
    open: (mode: ReviewMode) => setEditorMode(mode),
    close: () => setEditorMode(null),
    onSaved: (mode: ReviewMode, saved: SavedReview) => {
      setEditorMode(null)
      const quip = mode === "create" ? reviewQuips.created() : mode === "edit" ? reviewQuips.updated() : reviewQuips.rewatched()
      // Ranking writes say where the film landed: that's the news. An edit doesn't move it.
      const where = mode === "edit" ? "" : ` It's #${saved.overallRank} of ${saved.rankedCount} in your list, at ${saved.score.toFixed(1)}.`
      toast.show({ tone: "success", title: quip.title, body: quip.body + where })
    },
    onFailed: (error: ApiError) => toast.show({ tone: "error", ...reviewQuips.failed(error) }),
    // From a card's Delete, or the edit popup's Delete (which it replaces rather than stacking).
    requestDelete: (reviewId: number) => {
      setEditorMode(null)
      setConfirming(reviewId)
    },
    cancelDelete: () => {
      setConfirming(null)
      remove.reset()
    },
    confirmDelete: () => {
      if (confirming === null) return
      // Closes only on success; on failure the dialog stays open with the error.
      remove.mutate(confirming, {
        onSuccess: () => {
          setConfirming(null)
          toast.show({ tone: "success", ...reviewQuips.deleted() })
        },
      })
    },
  }
}

export type ReviewEditor = ReturnType<typeof useReviewEditor>
