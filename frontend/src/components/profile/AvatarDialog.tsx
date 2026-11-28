import { useEffect, useId, useRef, useState, type ChangeEvent } from "react"
import { ImagePlus, Loader2, Trash2 } from "lucide-react"
import { buttonClass } from "../ui/buttonClass"
import { FormError } from "../ui/FormError"
import { Avatar } from "./Avatar"
import { AvatarImageError, prepareAvatar } from "./prepareAvatar"
import { useProfileMutations } from "./useProfile"

// What the dialog is showing:
//   current   the photo they have now, with Choose Photo / Remove Photo
//   preview   the new photo, cropped as it will be saved, with Save Photo / Choose Another
//   remove    "remove your photo?" confirmation (a destructive action gets a second step)
type Step = { kind: "current" } | { kind: "preview"; blob: Blob; url: string } | { kind: "remove" }

interface AvatarDialogProps {
  username: string
  imageUrl: string | null
  onClose: () => void
  onSaved: (message: string) => void
}

// Changing the profile photo. Rendered only while open, so every opening starts fresh.
//
// Native <dialog> + showModal(), as ConfirmDialog and the review form: focus trap, Esc, inert page
// and focus return come from the browser. The file input is a real <input type="file">, hidden,
// opened by a button: the native picker (camera roll on phones) without its unstylable button.
// The preview is the exact crop that will be uploaded, so what you see is what others will see.
export function AvatarDialog({ username, imageUrl, onClose, onSaved }: AvatarDialogProps) {
  const ref = useRef<HTMLDialogElement>(null)
  const fileRef = useRef<HTMLInputElement>(null)
  const titleId = useId()
  const descId = useId()
  const [step, setStep] = useState<Step>({ kind: "current" })
  const [pickError, setPickError] = useState<string | null>(null)
  const [preparing, setPreparing] = useState(false)
  const { upload, remove, parseError } = useProfileMutations(username)
  const pending = upload.isPending || remove.isPending
  const mutationError = upload.error ?? remove.error
  const error = pickError ?? (mutationError ? parseError(mutationError).message : null)

  useEffect(() => {
    const dialog = ref.current
    if (dialog && !dialog.open) dialog.showModal()
  }, [])

  // Object URLs hold the image in memory until revoked; release the old one whenever it changes.
  const previewUrl = step.kind === "preview" ? step.url : null
  useEffect(() => {
    return () => {
      if (previewUrl) URL.revokeObjectURL(previewUrl)
    }
  }, [previewUrl])

  const choose = () => fileRef.current?.click()

  const onPick = async (e: ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0]
    // Reset so picking the same file again still fires change.
    e.target.value = ""
    if (!file) return
    setPickError(null)
    upload.reset()
    setPreparing(true)
    try {
      const blob = await prepareAvatar(file)
      setStep({ kind: "preview", blob, url: URL.createObjectURL(blob) })
    } catch (err) {
      setPickError(err instanceof AvatarImageError ? err.message : "That image couldn't be read. Try another.")
    } finally {
      setPreparing(false)
    }
  }

  const save = () => {
    if (step.kind !== "preview" || pending) return
    upload.mutate(step.blob, { onSuccess: () => onSaved("Profile photo updated") })
  }

  const confirmRemove = () => {
    if (pending) return
    remove.mutate(undefined, { onSuccess: () => onSaved("Profile photo removed") })
  }

  const title = step.kind === "remove" ? "Remove your photo?" : "Profile photo"
  const description =
    step.kind === "remove"
      ? "Your initials will show instead, on your profile and next to your reviews."
      : step.kind === "preview"
        ? "This is how your photo will look. Save it, or choose another."
        : "Shown on your profile and next to your reviews. JPEG, PNG or WebP."

  return (
    <dialog
      ref={ref}
      aria-labelledby={titleId}
      aria-describedby={descId}
      onCancel={(e) => {
        if (pending) e.preventDefault()
      }}
      onClose={onClose}
      className="m-auto w-[min(100%-2rem,26rem)] overscroll-contain rounded-2xl border border-hairline-soft bg-canvas p-0 text-ink shadow-2xl backdrop:bg-scrim/60 backdrop:backdrop-blur-sm"
    >
      <div className="flex flex-col items-center gap-6 p-6 text-center">
        <div className="flex flex-col gap-2">
          <h2 id={titleId} className="text-balance text-heading-sm font-bold text-ink">
            {title}
          </h2>
          <p id={descId} className="text-pretty text-body text-graphite">
            {description}
          </p>
        </div>

        {step.kind === "preview" ? (
          <img src={step.url} alt="Preview of your new profile photo" width={160} height={160} className="size-40 rounded-full object-cover ring-1 ring-inset ring-ink/10" />
        ) : (
          <Avatar username={username} imageUrl={imageUrl} size="xl" className="size-40 text-display-sm sm:size-40" />
        )}

        {/* hidden (display: none), not sr-only: showModal() focuses the dialog's first focusable
            element, and a visually hidden input is still focusable, so keyboard and screen-reader
            users would land on an invisible control. A display:none input can't take focus, and
            input.click() still opens the picker. The Choose Photo button is its visible stand-in. */}
        <input ref={fileRef} type="file" accept="image/*" onChange={onPick} hidden />

        {/* aria-live so a failed pick or upload is announced; FormError carries role="alert". */}
        <div aria-live="polite" className="w-full empty:hidden">
          {error && <FormError message={error} />}
        </div>

        <div className="flex w-full flex-col-reverse gap-3 sm:flex-row sm:justify-center">
          {step.kind === "current" && (
            <>
              <button type="button" onClick={onClose} className={buttonClass("ghost")}>
                Close
              </button>
              {imageUrl && (
                <button type="button" onClick={() => setStep({ kind: "remove" })} className={buttonClass("ghost")}>
                  <Trash2 className="size-4" aria-hidden="true" />
                  Remove Photo
                </button>
              )}
              <button type="button" onClick={choose} disabled={preparing} aria-busy={preparing} className={buttonClass("primary", "disabled:cursor-wait")}>
                {preparing ? <Loader2 className="size-4 animate-spin motion-reduce:animate-none" aria-hidden="true" /> : <ImagePlus className="size-4" aria-hidden="true" />}
                {preparing ? "Preparing…" : "Choose Photo"}
              </button>
            </>
          )}

          {step.kind === "preview" && (
            <>
              <button type="button" onClick={() => setStep({ kind: "current" })} disabled={pending} className={buttonClass("ghost")}>
                Cancel
              </button>
              <button type="button" onClick={choose} disabled={pending || preparing} className={buttonClass("ghost")}>
                Choose Another
              </button>
              <button type="button" onClick={save} disabled={pending} aria-busy={pending} className={buttonClass("primary", "disabled:cursor-wait disabled:opacity-80")}>
                {pending && <Loader2 className="size-4 animate-spin motion-reduce:animate-none" aria-hidden="true" />}
                {pending ? "Saving…" : upload.isError ? "Try Again" : "Save Photo"}
              </button>
            </>
          )}

          {step.kind === "remove" && (
            <>
              {/* autoFocus on the safe choice, so Enter doesn't remove. */}
              <button type="button" autoFocus onClick={() => setStep({ kind: "current" })} disabled={pending} className={buttonClass("ghost")}>
                Keep Photo
              </button>
              <button type="button" onClick={confirmRemove} disabled={pending} aria-busy={pending} className={buttonClass("primary", "disabled:cursor-wait disabled:opacity-80")}>
                {pending && <Loader2 className="size-4 animate-spin motion-reduce:animate-none" aria-hidden="true" />}
                {pending ? "Removing…" : remove.isError ? "Try Again" : "Remove Photo"}
              </button>
            </>
          )}
        </div>
      </div>
    </dialog>
  )
}
