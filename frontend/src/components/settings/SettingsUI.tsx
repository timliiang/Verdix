import { useId, type ReactNode, type SelectHTMLAttributes } from "react"
import { ChevronDown, Loader2 } from "lucide-react"
import { cn } from "../../lib/utils"

// Building blocks shared by the settings tabs, so every tab has the same rhythm: a card per topic,
// a title and one plain sentence of why, then the controls.

export function SettingsSection({ title, description, badge, children, tone = "default" }: {
  title: string
  description?: ReactNode
  badge?: ReactNode
  children: ReactNode
  // "danger" for irreversible actions: a heavier edge, same palette (the system has no red).
  tone?: "default" | "danger"
}) {
  const titleId = useId()
  return (
    <section
      aria-labelledby={titleId}
      className={cn(
        "flex flex-col gap-6 rounded-2xl border bg-hairline p-5 sm:p-6",
        tone === "danger" ? "border-ink/40" : "border-hairline-soft",
      )}
    >
      <header className="flex flex-col gap-1.5">
        <div className="flex flex-wrap items-center gap-2">
          <h2 id={titleId} className="text-subtitle font-semibold text-ink">
            {title}
          </h2>
          {badge}
        </div>
        {description && <p className="max-w-[62ch] text-pretty text-meta text-slate">{description}</p>}
      </header>
      {children}
    </section>
  )
}

export function ComingSoon() {
  return <span className="rounded-full border border-hairline-soft px-2 py-0.5 text-micro-caps uppercase tracking-wide text-slate">Coming soon</span>
}

// An on/off setting. A <button role="switch">: announced as "Private profile, switch, on", toggled
// with Space or Enter, and the whole row (label and description included) is the hit target.
// pending shows a spinner in the thumb while a save is in flight; the switch reflects the saved
// state, so it never claims "on" before the server agreed.
export function SwitchRow({ label, description, checked, onChange, disabled = false, pending = false }: {
  label: string
  description?: string
  checked: boolean
  onChange: (next: boolean) => void
  disabled?: boolean
  pending?: boolean
}) {
  const labelId = useId()
  const descId = useId()
  return (
    <button
      type="button"
      role="switch"
      aria-checked={checked}
      aria-labelledby={labelId}
      aria-describedby={description ? descId : undefined}
      aria-busy={pending || undefined}
      disabled={disabled || pending}
      onClick={() => onChange(!checked)}
      className={cn(
        "group flex w-full items-start justify-between gap-6 rounded-xl px-1 py-1 text-left",
        "focus-visible:outline-2 focus-visible:outline-offset-4 focus-visible:outline-highlight",
        disabled ? "cursor-not-allowed" : "cursor-pointer",
        pending && "cursor-wait",
      )}
    >
      <span className="flex min-w-0 flex-col gap-1">
        <span id={labelId} className={cn("text-body-tight font-semibold", disabled ? "text-slate" : "text-ink")}>
          {label}
        </span>
        {description && (
          <span id={descId} className="text-pretty text-meta text-slate">
            {description}
          </span>
        )}
      </span>
      {/* The track. On = the action colour with the thumb right; off = a neutral track. The thumb's
          position, not just the colour, carries the state. */}
      <span
        aria-hidden="true"
        className={cn(
          "relative mt-0.5 inline-flex h-7 w-12 shrink-0 items-center rounded-full border transition-colors",
          checked ? "border-action bg-action" : "border-hairline-soft bg-surface-cool",
          !disabled && !checked && "group-hover:border-ink/30",
          disabled && "opacity-50",
        )}
      >
        <span
          className={cn(
            "grid size-5 place-items-center rounded-full shadow-sm transition-transform duration-200",
            // Off: a mid-tone thumb, visible on the neutral track in both themes (a canvas-coloured
            // thumb all but vanished on the dark track).
            checked ? "translate-x-6 bg-on-action" : "translate-x-1 bg-slate",
          )}
        >
          {pending && <Loader2 className={cn("size-3 animate-spin motion-reduce:animate-none", checked ? "text-action" : "text-slate")} />}
        </span>
      </span>
    </button>
  )
}

