import api from "./axios"
import type { Appearance } from "../lib/appearance"

// The /settings endpoints (backend SettingsController). All signed-in only, all about "me".

export interface PrivacySettings {
  profilePrivate: boolean
  hideFromFilmPages: boolean
}

// Mirrors SettingsResponse. email is here and only here: it's returned to its owner alone.
export interface Settings {
  username: string
  email: string
  displayName: string | null
  bio: string | null
  imageUrl: string | null
  // ISO code ("CA"), or null for "detect automatically".
  country: string | null
  memberSince: string
  appearance: Appearance
  privacy: PrivacySettings
}

export interface AccountInput {
  displayName: string
  bio: string
  // "" for automatic.
  country: string
}

export async function fetchSettings(signal?: AbortSignal): Promise<Settings> {
  const { data } = await api.get<Settings>("/api/users/me/settings", { signal })
  return data
}

export async function updateAccount(input: AccountInput): Promise<Settings> {
  const { data } = await api.put<Settings>("/api/users/me/account", input)
  return data
}

// 400 { currentPassword } for a wrong password, 400 { email } if another account has it.
export async function changeEmail(email: string, currentPassword: string): Promise<Settings> {
  const { data } = await api.put<Settings>("/api/users/me/email", { email, currentPassword })
  return data
}

export async function changePassword(currentPassword: string, newPassword: string): Promise<void> {
  await api.put("/api/users/me/password", { currentPassword, newPassword })
}

export async function updateAppearance(appearance: Appearance): Promise<Appearance> {
  const { data } = await api.put<Appearance>("/api/users/me/preferences", appearance)
  return data
}

export async function updatePrivacy(privacy: PrivacySettings): Promise<PrivacySettings> {
  const { data } = await api.put<PrivacySettings>("/api/users/me/privacy", privacy)
  return data
}

// The export as a Blob, so the page can hand it to the browser as a download. Fetched through
// Axios (not a plain <a href>) because the request needs the Authorization header.
export async function downloadMyData(): Promise<Blob> {
  const { data } = await api.get<Blob>("/api/users/me/export", { responseType: "blob" })
  return data
}

// DELETE with a body: Axios puts it under `data` for DELETE requests.
export async function deleteAccount(password: string): Promise<void> {
  await api.delete("/api/users/me", { data: { password } })
}
