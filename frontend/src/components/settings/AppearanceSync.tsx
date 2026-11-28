import { useEffect, useRef, useSyncExternalStore, type ReactNode } from "react"
import { MotionConfig } from "motion/react"
import { useQueryClient } from "@tanstack/react-query"
import { DEFAULT_APPEARANCE, getAppearance, sameAppearance, setAppearance, subscribeAppearance, type Appearance } from "../../lib/appearance"
import { setSavedCountry } from "../../lib/region"
import { updateAppearance, type Settings } from "../../api/settingsApi"
import { useAuth } from "../../context/AuthContext"
import { settingsKeys } from "../../lib/queryKeys"
import { useSettings } from "./useSettings"

const SAVE_DELAY_MS = 600

// Keeps the device's appearance (lib/appearance.ts, localStorage) and the account's in step, and
// applies "reduce motion" to the Motion library. Mounted once, around the whole app.
//
// The flow:
//   1. Signing in loads the account's settings. The account wins, so the member's choices follow
//      them to a new device. One exception: an account that has never saved anything (all
//      defaults) adopts the device's choices instead, so the theme picked before signing up isn't
//      thrown away.
//   2. After that, any change on the device (Settings page or the nav's theme toggle) is saved to
//      the account, debounced: flicking through text sizes sends one request, not five.
//
// Nothing else in the app talks to the preferences endpoint: components just change the store.
export function AppearanceSync({ children }: { children: ReactNode }) {
  const { username } = useAuth()
  const settings = useSettings()
  const client = useQueryClient()
  const appearance = useSyncExternalStore(subscribeAppearance, getAppearance)
  // Which account the device has been reconciled with; changes are only saved after that.
  const syncedFor = useRef<string | null>(null)
  const lastSaved = useRef<Appearance | null>(null)

  // Step 1: reconcile once per signed-in account.
  useEffect(() => {
    if (!username) {
      syncedFor.current = null
      return
    }
    const data = settings.data
    if (!data || syncedFor.current === username) return
    syncedFor.current = username
    setSavedCountry(data.country)
    const local = getAppearance()
    if (sameAppearance(data.appearance, DEFAULT_APPEARANCE) && !sameAppearance(local, DEFAULT_APPEARANCE)) {
      lastSaved.current = data.appearance // so step 2 sees a difference and uploads the device's
    } else {
      lastSaved.current = data.appearance
      setAppearance(data.appearance)
    }
  }, [username, settings.data])

  // Step 2: save device changes to the account.
  useEffect(() => {
    if (!username || syncedFor.current !== username || !lastSaved.current) return
    if (sameAppearance(appearance, lastSaved.current)) return
    const timer = window.setTimeout(() => {
      const previous = lastSaved.current
      lastSaved.current = appearance
      updateAppearance(appearance)
        .then((saved) =>
          client.setQueryData<Settings>(settingsKeys.detail(username), (old) => (old ? { ...old, appearance: saved } : old)),
        )
        .catch(() => {
          // Kept on this device. Rolling lastSaved back means the next change still differs from
          // what the account holds, so it retries. Not worth interrupting anyone over.
          lastSaved.current = previous
        })
    }, SAVE_DELAY_MS)
    return () => window.clearTimeout(timer)
  }, [appearance, username, client])

  // "always" makes every Motion animation jump to its end state; "user" follows the OS setting.
  return <MotionConfig reducedMotion={appearance.reduceMotion ? "always" : "user"}>{children}</MotionConfig>
}
