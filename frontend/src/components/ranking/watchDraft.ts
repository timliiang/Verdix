import type { WatchInput } from "../../api/reviewApi"

// Mirrors the backend's limits (WatchInput.java).
export const MAX_TEXT = 1000
export const MAX_WITH = 100
export const MAX_VIEWINGS = 999

// The form's own shape. Close to WatchInput, but in the terms the controls use: "" for an
// unpicked select or empty text box, and the first-watch toggle kept apart from the count, so
// flipping to "Rewatch" and back doesn't lose the number someone typed.
export interface WatchDraft {
  firstWatch: boolean
  // Only used when !firstWatch: total times seen, this one included (so at least 2).
  timesSeen: number
  watchedDate: string | null
  platform: string
  watchedWith: string
  reviewText: string
  tags: string[]
}

export function draftFrom(watch: Partial<WatchInput> | null): WatchDraft {
  const n = watch?.viewingNumber ?? 1
  return {
    firstWatch: n <= 1,
    timesSeen: Math.max(2, n),
    watchedDate: watch?.watchedDate ?? null,
    platform: watch?.platform ?? "",
    watchedWith: watch?.watchedWith ?? "",
    reviewText: watch?.reviewText ?? "",
    tags: watch?.tags ?? [],
  }
}

// What gets sent. viewingNumber is null when the count isn't the member's to set (a rewatch, or
// an edit of a later watch): the server keeps or computes it.
export function toWatchInput(d: WatchDraft, viewingEditable: boolean): WatchInput {
  const clampedTimes = Math.min(MAX_VIEWINGS, Math.max(2, Math.round(d.timesSeen) || 2))
  return {
    viewingNumber: viewingEditable ? (d.firstWatch ? 1 : clampedTimes) : null,
    watchedDate: d.watchedDate,
    platform: d.platform || null,
    watchedWith: d.watchedWith.trim() || null,
    reviewText: d.reviewText.trim(),
    tags: d.tags,
  }
}
