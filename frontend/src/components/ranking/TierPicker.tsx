import { cn } from "../../lib/utils"
import { tiers, type ReviewTier } from "../../lib/reviewOptions"

// "How was it?": the first, gut-level answer. Picking a tier immediately starts the head-to-heads
// against films already in it, so each choice is a button (one tap, then the flow moves on), not
// a radio that waits for a separate Next.
//
// Colour is never the only signal: each tier also has its own face icon and its words.
export function TierPicker({ current, onPick, disabled }: { current: ReviewTier | null; onPick: (tier: ReviewTier) => void; disabled?: boolean }) {
  return (
    <ul className="grid gap-3 sm:grid-cols-3">
      {tiers.map((t) => {
        const Icon = t.icon
        const selected = current === t.value
        return (
          <li key={t.value}>
            <button
              type="button"
              onClick={() => onPick(t.value)}
              disabled={disabled}
              aria-pressed={selected}
              className={cn(
                "group flex w-full cursor-pointer items-center gap-3 rounded-2xl border p-4 text-left transition-[transform,background-color,border-color] duration-150 sm:flex-col sm:gap-2 sm:py-6 sm:text-center",
                "hover:-translate-y-0.5 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-highlight active:translate-y-px",
                "disabled:cursor-not-allowed disabled:opacity-50 motion-reduce:hover:translate-y-0",
                selected ? cn(t.fill, "border-2") : cn("border-hairline-soft bg-hairline", hoverFill[t.value]),
              )}
            >
              <span className={cn("grid size-11 shrink-0 place-items-center rounded-full border", t.fill, t.text)}>
                <Icon className="size-6" strokeWidth={1.75} aria-hidden="true" />
              </span>
              <span className="text-body-tight font-semibold text-ink">{t.label}</span>
            </button>
          </li>
        )
      })}
    </ul>
  )
}

// Spelled out per tier (not built from strings) so Tailwind can see each full class name.
const hoverFill: Record<ReviewTier, string> = {
  LIKED: "hover:border-tier-liked/50 hover:bg-tier-liked/8",
  FINE: "hover:border-tier-fine/50 hover:bg-tier-fine/8",
  DISLIKED: "hover:border-tier-disliked/50 hover:bg-tier-disliked/8",
}
