import { useEffect, useId, useRef, type ReactNode } from "react"
import { X } from "lucide-react"
import { motion } from "motion/react"
import { useReduceMotion } from "../ai/useReduceMotion"
import { useMediaQuery } from "../catalog/useMediaQuery"

// A drawer: a side sheet from the right on desktop, a bottom sheet on phones (thumb-reachable,
// and the familiar shape there). Built on the native <dialog> like ConfirmDialog: showModal()
// makes the page behind inert, traps Tab inside, closes on Esc and puts focus back on the button
// that opened it, with no focus-trap library. A click on the backdrop closes it too.
//
// Mount it only while open (the caller renders it conditionally), so each opening starts fresh and
// the slide-in plays from the start.
export function Sheet({ title, description, onClose, children }: { title: ReactNode; description?: ReactNode; onClose: () => void; children: ReactNode }) {
  const ref = useRef<HTMLDialogElement>(null)
  const titleId = useId()
  const descriptionId = useId()
  const desktop = useMediaQuery("(min-width: 640px)")
  const reduce = useReduceMotion()

  // Focus is put back by hand: the parent unmounts the dialog on close, and a <dialog> removed from
  // the page (rather than closed while still in it) doesn't restore focus itself. No close() in the
  // cleanup either: under StrictMode's mount-unmount-mount it would fire "close" and shut the sheet
  // the moment it opened.
  useEffect(() => {
    const dialog = ref.current
    const opener = document.activeElement instanceof HTMLElement ? document.activeElement : null
    if (dialog && !dialog.open) dialog.showModal()
    return () => opener?.focus()
  }, [])

  return (
    <dialog
      ref={ref}
      aria-labelledby={titleId}
      aria-describedby={description ? descriptionId : undefined}
      onClose={onClose}
      // The dialog element itself is the backdrop area; clicks inside the panel land on children.
      onClick={(e) => e.target === e.currentTarget && ref.current?.close()}
      className="fixed inset-x-0 bottom-0 top-auto m-0 h-auto max-h-[88dvh] w-full max-w-none overflow-visible bg-transparent p-0 text-ink backdrop:bg-scrim/60 backdrop:backdrop-blur-sm sm:inset-y-0 sm:left-auto sm:right-0 sm:h-[100dvh] sm:max-h-none sm:w-[min(30rem,100vw)]"
    >
      <motion.div
        initial={reduce ? false : desktop ? { x: 48, opacity: 0 } : { y: 64, opacity: 0 }}
        animate={{ x: 0, y: 0, opacity: 1 }}
        transition={{ type: "spring", stiffness: 380, damping: 36 }}
        className="flex max-h-[88dvh] flex-col overflow-hidden rounded-t-3xl border border-b-0 border-hairline-soft bg-canvas shadow-2xl sm:h-full sm:max-h-none sm:rounded-none sm:rounded-l-3xl sm:border-b sm:border-r-0"
      >
        {/* Grab handle: a phone-sheet cue only, not a control. */}
        <div aria-hidden="true" className="mx-auto mt-3 h-1 w-10 rounded-full bg-hairline-soft sm:hidden" />
        <header className="flex items-start justify-between gap-4 px-5 pb-3 pt-4 sm:px-7 sm:pt-7">
          <div className="flex min-w-0 flex-col gap-1">
            <h2 id={titleId} className="text-balance text-heading-sm font-bold text-ink">
              {title}
            </h2>
            {description && (
              <p id={descriptionId} className="text-meta text-slate">
                {description}
              </p>
            )}
          </div>
          <button
            type="button"
            onClick={() => ref.current?.close()}
            aria-label="Close"
            className="grid size-10 shrink-0 cursor-pointer place-items-center rounded-full text-slate transition-colors hover:bg-hairline hover:text-ink focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-highlight"
          >
            <X className="size-5" aria-hidden="true" />
          </button>
        </header>
        <div className="min-h-0 flex-1 overflow-y-auto overscroll-contain px-5 pb-[max(1.5rem,env(safe-area-inset-bottom))] sm:px-7 sm:pb-8">{children}</div>
      </motion.div>
    </dialog>
  )
}
