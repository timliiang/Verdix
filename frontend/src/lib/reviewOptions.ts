import { Frown, Meh, Smile, type LucideIcon } from "lucide-react"

// The review vocabulary shared by the form, the cards and the filters: tiers, platforms and tags.
// The API speaks in stable values (LIKED, "prime-video"); the labels live here only, so wording can
// change without touching stored data. Platform and tag values must match the backend whitelist
// (review/WatchOptions.java), which refuses anything else.

export type ReviewTier = "LIKED" | "FINE" | "DISLIKED"

export interface TierMeta {
  value: ReviewTier
  // The answer to "How was it?"
  label: string
  // Short form for chips and filters.
  short: string
  icon: LucideIcon
  // The tier's colour as text (and the score), and as a soft fill with a border.
  text: string
  fill: string
  // A 2px tier-coloured ring, for the film being ranked.
  ring: string
  // Score slice in tenths, as ReviewTier.java: 67-100 is 6.7-10.0.
  lowTenths: number
  highTenths: number
}

// Best first, like the backend enum: index = rank of the tier.
export const tiers: readonly TierMeta[] = [
  {
    value: "LIKED",
    label: "I liked it!",
    short: "Liked it",
    icon: Smile,
    text: "text-tier-liked",
    fill: "border-tier-liked/40 bg-tier-liked/12",
    ring: "ring-2 ring-tier-liked/70",
    lowTenths: 67,
    highTenths: 100,
  },
  {
    value: "FINE",
    label: "It was fine",
    short: "It was fine",
    icon: Meh,
    text: "text-tier-fine",
    fill: "border-tier-fine/40 bg-tier-fine/12",
    ring: "ring-2 ring-tier-fine/70",
    lowTenths: 34,
    highTenths: 66,
  },
  {
    value: "DISLIKED",
    label: "I didn't like it",
    short: "Didn't like it",
    icon: Frown,
    text: "text-tier-disliked",
    fill: "border-tier-disliked/40 bg-tier-disliked/12",
    ring: "ring-2 ring-tier-disliked/70",
    lowTenths: 0,
    highTenths: 33,
  },
]

export function tierMeta(tier: ReviewTier): TierMeta {
  return tiers.find((t) => t.value === tier) ?? tiers[1]
}

// A copy of ReviewTier.scoreAt (backend), for the preview before saving; the server's number is
// the one stored. Integer tenths so it rounds exactly like the Java: both Math.rounds round halves
// up, and in tenths a half is exact (83.5), where in decimals it might be 8.3499...
// ReviewTierTest.java holds the cases; keep the two in step.
export function scoreAt(tier: ReviewTier, index: number, size: number): number {
  const { lowTenths: lo, highTenths: hi } = tierMeta(tier)
  const tenths = size <= 1 ? Math.round((lo + hi) / 2) : lo + Math.round(((hi - lo) * (size - 1 - index)) / (size - 1))
  return tenths / 10
}

export const platforms = [
  { value: "theater", label: "In a theater" },
  { value: "netflix", label: "Netflix" },
  { value: "prime-video", label: "Prime Video" },
  { value: "disney-plus", label: "Disney+" },
  { value: "max", label: "Max" },
  { value: "hulu", label: "Hulu" },
  { value: "apple-tv", label: "Apple TV+" },
  { value: "paramount-plus", label: "Paramount+" },
  { value: "peacock", label: "Peacock" },
  { value: "mubi", label: "MUBI" },
  { value: "criterion", label: "Criterion Channel" },
  { value: "youtube", label: "YouTube" },
  { value: "rent-buy", label: "Rented or bought digitally" },
  { value: "physical-media", label: "Blu-ray / DVD" },
  { value: "tv", label: "On TV" },
  { value: "plane", label: "On a plane" },
  { value: "other", label: "Somewhere else" },
] as const

export function platformLabel(value: string | null): string | null {
  return platforms.find((p) => p.value === value)?.label ?? null
}

export const MAX_TAGS = 5

export const reviewTags = [
  { value: "mind-bending", label: "Mind-bending" },
  { value: "tearjerker", label: "Tearjerker" },
  { value: "feel-good", label: "Feel-good" },
  { value: "edge-of-seat", label: "Edge of my seat" },
  { value: "comfort-watch", label: "Comfort watch" },
  { value: "visually-stunning", label: "Visually stunning" },
  { value: "great-soundtrack", label: "Great soundtrack" },
  { value: "slow-burn", label: "Slow burn" },
  { value: "funny", label: "Funny" },
  { value: "scary", label: "Scary" },
  { value: "thought-provoking", label: "Thought-provoking" },
  { value: "hidden-gem", label: "Hidden gem" },
  { value: "overrated", label: "Overrated" },
  { value: "underrated", label: "Underrated" },
  { value: "rewatchable", label: "Rewatchable" },
  { value: "date-night", label: "Date night" },
  { value: "family-friendly", label: "Family-friendly" },
  { value: "fell-asleep", label: "Fell asleep" },
] as const

export function tagLabel(value: string): string {
  return reviewTags.find((t) => t.value === value)?.label ?? value
}

// 1 -> "1st", 2 -> "2nd", 11 -> "11th", 23 -> "23rd", in English (the app's only language so far).
const ordinalRules = new Intl.PluralRules("en", { type: "ordinal" })
const ordinalSuffix: Record<string, string> = { one: "st", two: "nd", few: "rd", other: "th" }
export function ordinal(n: number): string {
  return `${n}${ordinalSuffix[ordinalRules.select(n)] ?? "th"}`
}
