import { useSyncExternalStore } from "react"
import { Monitor, Moon, Sun } from "lucide-react"
import { ChoiceGroup, SettingsSection, SwitchRow } from "./SettingsUI"
import { getAppearance, setAppearance, subscribeAppearance, subscribeSystemTheme, systemPrefersDark, TEXT_SCALE, type TextSize, type ThemeChoice } from "../../lib/appearance"

const osReducedMotion = typeof window !== "undefined" && window.matchMedia?.("(prefers-reduced-motion: reduce)").matches

// Appearance & accessibility. Every control applies the moment it changes (no Save button): these
// are previews of themselves, and waiting for a button to see a theme would be backwards. The
// controls only change the shared store; AppearanceSync saves it to the account in the background.
export function AppearanceTab() {
  const a = useSyncExternalStore(subscribeAppearance, getAppearance)
  const systemDark = useSyncExternalStore(subscribeSystemTheme, systemPrefersDark)

  return (
    <div className="flex flex-col gap-6">
      <SettingsSection title="Appearance" description="Changes apply right away and are saved to your account, so they follow you to every device you sign in on.">
        <ChoiceGroup<ThemeChoice>
          legend="Theme"
          description={`System matches your device, which is ${systemDark ? "dark" : "light"} right now.`}
          value={a.theme}
          onChange={(theme) => setAppearance({ theme })}
          options={[
            { value: "system", label: "System", preview: <ThemeSwatch icon="system" /> },
            { value: "light", label: "Light", preview: <ThemeSwatch icon="light" /> },
            { value: "dark", label: "Dark", preview: <ThemeSwatch icon="dark" /> },
          ]}
        />

        <ChoiceGroup<TextSize>
          legend="Text size"
          description="Scales text and spacing together, so layouts keep their shape."
          value={a.textSize}
          onChange={(textSize) => setAppearance({ textSize })}
          options={(["default", "large", "larger"] as const).map((size) => ({
            value: size,
            label: size === "default" ? "Default" : size === "large" ? "Large" : "Larger",
            // Each sample is drawn at its own size (relative to 16px), so the choice is visible
            // before it's made, whatever size is active now.
            preview: (
              <span aria-hidden="true" className="font-semibold leading-none text-ink" style={{ fontSize: `calc(1.25rem * ${parseFloat(TEXT_SCALE[size]) / parseFloat(TEXT_SCALE[a.textSize])})` }}>
                Aa
              </span>
            ),
          }))}
        />
      </SettingsSection>

      <SettingsSection title="Accessibility">
        <div className="flex flex-col gap-5">
          <SwitchRow
            label="Reduce motion"
            description={`Turns off sliding, fading and zooming effects across Verdix.${osReducedMotion ? " Your device already asks for less motion, so most are off anyway." : ""}`}
            checked={a.reduceMotion}
            onChange={(reduceMotion) => setAppearance({ reduceMotion })}
          />
          <div className="h-px bg-hairline-soft" aria-hidden="true" />
          <SwitchRow
            label="Higher contrast"
            description="Makes secondary text, borders and dividers darker in light mode and brighter in dark mode."
            checked={a.highContrast}
            onChange={(highContrast) => setAppearance({ highContrast })}
          />
        </div>
      </SettingsSection>
    </div>
  )
}

// A small picture of each theme: a real mini page in that palette (data-theme scopes the tokens),
// not an image, so it stays true if the palette changes.
function ThemeSwatch({ icon }: { icon: "system" | "light" | "dark" }) {
  const Icon = icon === "system" ? Monitor : icon === "light" ? Sun : Moon
  const pane = (theme: "light" | "dark", className = "") => (
    <span data-theme={theme} className={`flex flex-col gap-1.5 bg-canvas p-2.5 ${className}`}>
      <span className="h-1.5 w-2/3 rounded-full bg-ink/80" />
      <span className="h-1.5 w-1/2 rounded-full bg-slate/60" />
      <span className="mt-1 h-3 w-8 rounded-md bg-action" />
    </span>
  )
  return (
    <span aria-hidden="true" className="relative grid h-16 overflow-hidden rounded-lg border border-hairline-soft sm:h-20">
      {icon === "system" ? (
        <span className="grid grid-cols-2">
          {pane("light")}
          {pane("dark")}
        </span>
      ) : (
        pane(icon)
      )}
      {/* Only from sm: in a phone-width card the icon would cover the miniature button. */}
      <Icon className="absolute bottom-2 right-2 hidden size-4 text-slate sm:block" strokeWidth={1.75} />
    </span>
  )
}
