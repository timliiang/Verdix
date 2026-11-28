import { useId, useState } from "react"
import { ChevronDown, Tags } from "lucide-react"
import { cn } from "../../lib/utils"
import { Chip } from "../catalog/FilterPanel"
import { MAX_TAGS, reviewTags, tagLabel } from "../../lib/reviewOptions"

// Tags as a dropdown: a trigger showing what's picked, opening a panel of checkbox chips.
//
// A disclosure (button + aria-expanded + a group of real checkboxes), not an ARIA listbox. A
// multi-select listbox needs its own keyboard model (arrow keys, space, shift-select) that screen
// readers announce inconsistently; checkboxes are native, Tab-able, and say "checked" by
// themselves. The panel opens inline below the trigger, like DatePicker, because this lives in a
// modal <dialog>: an inline panel can't be clipped and needs no positioning.
//
// At the limit, the unpicked chips are disabled rather than silently ignoring a tap, and the count
// says why.
export function TagPicker({ value, onChange, disabled, error }: { value: string[]; onChange: (tags: string[]) => void; disabled?: boolean; error?: string }) {
  const [open, setOpen] = useState(false)
  const labelId = useId()
  const panelId = useId()
  const groupName = useId()
  const full = value.length >= MAX_TAGS

  const toggle = (tag: string) => onChange(value.includes(tag) ? value.filter((t) => t !== tag) : [...value, tag])

  return (
    <div className="flex flex-col gap-2">
      <span id={labelId} className="text-body text-ink">
        Tags <span className="text-slate">(optional)</span>
      </span>
      <button
        type="button"
        onClick={() => setOpen((o) => !o)}
        disabled={disabled}
        aria-expanded={open}
        aria-controls={panelId}
        aria-labelledby={`${labelId} ${panelId}-value`}
        className={cn(
          "flex min-h-12 w-full cursor-pointer items-center gap-3 rounded-xl border border-hairline-soft bg-canvas px-4 py-2 text-left text-body transition-colors",
          "hover:border-highlight/60 focus-visible:border-highlight focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-action/30",
          "disabled:cursor-not-allowed disabled:text-mute",
          error && "border-2 border-ink",
        )}
      >
        <Tags className="size-4 shrink-0 text-slate" aria-hidden="true" />
        <span id={`${panelId}-value`} className={cn("flex-1", value.length ? "text-ink" : "text-stone")}>
          {value.length ? value.map(tagLabel).join(", ") : "Add a few words that sum it up"}
        </span>
        <ChevronDown className={cn("size-4 shrink-0 text-slate transition-transform", open && "rotate-180")} aria-hidden="true" />
      </button>

      {open && (
        <fieldset id={panelId} className="rounded-xl border border-hairline-soft bg-canvas p-3">
          <legend className="sr-only">Tags</legend>
          <p className="mb-3 text-meta tabular-nums text-slate" aria-live="polite">
            {value.length} of {MAX_TAGS} picked{full && ". Remove one to pick another."}
          </p>
          <div className="flex flex-wrap gap-2">
            {reviewTags.map((t) => {
              const checked = value.includes(t.value)
              return (
                <Chip key={t.value} type="checkbox" name={groupName} checked={checked} disabled={disabled || (full && !checked)} onChange={() => toggle(t.value)}>
                  {t.label}
                </Chip>
              )
            })}
          </div>
        </fieldset>
      )}
      {error && <p className="text-meta font-semibold text-ink">{error}</p>}
    </div>
  )
}
