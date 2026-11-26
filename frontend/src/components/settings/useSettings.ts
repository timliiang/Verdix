import { useQuery } from "@tanstack/react-query"
import { fetchSettings } from "../../api/settingsApi"
import { useAuth } from "../../context/AuthContext"
import { settingsKeys } from "../../lib/queryKeys"

// The signed-in member's settings. Shared by the Settings page and AppearanceSync, which both read
// the same cache entry, so opening Settings costs no second request.
export function useSettings() {
  const { username } = useAuth()
  return useQuery({
    queryKey: settingsKeys.detail(username ?? ""),
    queryFn: ({ signal }) => fetchSettings(signal),
    enabled: username !== null,
    staleTime: 5 * 60_000,
  })
}
