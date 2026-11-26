import { useState, type FormEvent } from "react"
import { Loader2 } from "lucide-react"
import { TextField } from "../ui/TextField"
import { FormError } from "../ui/FormError"
import { buttonClass } from "../ui/buttonClass"
import { SettingsSection } from "./SettingsUI"
import { useSettingsMutations } from "./useSettingsMutations"
import type { Notify } from "./notify"

// Mirrors PasswordChangeRequest: 6 to 72 characters (72 is BCrypt's limit; see the backend DTO).
const MIN = 6
const MAX = 72

export function SecurityTab({ username, notify }: { username: string; notify: Notify }) {
  const { password } = useSettingsMutations()
  const [current, setCurrent] = useState("")
  const [next, setNext] = useState("")
  const [confirm, setConfirm] = useState("")
  const [show, setShow] = useState(false)
  // Checks that need no server: shown only after a submit attempt, so nobody is scolded mid-typing.
  const [tried, setTried] = useState(false)

  const localErrors: Record<string, string> = {}
  if (!current) localErrors.currentPassword = "Enter your current password."
  if (next.length < MIN || next.length > MAX) localErrors.newPassword = `Use ${MIN} to ${MAX} characters.`
  if (confirm !== next) localErrors.confirm = "The two new passwords don't match."
  const server = password.error?.fieldErrors ?? {}
  const errors = { ...(tried ? localErrors : {}), ...server }

  const submit = (e: FormEvent) => {
    e.preventDefault()
    setTried(true)
    if (password.isPending) return
    if (Object.keys(localErrors).length > 0) {
      // Guideline: focus the first field with a problem, so keyboard and screen-reader users land
      // on it instead of hunting.
      const first = ["currentPassword", "newPassword", "confirm"].find((f) => localErrors[f])
      document.querySelector<HTMLInputElement>(`#settings-${first}`)?.focus()
      return
    }
    password.mutate(
      { currentPassword: current, newPassword: next },
      {
        onSuccess: () => {
          setCurrent("")
          setNext("")
          setConfirm("")
          setTried(false)
          notify({ tone: "success", title: "Password changed", body: "Use your new password next time you sign in." })
        },
        // The server's field errors get the same focus treatment as the local ones.
        onError: (e) => {
          const first = ["currentPassword", "newPassword"].find((f) => e.fieldErrors[f])
          if (first) document.querySelector<HTMLInputElement>(`#settings-${first}`)?.focus()
        },
      },
    )
  }

  return (
    <div className="flex flex-col gap-6">
      <SettingsSection title="Change password" description="You'll stay signed in on this device. Use your new password the next time you sign in.">
        <form onSubmit={submit} noValidate className="flex max-w-md flex-col gap-5">
          {/* A hidden username field lets password managers file the new password under the right
              account (they look for one next to new-password fields). */}
          <input type="text" name="username" autoComplete="username" value={username} readOnly hidden />
          <TextField
            id="settings-currentPassword"
            label="Current password"
            name="currentPassword"
            type={show ? "text" : "password"}
            autoComplete="current-password"
            value={current}
            onChange={(e) => setCurrent(e.target.value)}
            error={errors.currentPassword}
          />
          <TextField
            id="settings-newPassword"
            label="New password"
            name="newPassword"
            type={show ? "text" : "password"}
            autoComplete="new-password"
            maxLength={MAX}
            value={next}
            onChange={(e) => setNext(e.target.value)}
            helper={`${MIN} to ${MAX} characters. A few unrelated words make a strong one.`}
            error={errors.newPassword}
          />
          <TextField
            id="settings-confirm"
            label="Confirm new password"
            name="confirmPassword"
            type={show ? "text" : "password"}
            autoComplete="new-password"
            maxLength={MAX}
            value={confirm}
            onChange={(e) => setConfirm(e.target.value)}
            error={errors.confirm}
          />
          <label className="flex cursor-pointer items-center gap-2.5 self-start text-meta text-graphite">
            <input type="checkbox" checked={show} onChange={(e) => setShow(e.target.checked)} className="size-4 accent-[var(--color-action)]" />
            Show passwords
          </label>
          <div aria-live="polite">{password.error && Object.keys(server).length === 0 && <FormError message={password.error.message} />}</div>
          <button type="submit" disabled={password.isPending} aria-busy={password.isPending} className={buttonClass("primary", "self-start disabled:cursor-wait")}>
            {password.isPending && <Loader2 className="size-4 animate-spin motion-reduce:animate-none" aria-hidden="true" />}
            {password.isPending ? "Changing…" : "Change Password"}
          </button>
        </form>
      </SettingsSection>
    </div>
  )
}