// A single-choice group drawn as cards: real radio inputs (arrow keys move, "radio, 1 of 3"), each
// label the full card. Used where seeing every option at once helps the choice (theme, text size).
export function ChoiceGroup<T extends string>({ legend, description, value, options, onChange }: {
  legend: string
  description?: string
  value: T
  options: { value: T; label: string; hint?: string; preview?: ReactNode }[]
  onChange: (value: T) => void
}) {
  const name = useId()
  return (
    // Spacing by margins, not the fieldset's gap: a <legend> is laid out specially by the browser
    // and isn't a normal flex child, so a gap never separated it from the cards.
    <fieldset>
      <legend className="mb-1.5 text-body-tight font-semibold text-ink">{legend}</legend>
      {description && <p className="text-meta text-slate">{description}</p>}
      {/* Three across at every width: each card is short, and stacking them made the phone layout
          a long column for what is one small choice. */}
      <div className="mt-3 grid grid-cols-3 gap-2 sm:gap-3">
        {options.map((o) => (
          <label
            key={o.value}
            className={cn(
              "relative flex min-w-0 cursor-pointer flex-col gap-2 rounded-xl border p-2.5 transition-colors sm:p-4",
              "has-focus-visible:outline-2 has-focus-visible:outline-offset-2 has-focus-visible:outline-highlight",
              // Chosen: a doubled edge (border + inset ring), so the state reads by thickness and not
              // only by colour. Phones rely on this alone; from sm the radio ring adds a second cue.
              value === o.value ? "border-highlight bg-action/10 ring-1 ring-inset ring-highlight" : "border-hairline-soft hover:border-ink/25",
            )}
          >
            <input type="radio" name={name} value={o.value} checked={value === o.value} onChange={() => onChange(o.value)} className="sr-only" />
            {o.preview}
            <span className="flex items-center justify-between gap-2">
              <span className="min-w-0 break-words text-link-sm text-ink">{o.label}</span>
              {/* A filled ring for the chosen card, so the choice isn't shown by colour alone. */}
              <span
                aria-hidden="true"
                className={cn("hidden size-4 shrink-0 place-items-center rounded-full border sm:grid", value === o.value ? "border-highlight" : "border-hairline-soft")}
              >
                {value === o.value && <span className="size-2 rounded-full bg-highlight" />}
              </span>
            </span>
            {o.hint && <span className="text-meta text-slate">{o.hint}</span>}
          </label>
        ))}
      </div>
    </fieldset>
  )
}

// A labelled native <select>, matching TextField's themed field. Native on purpose: the phone's
// own picker, typeahead by first letter, and full keyboard support for long lists like countries.
export function SelectField({ label, helper, className, id, children, ...props }: SelectHTMLAttributes<HTMLSelectElement> & { label: string; helper?: string }) {
  const autoId = useId()
  const fieldId = id ?? autoId
  const noteId = `${fieldId}-note`
  return (
    <div className={cn("flex flex-col gap-2", className)}>
      <label htmlFor={fieldId} className="text-link-sm text-ink">
        {label}
      </label>
      <span className="relative">
        <select
          id={fieldId}
          aria-describedby={helper ? noteId : undefined}
          // Options get explicit colours: Windows paints them with system colours otherwise.
          className={cn(
            "h-12 w-full cursor-pointer appearance-none rounded-xl border border-hairline-soft bg-canvas pl-4 pr-10 text-body text-ink",
            "hover:border-ink/25 focus-visible:border-highlight focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-action/30",
            "disabled:cursor-not-allowed disabled:border-dashed disabled:bg-surface-cool disabled:text-slate [&_option]:bg-canvas [&_option]:text-ink",
          )}
          {...props}
        >
          {children}
        </select>
        <ChevronDown className="pointer-events-none absolute right-3.5 top-1/2 size-4 -translate-y-1/2 text-slate" aria-hidden="true" />
      </span>
      {helper && (
        <p id={noteId} className="text-meta text-slate">
          {helper}
        </p>
      )}
    </div>
  )
}
