import { useId, type ReactNode } from "react"
import { ChevronDown, Repeat, Sparkles, UsersRound } from "lucide-react"
import { cn } from "../../lib/utils"
import { DatePicker } from "../ui/DatePicker"
import { TagPicker } from "./TagPicker"
import { ordinal, platforms } from "../../lib/reviewOptions"
import { MAX_TEXT, MAX_VIEWINGS, MAX_WITH, type WatchDraft } from "./watchDraft"

const fieldBox =
  "[&>option]:bg-canvas [&>option]:text-ink w-full rounded-xl border border-hairline-soft bg-canvas px-4 text-body text-ink outline-none transition-colors placeholder:text-stone focus:border-highlight focus:ring-2 focus:ring-action/30 disabled:cursor-not-allowed disabled:text-mute aria-invalid:border-2 aria-invalid:border-ink"

interface WatchDetailsFieldsProps {
  title: string
  draft: WatchDraft
  onChange: (patch: Partial<WatchDraft>) => void
  // First watch / Rewatch can be set: creating, or editing a review's only watch.
  viewingEditable: boolean
  // When it can't: which viewing this is, to say so.
  fixedViewing: number | null
  fromYear: number
  pending: boolean
  fieldErrors: Record<string, string>
}

export function WatchDetailsFields({ title, draft, onChange, viewingEditable, fixedViewing, fromYear, pending, fieldErrors }: WatchDetailsFieldsProps) {
  const textId = useId()
  const countId = useId()
  const platformId = useId()
  const withId = useId()
  const timesId = useId()
  const recommendId = useId()
  const viewingName = useId()

  return (
    <div className="flex flex-col gap-6">
      <div className="flex flex-col gap-2">
        <label htmlFor={textId} className="text-body text-ink">
          Your thoughts <span className="text-slate">(optional)</span>
        </label>
        <textarea
          id={textId}
          value={draft.reviewText}
          onChange={(e) => onChange({ reviewText: e.target.value })}
          maxLength={MAX_TEXT}
          rows={4}
          disabled={pending}
          placeholder={`What did you think of ${title}?`}
          aria-describedby={countId}
          aria-invalid={fieldErrors.reviewText ? true : undefined}
          className={cn(fieldBox, "resize-y py-3")}
        />
        <p id={countId} className="self-end text-meta tabular-nums text-slate">
          {draft.reviewText.length} / {MAX_TEXT}
        </p>
        <FieldError message={fieldErrors.reviewText} />
      </div>

      {viewingEditable ? (
        <fieldset className="flex flex-col gap-3">
          <legend className="mb-2 text-body text-ink">Have you seen it before?</legend>
          <div className="grid grid-cols-2 gap-1 rounded-xl border border-hairline-soft bg-canvas p-1">
            <Segment name={viewingName} checked={draft.firstWatch} onChange={() => onChange({ firstWatch: true })} disabled={pending} icon={<Sparkles className="size-4" aria-hidden="true" />}>
              First watch
            </Segment>
            <Segment name={viewingName} checked={!draft.firstWatch} onChange={() => onChange({ firstWatch: false })} disabled={pending} icon={<Repeat className="size-4" aria-hidden="true" />}>
              Rewatch
            </Segment>
          </div>
          {!draft.firstWatch && (
            <div className="flex items-center justify-between gap-4">
              <label htmlFor={timesId} className="text-meta text-graphite">
                Times you've seen it, counting this one
              </label>
              <input
                id={timesId}
                type="number"
                inputMode="numeric"
                min={2}
                max={MAX_VIEWINGS}
                value={draft.timesSeen}
                onChange={(e) => onChange({ timesSeen: Number(e.target.value) })}
                disabled={pending}
                aria-invalid={fieldErrors.viewingNumber ? true : undefined}
                className={cn(fieldBox, "h-11 w-24 text-center tabular-nums")}
              />
            </div>
          )}
          <FieldError message={fieldErrors.viewingNumber} />
        </fieldset>
      ) : (
        fixedViewing !== null && (
          <p className="inline-flex items-center gap-2 text-body text-graphite">
            <Repeat className="size-4 text-slate" aria-hidden="true" />
            {fixedViewing === 1 ? "Your first watch" : `Your ${ordinal(fixedViewing)} watch`}
          </p>
        )
      )}

      <DatePicker
        label="Date watched"
        value={draft.watchedDate}
        onChange={(watchedDate) => onChange({ watchedDate })}
        fromYear={fromYear}
        placeholder="When did you watch it?"
        disabled={pending}
        error={fieldErrors.watchedDate}
      />

      <div className="grid gap-6 sm:grid-cols-2">
        <div className="flex flex-col gap-2">
          <label htmlFor={platformId} className="text-body text-ink">
            Watched on <span className="text-slate">(optional)</span>
          </label>
          <SelectBox>
            <select
              id={platformId}
              value={draft.platform}
              onChange={(e) => onChange({ platform: e.target.value })}
              disabled={pending}
              aria-invalid={fieldErrors.platform ? true : undefined}
              className={cn(fieldBox, "h-12 cursor-pointer appearance-none pr-10", !draft.platform && "text-stone")}
            >
              <option value="">Pick a platform</option>
              {platforms.map((p) => (
                <option key={p.value} value={p.value}>
                  {p.label}
                </option>
              ))}
            </select>
          </SelectBox>
          <FieldError message={fieldErrors.platform} />
        </div>

        <div className="flex flex-col gap-2">
          <label htmlFor={withId} className="text-body text-ink">
            Watched with <span className="text-slate">(optional)</span>
          </label>
          <input
            id={withId}
            value={draft.watchedWith}
            onChange={(e) => onChange({ watchedWith: e.target.value })}
            maxLength={MAX_WITH}
            disabled={pending}
            placeholder="e.g. Sam and Priya…"
            spellCheck={false}
            autoComplete="off"
            aria-invalid={fieldErrors.watchedWith ? true : undefined}
            aria-describedby={`${withId}-hint`}
            className={cn(fieldBox, "h-12")}
          />
          <p id={`${withId}-hint`} className="text-meta text-slate">
            Only you see this.
          </p>
          <FieldError message={fieldErrors.watchedWith} />
        </div>
      </div>

      <TagPicker value={draft.tags} onChange={(tags) => onChange({ tags })} disabled={pending} error={fieldErrors.tags} />

      {/* Placeholder until following exists: the real control, disabled, saying what it will do.
          Nothing is sent to the API for it yet. */}
      <div className="flex flex-col gap-2">
        <label htmlFor={recommendId} className="text-body text-ink">
          Would recommend to <span className="text-slate">(optional)</span>
        </label>
        <SelectBox icon={<UsersRound className="size-4" aria-hidden="true" />}>
          <select id={recommendId} disabled aria-describedby={`${recommendId}-hint`} className={cn(fieldBox, "h-12 appearance-none pl-10 pr-10 text-stone")}>
            <option>No friends to pick yet</option>
          </select>
        </SelectBox>
        <p id={`${recommendId}-hint`} className="text-meta text-slate">
          Coming soon: once you follow people, pick friends to send this film to.
        </p>
      </div>
    </div>
  )
}

