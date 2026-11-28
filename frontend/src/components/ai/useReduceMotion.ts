import { useSyncExternalStore } from "react"
import { useReducedMotion } from "motion/react"
import { getAppearance, subscribeAppearance } from "../../lib/appearance"

// True when motion should be cut: the OS asks for it, or the member turned on "Reduce motion" in
// Settings. Motion's own useReducedMotion only reads the OS. MotionConfig (AppearanceSync) already
// stops transform animations for the in-app setting, but the AI screens also make choices in code
// (skip the casting beat, start Wrapped paused), which need the combined answer.
export function useReduceMotion(): boolean {
  const os = useReducedMotion() ?? false
  const app = useSyncExternalStore(subscribeAppearance, () => getAppearance().reduceMotion)
  return os || app
}
