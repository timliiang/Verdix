import "@fontsource-variable/geist"
import { useEffect, type ReactNode } from "react"
import { HomeFooter, HomeNav } from "../home/HomeChrome"
import { useTheme } from "../home/useTheme"

// The frame every AI page shares, same as /reviews and /movies: themed root, ambient glow, nav,
// footer, a <main id="main"> for the skip link. Sets the tab title while mounted.
export function AiPageFrame({ documentTitle, children }: { documentTitle: string; children: ReactNode }) {
  const { theme, toggleTheme } = useTheme()

  useEffect(() => {
    document.title = `${documentTitle} | Verdix`
    return () => {
      document.title = "Verdix"
    }
  }, [documentTitle])

  return (
    <div data-theme={theme} className="flex min-h-[100dvh] flex-col font-display text-ink antialiased">
      <div aria-hidden="true" className="pointer-events-none fixed inset-0 -z-10 overflow-hidden">
        <div className="absolute -left-40 top-0 size-96 rounded-full bg-action/10 blur-[120px]" />
        <div className="absolute -right-40 top-1/2 size-96 rounded-full bg-action/5 blur-[140px]" />
      </div>
      <HomeNav theme={theme} onToggleTheme={toggleTheme} />
      <main id="main" className="mx-auto w-full max-w-page flex-1 px-4 pb-section pt-10 sm:px-6 sm:pt-12 lg:px-12">
        {children}
      </main>
      <HomeFooter />
    </div>
  )
}
