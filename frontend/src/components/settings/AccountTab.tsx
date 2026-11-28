import { useId, useState, type FormEvent } from "react"
import { Link } from "react-router-dom"
import { Loader2 } from "lucide-react"
import { Avatar } from "../profile/Avatar"
import { AvatarDialog } from "../profile/AvatarDialog"
import { TextField } from "../ui/TextField"
import { FormError } from "../ui/FormError"
import { buttonClass } from "../ui/buttonClass"
import { SelectField, SettingsSection } from "./SettingsUI"
import { useSettingsMutations } from "./useSettingsMutations"
import { countryOptions } from "../../lib/countries"
import { detectedRegion, regionName } from "../../lib/region"
import type { AccountInput, Settings } from "../../api/settingsApi"
import { toAccountInput, type Notify } from "./notify"

const BIO_MAX = 255
const NAME_MAX = 50

interface AccountTabProps {
  settings: Settings
  // The unsaved edits, held by the page so switching tabs doesn't lose them. null: nothing edited.
  draft: AccountInput | null
  setDraft: (draft: AccountInput | null) => void
  notify: Notify
}

export function AccountTab({ settings, draft, setDraft, notify }: AccountTabProps) {
  return (
    <div className="flex flex-col gap-6">
      <ProfileSection settings={settings} draft={draft} setDraft={setDraft} notify={notify} />
      <UsernameSection username={settings.username} />
      <EmailSection settings={settings} notify={notify} />
    </div>
  )
}

function ProfileSection({ settings, draft, setDraft, notify }: AccountTabProps) {
  const { account } = useSettingsMutations()
  const [editingPhoto, setEditingPhoto] = useState(false)
  const bioId = useId()
  const bioNoteId = useId()
  const saved = toAccountInput(settings)
  const values = draft ?? saved
  const dirty = draft !== null && (draft.displayName !== saved.displayName || draft.bio !== saved.bio || draft.country !== saved.country)
  const fieldErrors = account.error?.fieldErrors ?? {}
  const auto = regionName(detectedRegion())

  const edit = (patch: Partial<AccountInput>) => setDraft({ ...values, ...patch })

  const submit = (e: FormEvent) => {
    e.preventDefault()
    if (!dirty || account.isPending) return
    account.mutate(values, {
      onSuccess: () => {
        setDraft(null)
        notify({ tone: "success", title: "Profile saved" })
      },
    })
  }

  return (
    <SettingsSection title="Profile" description="How you appear to other members on your profile and next to your reviews.">
      <div className="flex flex-wrap items-center gap-5">
        <Avatar username={settings.username} imageUrl={settings.imageUrl} size="lg" />
        <div className="flex flex-col gap-1">
          <button type="button" onClick={() => setEditingPhoto(true)} className={buttonClass("ghost", "self-start")}>
            {settings.imageUrl ? "Change Photo" : "Add Photo"}
          </button>
          <p className="text-meta text-slate">JPEG, PNG or WebP. Cropped to a square.</p>
        </div>
      </div>

      <form onSubmit={submit} noValidate className="flex flex-col gap-5">
        <TextField
          label="Display name"
          name="displayName"
          autoComplete="nickname"
          maxLength={NAME_MAX}
          placeholder="e.g. Tim Liang…"
          value={values.displayName}
          onChange={(e) => edit({ displayName: e.target.value })}
          helper={`Shown instead of your username. Leave empty to show @${settings.username}.`}
          error={fieldErrors.displayName}
        />

        <div className="flex flex-col gap-2">
          <label htmlFor={bioId} className="text-link-sm text-ink">
            Bio
          </label>
          <textarea
            id={bioId}
            name="bio"
            rows={3}
            maxLength={BIO_MAX}
            autoComplete="off"
            placeholder="What do you watch? e.g. Mostly horror, some Ghibli…"
            value={values.bio}
            onChange={(e) => edit({ bio: e.target.value })}
            aria-describedby={bioNoteId}
            aria-invalid={fieldErrors.bio ? true : undefined}
            className="w-full resize-y rounded-xl border border-hairline-soft bg-canvas px-4 py-3 text-body text-ink placeholder:text-stone hover:border-ink/25 focus-visible:border-highlight focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-action/30"
          />
          <p id={bioNoteId} className="flex justify-between gap-4 text-meta text-slate">
            <span>{fieldErrors.bio ?? "Shown on your profile."}</span>
            <span className="tabular-nums">
              {values.bio.length}/{BIO_MAX}
            </span>
          </p>
        </div>

        <div className="grid gap-5 sm:grid-cols-2">
          <SelectField
            label="Country"
            name="country"
            autoComplete="country"
            value={values.country}
            onChange={(e) => edit({ country: e.target.value })}
            helper="Sets age ratings and where-to-watch on film pages."
          >
            <option value="">Automatic ({auto})</option>
            {countryOptions().map((c) => (
              <option key={c.code} value={c.code}>
                {c.name}
              </option>
            ))}
          </SelectField>
          {/* One language today. A disabled control that states the fact beats a menu of options
              that would do nothing. */}
          <SelectField label="Language" name="language" value="en" disabled helper="Verdix is available in English for now.">
            <option value="en">English</option>
          </SelectField>
        </div>

        <div aria-live="polite">{account.error && Object.keys(fieldErrors).length === 0 && <FormError message={account.error.message} />}</div>

        <div className="flex flex-wrap items-center gap-3">
          <button type="submit" disabled={!dirty || account.isPending} aria-busy={account.isPending} className={buttonClass("primary", "disabled:cursor-not-allowed")}>
            {account.isPending && <Loader2 className="size-4 animate-spin motion-reduce:animate-none" aria-hidden="true" />}
            {account.isPending ? "Saving…" : "Save Profile"}
          </button>
          {dirty && (
            <button type="button" onClick={() => { setDraft(null); account.reset() }} disabled={account.isPending} className={buttonClass("ghost")}>
              Discard Changes
            </button>
          )}
          {dirty && <span className="text-meta text-slate">Unsaved changes</span>}
        </div>
      </form>

      {editingPhoto && (
        <AvatarDialog
          username={settings.username}
          imageUrl={settings.imageUrl}
          onClose={() => setEditingPhoto(false)}
          onSaved={(title) => {
            setEditingPhoto(false)
            notify({ tone: "success", title })
          }}
        />
      )}
    </SettingsSection>
  )
}

