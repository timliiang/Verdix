import { Link } from "react-router-dom"
import { ArrowUpRight, Drama, Popcorn, Sparkles } from "lucide-react"
import { cn } from "../../lib/utils"
import { AiBadge } from "./AiStates"

// Ways into the AI pages from the member's own profile. One wide yellow card for Wrapped (the
// headline feature) and two quieter ones beside it, so the row has a lead instead of three equal
// tiles. Whole cards are links; the arrow only says so.
export function AiEntryCards({ className }: { className?: string }) {
  return (
    <section aria-labelledby="ai-entry" className={cn("flex flex-col gap-4", className)}>
      <div className="flex items-center gap-3">
        <h2 id="ai-entry" className="text-heading-sm font-bold text-ink">
          Your taste, decoded
        </h2>
        <AiBadge />
      </div>
      <ul className="grid gap-4 md:grid-cols-2 lg:grid-cols-[1.5fr_1fr_1fr]">
        <li className="md:col-span-2 lg:col-span-1">
          <Link to="/wrapped" className={cn(card, "bg-action text-on-action hover:brightness-105")}>
            <Sparkles className="size-6" strokeWidth={1.75} aria-hidden="true" />
            <span className="mt-auto flex flex-col gap-1">
              <span className="text-heading-sm font-black tracking-tight">Wrapped</span>
              <span className="text-body text-on-action/80">This month, summed up and gently roasted.</span>
            </span>
            <ArrowUpRight className="absolute right-5 top-5 size-5 transition-transform group-hover:-translate-y-0.5 group-hover:translate-x-0.5" aria-hidden="true" />
          </Link>
        </li>
        <li>
          <Link to="/character-match" className={cn(card, "border border-hairline-soft bg-hairline text-ink hover:border-highlight/40")}>
            <Drama className="size-6 text-highlight" strokeWidth={1.75} aria-hidden="true" />
            <span className="mt-auto flex flex-col gap-1">
              <span className="text-body-tight font-semibold">Which character are you?</span>
              <span className="text-meta text-graphite">Cast from your top films.</span>
            </span>
            <ArrowUpRight className="absolute right-5 top-5 size-5 text-slate transition-transform group-hover:-translate-y-0.5 group-hover:translate-x-0.5" aria-hidden="true" />
          </Link>
        </li>
        <li>
          <Link to="/movie-night" className={cn(card, "border border-hairline-soft bg-hairline text-ink hover:border-highlight/40")}>
            <Popcorn className="size-6 text-highlight" strokeWidth={1.75} aria-hidden="true" />
            <span className="mt-auto flex flex-col gap-1">
              <span className="text-body-tight font-semibold">Movie night</span>
              <span className="text-meta text-graphite">One film for tonight, nobody's seen it.</span>
            </span>
            <ArrowUpRight className="absolute right-5 top-5 size-5 text-slate transition-transform group-hover:-translate-y-0.5 group-hover:translate-x-0.5" aria-hidden="true" />
          </Link>
        </li>
      </ul>
    </section>
  )
}

const card =
  "group relative flex h-full min-h-40 flex-col gap-6 rounded-2xl p-5 transition-[filter,border-color,transform] duration-200 hover:-translate-y-0.5 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-highlight motion-reduce:hover:translate-y-0"
