import { useEffect, useId, useRef, useState, type FormEvent } from "react"
import { useNavigate } from "react-router-dom"
import { Download, Loader2, Trash2 } from "lucide-react"
import { TextField } from "../ui/TextField"
import { FormError } from "../ui/FormError"
import { buttonClass } from "../ui/buttonClass"
import { SettingsSection, SwitchRow } from "./SettingsUI"
import { useSettingsMutations } from "./useSettingsMutations"
import { downloadMyData, type PrivacySettings, type Settings } from "../../api/settingsApi"
import { parseApiError } from "../../api/apiError"
import { useAuth } from "../../context/AuthContext"
import type { Notify } from "./notify"

export function PrivacyTab({ settings, notify }: { settings: Settings; notify: Notify }) {
  return (
    <div className="flex flex-col gap-6">
      <VisibilitySection settings={settings} notify={notify} />
      <DataSection notify={notify} />
      <DeleteSection username={settings.username} />
    </div>
  )
}

// The two privacy switches save as soon as they're flipped (pessimistically: the switch moves once
// the server agrees, with a spinner meanwhile), since each is a single yes/no.
function VisibilitySection({ settings, notify }: { settings: Settings; notify: Notify }) {
  const { privacy } = useSettingsMutations()
  // Which switch is saving, so only that one spins.
  const [saving, setSaving] = useState<keyof PrivacySettings | null>(null)

  const set = (key: keyof PrivacySettings, value: boolean) => {
    setSaving(key)
    privacy.mutate(
      { ...settings.privacy, [key]: value },
      {
        onSuccess: () => notify({ tone: "success", title: "Privacy setting saved" }),
        onError: (e) => notify({ tone: "error", title: "Setting not saved", body: e.message }),
        onSettled: () => setSaving(null),
      },
    )
  }

  return (
    <SettingsSection title="Visibility" description="Choose who sees what. Your scores always count toward each film's rating either way.">
      <div className="flex flex-col gap-5">
        <SwitchRow
          label="Private profile"
          description="Other members see only your name and photo on your profile. Your reviews, stats and favourite stay hidden. You always see your own."
          checked={settings.privacy.profilePrivate}
          pending={saving === "profilePrivate"}
          disabled={saving !== null && saving !== "profilePrivate"}
          onChange={(v) => set("profilePrivate", v)}
        />
        <div className="h-px bg-hairline-soft" aria-hidden="true" />
        <SwitchRow
          label="Hide my name on film pages"
          description="Your reviews still appear on film pages, signed “A Verdix member” with no photo or profile link."
          checked={settings.privacy.hideFromFilmPages}
          pending={saving === "hideFromFilmPages"}
          disabled={saving !== null && saving !== "hideFromFilmPages"}
          onChange={(v) => set("hideFromFilmPages", v)}
        />
      </div>
    </SettingsSection>
  )
}

function DataSection({ notify }: { notify: Notify }) {
  const [pending, setPending] = useState(false)

  // The export arrives as a Blob (it needed the auth header, so a plain link couldn't fetch it).
  // A temporary object URL on a temporary <a download> hands it to the browser's normal download.
  const download = async () => {
    setPending(true)
    try {
      const blob = await downloadMyData()
      const url = URL.createObjectURL(blob)
      const a = document.createElement("a")
      a.href = url
      a.download = `verdix-data-${new Date().toISOString().slice(0, 10)}.json`
      a.click()
      // Revoked on the next tick: the click has started the download by then.
      setTimeout(() => URL.revokeObjectURL(url), 0)
      notify({ tone: "success", title: "Your data is downloading" })
    } catch (e) {
      notify({ tone: "error", title: "Download failed", body: parseApiError(e).message })
    } finally {
      setPending(false)
    }
  }

  return (
    <SettingsSection title="Your data" description="Download a copy of everything Verdix stores about you: your account details, settings and every review, as a JSON file.">
      <button type="button" onClick={download} disabled={pending} aria-busy={pending} className={buttonClass("ghost", "self-start disabled:cursor-wait")}>
        {pending ? <Loader2 className="size-4 animate-spin motion-reduce:animate-none" aria-hidden="true" /> : <Download className="size-4" aria-hidden="true" />}
        {pending ? "Preparing…" : "Download My Data"}
      </button>
    </SettingsSection>
  )
}

