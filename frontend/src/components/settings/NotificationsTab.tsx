import { ComingSoon, SettingsSection, SwitchRow } from "./SettingsUI"

// Placeholders until notifications exist. The switches are real controls in their disabled state:
// they show what will be configurable without pretending to save anything. All shown off: a
// switch drawn "on" would claim something is being sent when nothing is. When sending ships,
// they get a backend field each and lose disabled; the layout stays.
const channels = [
  { label: "Push alerts", description: "Alerts on this device when someone replies to or comments on your reviews." },
  { label: "Email updates", description: "A message to your inbox for replies and comments you missed." },
  { label: "In-app messages", description: "Notices in the bell menu at the top of every page." },
  { label: "Promotional alerts", description: "Occasional news about new Verdix features and film events." },
]

export function NotificationsTab() {
  return (
    <SettingsSection title="Notifications" badge={<ComingSoon />} description="Verdix doesn't send notifications yet. These are the choices you'll have once it does.">
      <div className="flex flex-col gap-5">
        {channels.map((c, i) => (
          <div key={c.label} className="flex flex-col gap-5">
            {i > 0 && <div className="h-px bg-hairline-soft" aria-hidden="true" />}
            <SwitchRow label={c.label} description={c.description} checked={false} onChange={() => {}} disabled />
          </div>
        ))}
      </div>
    </SettingsSection>
  )
}