function UsernameSection({ username }: { username: string }) {
  const href = `/u/${encodeURIComponent(username)}`
  return (
    <SettingsSection title="Username" description="Your username is your profile's address. It can't be changed, so links to your profile always work.">
      <div className="flex flex-wrap items-center justify-between gap-4">
        <div className="flex flex-col gap-1">
          <span translate="no" className="break-all text-body-tight font-semibold text-ink">
            @{username}
          </span>
          <span translate="no" className="break-all text-meta text-slate">
            {window.location.host}
            {href}
          </span>
        </div>
        <Link to={href} className={buttonClass("ghost")}>
          View Profile
        </Link>
      </div>
    </SettingsSection>
  )
}

function EmailSection({ settings, notify }: { settings: Settings; notify: Notify }) {
  const { email } = useSettingsMutations()
  const [newEmail, setNewEmail] = useState("")
  const [password, setPassword] = useState("")
  const fieldErrors = email.error?.fieldErrors ?? {}

  const submit = (e: FormEvent) => {
    e.preventDefault()
    if (email.isPending) return
    email.mutate(
      { email: newEmail.trim(), currentPassword: password },
      {
        onSuccess: () => {
          setNewEmail("")
          setPassword("")
          notify({ tone: "success", title: "Email updated" })
        },
      },
    )
  }

  return (
    <SettingsSection
      title="Email"
      description={
        <>
          Only you see this. It's currently <span className="font-semibold text-ink">{settings.email}</span>.
        </>
      }
    >
      <form onSubmit={submit} noValidate className="flex flex-col gap-5">
        <div className="grid gap-5 sm:grid-cols-2">
          <TextField
            label="New email"
            name="email"
            type="email"
            inputMode="email"
            autoComplete="email"
            spellCheck={false}
            placeholder="you@example.com…"
            value={newEmail}
            onChange={(e) => setNewEmail(e.target.value)}
            error={fieldErrors.email}
          />
          <TextField
            label="Current password"
            name="currentPassword"
            type="password"
            autoComplete="current-password"
            value={password}
            onChange={(e) => setPassword(e.target.value)}
            helper="Needed to change your email."
            error={fieldErrors.currentPassword}
          />
        </div>
        <div aria-live="polite">{email.error && Object.keys(fieldErrors).length === 0 && <FormError message={email.error.message} />}</div>
        <button type="submit" disabled={email.isPending} aria-busy={email.isPending} className={buttonClass("primary", "self-start disabled:cursor-wait")}>
          {email.isPending && <Loader2 className="size-4 animate-spin motion-reduce:animate-none" aria-hidden="true" />}
          {email.isPending ? "Updating…" : "Update Email"}
        </button>
      </form>
    </SettingsSection>
  )
}
