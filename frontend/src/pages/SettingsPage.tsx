import "@fontsource-variable/geist"
import { useEffect, useRef, useState } from "react"
import { Link, Navigate, useParams } from "react-router-dom"
import { Bell, Loader2, Palette, RotateCw, Shield, ShieldCheck, UserRound } from "lucide-react"
import { HomeFooter, HomeNav } from "../components/home/HomeChrome"
import { useTheme } from "../components/home/useTheme"
import { buttonClass } from "../components/ui/buttonClass"
import { Toast } from "../components/ui/Toast"
import { useToast } from "../components/ui/useToast"
import { AccountTab } from "../components/settings/AccountTab"
import { AppearanceTab } from "../components/settings/AppearanceTab"
import { NotificationsTab } from "../components/settings/NotificationsTab"
import { PrivacyTab } from "../components/settings/PrivacyTab"
import { SecurityTab } from "../components/settings/SecurityTab"
import { useSettings } from "../components/settings/useSettings"
import { toAccountInput } from "../components/settings/notify"
import { parseApiError } from "../api/apiError"
import type { AccountInput } from "../api/settingsApi"
import { cn } from "../lib/utils"

const tabs = [
  { slug: "account", label: "General", icon: UserRound },
  { slug: "appearance", label: "Appearance & accessibility", icon: Palette },
  { slug: "security", label: "Security", icon: Shield },
  { slug: "notifications", label: "Notifications", icon: Bell },
  { slug: "privacy", label: "Privacy & data", icon: ShieldCheck },
] as const

type TabSlug = (typeof tabs)[number]["slug"]

function isTab(value: string | undefined): value is TabSlug {
  return tabs.some((t) => t.slug === value)
}