function DeleteSection({ username }: { username: string }) {
  const [open, setOpen] = useState(false)
  return (
    <SettingsSection
      tone="danger"
      title="Delete account"
      description="Permanently deletes your account, your reviews and your photo. This can't be undone. Download your data first if you want a copy."
    >
      <button type="button" onClick={() => setOpen(true)} className={buttonClass("ghost", "self-start")}>
        <Trash2 className="size-4" aria-hidden="true" />
        Delete Account
      </button>
      {open && <DeleteDialog username={username} onClose={() => setOpen(false)} />}
    </SettingsSection>
  )
}

// Two deliberate steps for an irreversible action: type your username (so it can't be a misclick),
// and your password (so it's really you). The delete button stays disabled until the name matches.
function DeleteDialog({ username, onClose }: { username: string; onClose: () => void }) {
  const ref = useRef<HTMLDialogElement>(null)
  const titleId = useId()
  const descId = useId()
  const { remove } = useSettingsMutations()
  const { logout } = useAuth()
  const navigate = useNavigate()
  const [typed, setTyped] = useState("")
  const [password, setPassword] = useState("")
  const matches = typed.trim() === username
  const fieldErrors = remove.error?.fieldErrors ?? {}

  useEffect(() => {
    const dialog = ref.current
    if (dialog && !dialog.open) dialog.showModal()
  }, [])

  const submit = (e: FormEvent) => {
    e.preventDefault()
    if (!matches || remove.isPending) return
    remove.mutate(password, {
      onSuccess: () => {
        // The account is gone, so its token is meaningless: leave, then sign out locally. In that
        // order: signing out first re-renders this protected page with no session, and its guard
        // redirects to /login before the navigation to the home page can happen.
        navigate("/", { replace: true })
        logout()
      },
    })
  }

  return (
    <dialog
      ref={ref}
      aria-labelledby={titleId}
      aria-describedby={descId}
      onCancel={(e) => {
        if (remove.isPending) e.preventDefault()
      }}
      onClose={onClose}
      className="m-auto w-[min(100%-2rem,28rem)] overscroll-contain rounded-2xl border border-hairline-soft bg-canvas p-0 text-ink shadow-2xl backdrop:bg-scrim/60 backdrop:backdrop-blur-sm"
    >
      <form onSubmit={submit} noValidate className="flex flex-col gap-5 p-6">
        <div className="flex flex-col gap-2">
          <h2 id={titleId} className="text-balance text-heading-sm font-bold text-ink">
            Delete your account?
          </h2>
          <p id={descId} className="text-pretty text-body text-graphite">
            Your account, reviews and photo will be deleted for good. Films you reviewed stay on Verdix without your review.
          </p>
        </div>
        <TextField
          label={`Type ${username} to confirm`}
          name="confirmUsername"
          autoComplete="off"
          spellCheck={false}
          autoCapitalize="none"
          value={typed}
          onChange={(e) => setTyped(e.target.value)}
        />
        <TextField
          label="Password"
          name="password"
          type="password"
          autoComplete="current-password"
          value={password}
          onChange={(e) => setPassword(e.target.value)}
          error={fieldErrors.password}
        />
        <div aria-live="polite">{remove.error && !fieldErrors.password && <FormError message={remove.error.message} />}</div>
        <div className="flex flex-col-reverse gap-3 sm:flex-row sm:justify-end">
          {/* No autoFocus here: showModal() puts focus on the first field (type your username),
              which is the next step anyway, and Enter there can't delete anything while the
              Delete button stays disabled until the name matches. */}
          <button type="button" onClick={onClose} disabled={remove.isPending} className={buttonClass("ghost")}>
            Keep Account
          </button>
          <button type="submit" disabled={!matches || !password || remove.isPending} aria-busy={remove.isPending} className={buttonClass("primary", "disabled:cursor-not-allowed")}>
            {remove.isPending && <Loader2 className="size-4 animate-spin motion-reduce:animate-none" aria-hidden="true" />}
            {remove.isPending ? "Deleting…" : "Delete Account"}
          </button>
        </div>
      </form>
    </dialog>
  )
}
