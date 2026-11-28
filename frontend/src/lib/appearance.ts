// Appearance & accessibility preferences: one small store shared by every page.
//
// Why a module store and not React state or context:
// - Pages each call useTheme(); before, each page kept its own copy, so a change in Settings
//   couldn't reach a page already mounted. One store, read through useSyncExternalStore, means
//   every subscriber re-renders together the moment a preference changes.
// - Some effects live outside React's tree: the root font size and data-* attributes on <html>.
//   apply() writes them directly, once per change.
//
// Where the values live: localStorage (instant on page load, no flash of the wrong theme) AND the
// member's account (follows them to other devices). AppearanceSync (components/settings) keeps
// the two in step; this module knows nothing about the network.

export type ThemeChoice = "system" | "light" | "dark"
export type TextSize = "default" | "large" | "larger"

// Mirrors AppearanceSettings on the backend.
export interface Appearance {
  theme: ThemeChoice
  textSize: TextSize
  reduceMotion: boolean
  highContrast: boolean
}

export const DEFAULT_APPEARANCE: Appearance = { theme: "system", textSize: "default", reduceMotion: false, highContrast: false }

// Root font size per choice. Every size and most spacing in the app is in rem, so scaling the root
// scales the whole layout evenly, like browser zoom, instead of growing text inside fixed boxes.
export const TEXT_SCALE: Record<TextSize, string> = { default: "100%", large: "112.5%", larger: "125%" }

const STORAGE_KEY = "verdix-appearance"
// The theme toggle's old key, from before this store. Read once so nobody loses their choice.
const LEGACY_THEME_KEY = "verdix-theme"

function isAppearance(v: unknown): v is Appearance {
  const a = v as Partial<Appearance> | null
  return (
    typeof a === "object" && a !== null &&
    (a.theme === "system" || a.theme === "light" || a.theme === "dark") &&
    (a.textSize === "default" || a.textSize === "large" || a.textSize === "larger") &&
    typeof a.reduceMotion === "boolean" && typeof a.highContrast === "boolean"
  )
}

function load(): Appearance {
  try {
    const parsed: unknown = JSON.parse(localStorage.getItem(STORAGE_KEY) ?? "null")
    if (isAppearance(parsed)) return parsed
    const legacy = localStorage.getItem(LEGACY_THEME_KEY)
    if (legacy === "light" || legacy === "dark") return { ...DEFAULT_APPEARANCE, theme: legacy }
  } catch {
    // Storage blocked or a corrupt entry: defaults.
  }
  return DEFAULT_APPEARANCE
}

let current: Appearance = typeof window === "undefined" ? DEFAULT_APPEARANCE : load()
const listeners = new Set<() => void>()

export function getAppearance(): Appearance {
  return current
}

export function subscribeAppearance(listener: () => void): () => void {
  listeners.add(listener)
  return () => listeners.delete(listener)
}

export function setAppearance(patch: Partial<Appearance>): void {
  const next = { ...current, ...patch }
  if (sameAppearance(next, current)) return
  // A new object each time: useSyncExternalStore compares snapshots by identity.
  current = next
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(next))
  } catch {
    // Not persisted on this device; still applied for this visit.
  }
  apply(next)
  listeners.forEach((l) => l())
}

export function sameAppearance(a: Appearance, b: Appearance): boolean {
  return a.theme === b.theme && a.textSize === b.textSize && a.reduceMotion === b.reduceMotion && a.highContrast === b.highContrast
}

// The document-level effects. Theme is not here: pages put data-theme on their own root (see
// index.css), and useTheme resolves "system" for them.
export function apply(a: Appearance): void {
  if (typeof document === "undefined") return
  const html = document.documentElement
  html.style.fontSize = TEXT_SCALE[a.textSize]
  html.toggleAttribute("data-reduce-motion", a.reduceMotion)
  html.toggleAttribute("data-high-contrast", a.highContrast)
}

// Applied at import, before React renders, so the first paint already has the right text size.
apply(current)

// --- The operating system's own settings, for the "system" theme and motion. ---

const darkQuery = typeof window === "undefined" ? null : window.matchMedia?.("(prefers-color-scheme: dark)")

export function systemPrefersDark(): boolean {
  return darkQuery?.matches ?? false
}

// Re-render subscribers when the OS switches between light and dark (many do at sunset).
export function subscribeSystemTheme(listener: () => void): () => void {
  darkQuery?.addEventListener("change", listener)
  return () => darkQuery?.removeEventListener("change", listener)
}
