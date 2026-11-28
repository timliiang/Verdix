import { avatarSrc } from "../../api/profileApi"
import { initials } from "../../lib/format"
import { cn } from "../../lib/utils"

const sizes = {
  sm: { box: "size-9", text: "text-micro-caps", px: 36 },
  md: { box: "size-10", text: "text-button", px: 40 },
  lg: { box: "size-16", text: "text-subtitle", px: 64 },
  xl: { box: "size-28 sm:size-32", text: "text-heading-md", px: 128 },
} as const

interface AvatarProps {
  username: string
  imageUrl: string | null | undefined
  size?: keyof typeof sizes
  // Set when the photo is the only thing naming the person; otherwise decorative (alt="").
  alt?: string
  className?: string
}

// A member's photo, or their initials when they have none. Decorative by default: next to it the
// username is always written out, so a screen reader announcing "photo of critic" would repeat it.
export function Avatar({ username, imageUrl, size = "sm", alt = "", className }: AvatarProps) {
  const s = sizes[size]
  const src = avatarSrc(imageUrl)
  if (src) {
    return (
      <img
        src={src}
        alt={alt}
        width={s.px}
        height={s.px}
        // Avatar files never change behind a URL (a new upload is a new name), so decoding off the
        // main thread is safe and avoids a jank frame while scrolling long lists.
        decoding="async"
        className={cn(s.box, "shrink-0 rounded-full object-cover ring-1 ring-inset ring-ink/10", className)}
      />
    )
  }
  return (
    <span
      aria-hidden={alt ? undefined : true}
      role={alt ? "img" : undefined}
      aria-label={alt || undefined}
      className={cn(s.box, s.text, "grid shrink-0 place-items-center rounded-full bg-surface-cool font-bold text-ink-soft ring-1 ring-inset ring-hairline-soft", className)}
    >
      {initials(username)}
    </span>
  )
}