// /settings/:tab, signed-in only (ProtectedRoute in App.tsx; every endpoint needs a token too).
//
// Each section is its own URL (/settings/security) rather than in-page tab state: a link or the
// account menu can open the right one, refresh keeps it, Back goes to the previous section. That
// also makes the section list navigation, not an ARIA tablist: plain links with aria-current="page",
// which is exactly how screen readers expect "where am I in these pages" to be marked.
export default function SettingsPage() {
  const { tab } = useParams()
  const { theme, toggleTheme } = useTheme()
  const settings = useSettings()
  const { toast, show, dismiss } = useToast()
  // General's unsaved edits live here, above the tabs, so visiting another section and coming back
  // keeps them.
  const [accountDraft, setAccountDraft] = useState<AccountInput | null>(null)
  const current = tabs.find((t) => t.slug === tab)
  const activeLinkRef = useRef<HTMLAnchorElement>(null)

  // On phones the sections are a sideways-scrolling row; bring the current one into view so
  // /settings/privacy doesn't open with its own pill off-screen. block "nearest" leaves the page's
  // vertical scroll alone, so this never jumps the page; inline "center" keeps the pill clear of
  // the screen edge (a scroll container's end padding isn't honoured when scrolling into view).
  useEffect(() => {
    activeLinkRef.current?.scrollIntoView({ block: "nearest", inline: "center" })
  }, [tab])

  const dirty =
    accountDraft !== null &&
    settings.data !== undefined &&
    JSON.stringify(accountDraft) !== JSON.stringify(toAccountInput(settings.data))

  // Leaving the site (closing the tab, reloading) with unsaved General edits asks first. The
  // browser shows its own wording; returning a message is no longer honoured anywhere.
  useEffect(() => {
    if (!dirty) return
    const warn = (e: BeforeUnloadEvent) => e.preventDefault()
    window.addEventListener("beforeunload", warn)
    return () => window.removeEventListener("beforeunload", warn)
  }, [dirty])

  useEffect(() => {
    document.title = current ? `${current.label} | Settings | Verdix` : "Settings | Verdix"
    return () => {
      document.title = "Verdix"
    }
  }, [current])

  if (!isTab(tab)) return <Navigate to="/settings/account" replace />

  return (
    <div data-theme={theme} className="flex min-h-[100dvh] flex-col font-display text-ink antialiased">
      <div aria-hidden="true" className="pointer-events-none fixed inset-0 -z-10 overflow-hidden">
        <div className="absolute -left-40 top-0 size-96 rounded-full bg-action/10 blur-[120px]" />
      </div>

      <HomeNav theme={theme} onToggleTheme={toggleTheme} />

      <main id="main" className="mx-auto w-full max-w-page flex-1 px-4 pb-section pt-10 sm:px-6 sm:pt-12 lg:px-12">
        <h1 className="text-balance text-display-sm font-bold text-ink sm:text-display">Settings</h1>

        <div className="mt-8 grid gap-8 lg:grid-cols-[15rem_minmax(0,1fr)] lg:gap-12">
          {/* Below lg the sections become a horizontally scrolling row of pills: all five stay one
              swipe away without pushing the content down the page. */}
          <nav aria-label="Settings sections" className="-mx-4 overflow-x-auto px-4 no-scrollbar sm:-mx-6 sm:px-6 lg:mx-0 lg:overflow-visible lg:px-0">
            <ul className="flex gap-2 lg:sticky lg:top-24 lg:flex-col lg:gap-1">
              {tabs.map(({ slug, label, icon: Icon }) => {
                const active = slug === tab
                return (
                  <li key={slug} className="shrink-0">
                    <Link
                      ref={active ? activeLinkRef : undefined}
                      to={`/settings/${slug}`}
                      aria-current={active ? "page" : undefined}
                      className={cn(
                        "flex items-center gap-2.5 whitespace-nowrap rounded-full border px-4 py-2 text-link-sm transition-colors lg:rounded-lg lg:border-transparent lg:px-3 lg:py-2.5",
                        "focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-highlight",
                        active
                          ? "border-action/60 bg-action/15 text-highlight lg:bg-surface-cool lg:text-ink"
                          : "border-hairline-soft text-slate hover:bg-surface-cool hover:text-ink",
                      )}
                    >
                      <Icon className="size-4 shrink-0" strokeWidth={1.75} aria-hidden="true" />
                      {label}
                      {slug === "account" && dirty && (
                        <span className="size-2 rounded-full bg-action" aria-label="(unsaved changes)" role="img" />
                      )}
                    </Link>
                  </li>
                )
              })}
            </ul>
          </nav>

          <div className="min-w-0">
            {/* Appearance works from the device's store, so it needs no server data to render. */}
            {tab === "appearance" ? (
              <AppearanceTab />
            ) : tab === "notifications" ? (
              <NotificationsTab />
            ) : settings.isPending ? (
              <SettingsSkeleton />
            ) : settings.isError ? (
              <div className="flex flex-col items-start gap-4 rounded-2xl border border-dashed border-hairline-soft p-6">
                <p className="text-body text-graphite">
                  {parseApiError(settings.error, { server: "Your settings couldn't be loaded. Try again in a moment." }).message}
                </p>
                <button type="button" onClick={() => settings.refetch()} disabled={settings.isFetching} className={buttonClass("primary", "disabled:cursor-wait")}>
                  {settings.isFetching ? <Loader2 className="size-4 animate-spin motion-reduce:animate-none" aria-hidden="true" /> : <RotateCw className="size-4" aria-hidden="true" />}
                  {settings.isFetching ? "Retrying…" : "Try Again"}
                </button>
              </div>
            ) : tab === "account" ? (
              <AccountTab settings={settings.data} draft={accountDraft} setDraft={setAccountDraft} notify={show} />
            ) : tab === "security" ? (
              <SecurityTab username={settings.data.username} notify={show} />
            ) : (
              <PrivacyTab settings={settings.data} notify={show} />
            )}
          </div>
        </div>
      </main>

      <HomeFooter />
      <Toast toast={toast} onDismiss={dismiss} />
    </div>
  )
}

function SettingsSkeleton() {
  return (
    <div aria-busy="true" aria-label="Loading settings" className="flex flex-col gap-6">
      {[0, 1].map((i) => (
        <div key={i} className="flex flex-col gap-4 rounded-2xl border border-hairline-soft bg-hairline p-6">
          <div className="h-5 w-40 animate-pulse rounded bg-surface-cool motion-reduce:animate-none" />
          <div className="h-3 w-2/3 rounded bg-surface-cool" />
          <div className="mt-2 h-12 w-full rounded-xl bg-surface-cool" />
          <div className="h-12 w-full rounded-xl bg-surface-cool" />
        </div>
      ))}
    </div>
  )
}
