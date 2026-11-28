import { formatReleaseDate } from "../../lib/format"
import { ordinal, platformLabel } from "../../lib/reviewOptions"

// The small print of one watch, shared by every review card: when, where, which viewing, and (for
// the author only) who with. Parts that weren't filled in are simply left out.
//
// The viewing is mentioned only from the second on ("3rd watch"): on a card, "1st watch" is just
// noise. A history list passes alwaysCount, since there every entry is a numbered viewing.
export function watchFacts(
  w: { watchedDate: string | null; platform: string | null; watchCount: number; watchedWith?: string | null },
  alwaysCount = false,
): string[] {
  const facts: string[] = []
  const date = formatReleaseDate(w.watchedDate)
  if (date) facts.push(`Watched ${date}`)
  const where = platformLabel(w.platform)
  if (where) facts.push(where)
  if (w.watchedWith) facts.push(`with ${w.watchedWith}`)
  if (w.watchCount > 1 || alwaysCount) facts.push(w.watchCount === 1 ? "First watch" : `${ordinal(w.watchCount)} watch`)
  return facts
}
