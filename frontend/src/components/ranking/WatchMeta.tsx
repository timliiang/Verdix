import { cn } from "../../lib/utils"
import { tagLabel, tierMeta, type ReviewTier } from "../../lib/reviewOptions"

// Small pieces every review card shares. The facts line is built by watchFacts (watchFacts.ts).

export function WatchFacts({ facts, className }: { facts: string[]; className?: string }) {
  if (facts.length === 0) return null
  return (
    <p className={cn("flex flex-wrap items-center gap-x-1.5 gap-y-1 text-meta text-slate", className)}>
      {facts.map((f, i) => (
        <span key={i} className="inline-flex items-center gap-1.5">
          {i > 0 && <span aria-hidden="true">·</span>}
          {f}
        </span>
      ))}
    </p>
  )
}

export function TagList({ tags }: { tags: string[] }) {
  if (tags.length === 0) return null
  return (
    <ul className="flex flex-wrap gap-1.5" aria-label="Tags">
      {tags.map((t) => (
        <li key={t} className="rounded-full border border-hairline-soft px-2.5 py-0.5 text-meta text-graphite">
          {tagLabel(t)}
        </li>
      ))}
    </ul>
  )
}

// The tier in words with its face: colour is never the only signal of how someone felt.
export function TierLabel({ tier, className }: { tier: ReviewTier; className?: string }) {
  const meta = tierMeta(tier)
  const Icon = meta.icon
  return (
    <span className={cn("inline-flex items-center gap-1 text-meta font-medium", meta.text, className)}>
      <Icon className="size-3.5" strokeWidth={2} aria-hidden="true" />
      {meta.short}
    </span>
  )
}