function Segment({ name, checked, onChange, disabled, icon, children }: { name: string; checked: boolean; onChange: () => void; disabled: boolean; icon: ReactNode; children: ReactNode }) {
  return (
    <label className={cn("relative", disabled ? "cursor-not-allowed" : "cursor-pointer")}>
      <input type="radio" name={name} checked={checked} onChange={onChange} disabled={disabled} className="peer sr-only" />
      <span
        className={cn(
          "flex h-10 items-center justify-center gap-2 rounded-lg text-link-sm transition-colors",
          "peer-focus-visible:outline-2 peer-focus-visible:outline-offset-2 peer-focus-visible:outline-highlight",
          checked ? "bg-hairline font-semibold text-ink shadow-sm ring-1 ring-hairline-soft" : "text-slate hover:bg-hairline/50 hover:text-ink",
        )}
      >
        {icon}
        {children}
      </span>
    </label>
  )
}

// A native <select> with its arrow redrawn: appearance-none drops the browser's (it ignores the
// theme), and the chevron sits over the box without catching clicks.
function SelectBox({ children, icon }: { children: ReactNode; icon?: ReactNode }) {
  return (
    <div className="relative">
      {icon && <span className="pointer-events-none absolute left-4 top-1/2 -translate-y-1/2 text-slate">{icon}</span>}
      {children}
      <ChevronDown className="pointer-events-none absolute right-4 top-1/2 size-4 -translate-y-1/2 text-slate" aria-hidden="true" />
    </div>
  )
}

function FieldError({ message }: { message?: string }) {
  return message ? <p className="text-meta font-semibold text-ink">{message}</p> : null
}
