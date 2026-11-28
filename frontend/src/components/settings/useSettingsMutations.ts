import { useMutation, useQueryClient } from "@tanstack/react-query"
import {
  changeEmail,
  changePassword,
  deleteAccount,
  updateAccount,
  updatePrivacy,
  type AccountInput,
  type PrivacySettings,
  type Settings,
} from "../../api/settingsApi"
import { parseApiError, type ApiError } from "../../api/apiError"
import { useAuth } from "../../context/AuthContext"
import { profileKeys, settingsKeys } from "../../lib/queryKeys"
import { setSavedCountry } from "../../lib/region"

// The settings writes. Each puts the server's answer straight into the settings cache (no refetch
// needed: the PUT returns the saved state), then refreshes the other pages that show the same data:
//   display name / bio  -> profiles, and film pages (names on review cards)
//   privacy             -> profiles and film pages
// Errors are parsed once here (mutation.error is an ApiError), so tabs can read fieldErrors.
export function useSettingsMutations() {
  const { username } = useAuth()
  const client = useQueryClient()
  const key = settingsKeys.detail(username ?? "")
  const store = (s: Settings) => client.setQueryData(key, s)
  const refreshPublic = () => {
    client.invalidateQueries({ queryKey: profileKeys.all })
    client.invalidateQueries({ queryKey: ["movie"] })
  }

  const account = useMutation<Settings, ApiError, AccountInput>({
    mutationFn: (input) => updateAccount(input).catch((e) => Promise.reject(parseApiError(e))),
    onSuccess: (s) => {
      store(s)
      setSavedCountry(s.country)
      refreshPublic()
    },
  })

  const email = useMutation<Settings, ApiError, { email: string; currentPassword: string }>({
    mutationFn: ({ email, currentPassword }) => changeEmail(email, currentPassword).catch((e) => Promise.reject(parseApiError(e))),
    onSuccess: store,
  })

  const password = useMutation<void, ApiError, { currentPassword: string; newPassword: string }>({
    mutationFn: ({ currentPassword, newPassword }) => changePassword(currentPassword, newPassword).catch((e) => Promise.reject(parseApiError(e))),
  })

  const privacy = useMutation<PrivacySettings, ApiError, PrivacySettings>({
    mutationFn: (p) => updatePrivacy(p).catch((e) => Promise.reject(parseApiError(e))),
    onSuccess: (saved) => {
      client.setQueryData<Settings>(key, (old) => (old ? { ...old, privacy: saved } : old))
      refreshPublic()
    },
  })

  const remove = useMutation<void, ApiError, string>({
    mutationFn: (pw) => deleteAccount(pw).catch((e) => Promise.reject(parseApiError(e))),
  })

  return { account, email, password, privacy, remove }
}
