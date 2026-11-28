import { useEffect, useState } from "react"
import { Check, Share2 } from "lucide-react"
import { buttonClass, type ButtonVariant } from "../ui/buttonClass"

// Share a line of text with a link. The Web Share API opens the phone's own share sheet; desktop
// browsers that lack it (Firefox) get the text copied to the clipboard instead, with a "Copied"
// confirmation that is also announced. A cancelled share sheet is not an error.
export function ShareButton({ title, text, url, variant = "ghost", className }: { title: string; text: string; url?: string; variant?: ButtonVariant; className?: string }) {
  const [copied, setCopied] = useState(false)
  const [failed, setFailed] = useState(false)
  const link = url ?? window.location.href

  useEffect(() => {
    if (!copied) return
    const timer = window.setTimeout(() => setCopied(false), 2500)
    return () => window.clearTimeout(timer)
  }, [copied])

  const share = async () => {
    setFailed(false)
    const data = { title, text, url: link }
    if (typeof navigator.share === "function" && (!navigator.canShare || navigator.canShare(data))) {
      try {
        await navigator.share(data)
        return
      } catch (err) {
        if (err instanceof DOMException && err.name === "AbortError") return
        // Anything else (a permissions block): fall through to the clipboard.
      }
    }
    try {
      await navigator.clipboard.writeText(`${text}\n${link}`)
      setCopied(true)
    } catch {
      setFailed(true)
    }
  }

  return (
    <span className="inline-flex flex-col items-start gap-1">
      <button type="button" onClick={share} className={buttonClass(variant, className)}>
        {copied ? <Check className="size-4" aria-hidden="true" /> : <Share2 className="size-4" aria-hidden="true" />}
        {copied ? "Copied" : "Share"}
      </button>
      <span aria-live="polite" className="text-meta text-slate">
        {copied ? <span className="sr-only">Copied to clipboard</span> : failed ? "Couldn't copy here. Copy the link from your address bar instead." : null}
      </span>
    </span>
  )
}
