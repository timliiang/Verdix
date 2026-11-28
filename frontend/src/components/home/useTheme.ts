import { useCallback, useSyncExternalStore } from "react"
import { getAppearance, setAppearance, subscribeAppearance, subscribeSystemTheme, systemPrefersDark } from "../../lib/appearance"

export type Theme = "light" | "dark"

// The resolved theme for a page's data-theme, and the nav's quick toggle.
//
// Built on the shared appearance store (lib/appearance.ts), so the toggle in the nav and the
// Settings page are the same switch: flip one and every mounted page follows. "system" follows the
// OS live, including a change while the page is open.
//
// useSyncExternalStore is React's way to read a value that lives outside React: it re-renders when
// the store says so and never shows a torn mix of old and new values mid-render.
export function useTheme() {
  const choice = useSyncExternalStore(subscribeAppearance, () => getAppearance().theme)
  const systemDark = useSyncExternalStore(subscribeSystemTheme, systemPrefersDark)
  const theme: Theme = choice === "system" ? (systemDark ? "dark" : "light") : choice

  // The toggle picks the explicit opposite of what's showing. From "system" that means leaving
  // system mode, which is what a person pressing "switch to dark" expects.
  const toggleTheme = useCallback(() => {
    setAppearance({ theme: theme === "light" ? "dark" : "light" })
  }, [theme])

  return { theme, toggleTheme }
}
