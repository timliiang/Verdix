// The three periods /wrapped offers, as the backend's ?period= strings ("2026-11" or "2026").
// Computed from the viewer's local date, which is the calendar they think of as "this month".
export type PeriodChoice = "this-month" | "last-month" | "this-year"

export interface Period {
  choice: PeriodChoice
  // Sent to the API and used in the cache key.
  value: string
  // "This month" in the picker.
  label: string
  // "November 2026" in headings.
  long: string
}

const monthName = new Intl.DateTimeFormat(undefined, { month: "long", year: "numeric" })

function monthValue(date: Date): string {
  return `${date.getFullYear()}-${String(date.getMonth() + 1).padStart(2, "0")}`
}

export function periodsFor(today: Date = new Date()): Period[] {
  const lastMonth = new Date(today.getFullYear(), today.getMonth() - 1, 1)
  return [
    { choice: "this-month", value: monthValue(today), label: "This month", long: monthName.format(today) },
    { choice: "last-month", value: monthValue(lastMonth), label: "Last month", long: monthName.format(lastMonth) },
    { choice: "this-year", value: String(today.getFullYear()), label: "This year", long: String(today.getFullYear()) },
  ]
}

export function isPeriodChoice(value: string | null): value is PeriodChoice {
  return value === "this-month" || value === "last-month" || value === "this-year"
}
