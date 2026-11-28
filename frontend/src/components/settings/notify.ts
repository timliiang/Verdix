import type { ToastMessage } from "../ui/useToast"
import type { AccountInput, Settings } from "../../api/settingsApi"

// Non-component helpers shared by the settings tabs (kept out of the .tsx files so those export
// only components, which React Fast Refresh needs).

// How a tab reports an outcome: the page owns one Toast and passes its show() down.
export type Notify = (toast: Omit<ToastMessage, "id">) => void

// The General tab's form values from saved settings ("" where the server has null).
export function toAccountInput(s: Settings): AccountInput {
  return { displayName: s.displayName ?? "", bio: s.bio ?? "", country: s.country ?? "" }
}
