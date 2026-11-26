// The viewer's country, for age ratings and where-to-watch. Taken from the browser's language
// settings, not their IP: no lookup service, no location permission, and a traveller still sees
// their home services. "en-CA" gives CA directly; a bare "fr" is completed by Intl.Locale's
// maximize() to its likeliest country (fr-Latn-FR). Falls back to the US, as the backend does.
//
// A country chosen in Settings wins over the guess. It is cached on the device (like the theme) so
// the first render of a film page already uses it; AppearanceSync refreshes it from the account.
const COUNTRY_KEY = "verdix-country"

export function savedCountry(): string | null {
  try {
    const c = localStorage.getItem(COUNTRY_KEY)
    return c && /^[A-Z]{2}$/.test(c) ? c : null
  } catch {
    return null
  }
}

export function setSavedCountry(code: string | null): void {
  try {
    if (code) localStorage.setItem(COUNTRY_KEY, code)
    else localStorage.removeItem(COUNTRY_KEY)
  } catch {
    // Not cached; the account still has it.
  }
}

export function viewerRegion(): string {
  const saved = savedCountry()
  if (saved) return saved
  return detectedRegion()
}

// The guess from the browser's languages alone, ignoring any saved choice. Settings shows it as
// "Automatic (Canada)".
export function detectedRegion(): string {
  const tags = typeof navigator === "undefined" ? [] : (navigator.languages ?? [navigator.language])
  for (const tag of tags) {
    try {
      const region = new Intl.Locale(tag).maximize().region
      if (region && /^[A-Z]{2}$/.test(region)) return region
    } catch {
      // A malformed tag: try the next one.
    }
  }
  return "US"
}

const regionNames = (() => {
  try {
    return new Intl.DisplayNames(undefined, { type: "region" })
  } catch {
    return null
  }
})()

// "CA" -> "Canada" in the reader's language.
export function regionName(code: string): string {
  return regionNames?.of(code) ?? code
}

const languageNames = (() => {
  try {
    return new Intl.DisplayNames(undefined, { type: "language" })
  } catch {
    return null
  }
})()

// "ko" -> "Korean" in the reader's language.
export function languageName(code: string): string {
  try {
    return languageNames?.of(code) ?? code
  } catch {
    return code
  }
}
