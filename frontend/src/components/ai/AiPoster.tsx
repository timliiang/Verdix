import { useState } from "react"
import { Film } from "lucide-react"
import { cn } from "../../lib/utils"
import { posterSrcSet, posterUrl } from "../../lib/tmdbImage"

// A poster with a placeholder for a missing path or an image that fails to load (an AI answer can
// point at a film whose artwork TMDB has since replaced). Fixed 2:3 box, so nothing shifts on load.
export function AiPoster({ path, sizes, className, eager = false }: { path: string | null | undefined; sizes: string; className?: string; eager?: boolean }) {
  const [broken, setBroken] = useState(false)
  if (!path || broken) {
    return (
      <div className={cn("grid aspect-[2/3] w-full place-items-center rounded-xl bg-surface-cool text-slate", className)}>
        <Film className="size-8" strokeWidth={1.5} aria-hidden="true" />
      </div>
    )
  }
  return (
    <img
      src={posterUrl(path, 342)}
      srcSet={posterSrcSet(path)}
      sizes={sizes}
      alt=""
      width={342}
      height={513}
      loading={eager ? "eager" : "lazy"}
      fetchPriority={eager ? "high" : undefined}
      onError={() => setBroken(true)}
      className={cn("aspect-[2/3] w-full rounded-xl bg-surface-cool object-cover ring-1 ring-inset ring-ink/10", className)}
    />
  )
}
