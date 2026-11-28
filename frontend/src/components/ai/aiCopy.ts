// Loading lines for each AI feature, rotated by AiLoading while the model thinks (4 to 12 seconds
// in practice). Kept apart from AiStates.tsx so that file exports only components (Fast Refresh).
export const loadingLines = {
  roast: [
    "Counting how many times you rated a Nolan film a 9…",
    "Rewinding your month in the dark…",
    "Finding the film you'd rather we didn't mention…",
    "Sharpening the jokes…",
  ],
  explain: [
    "Rereading your reviews…",
    "Asking the films around it what happened…",
    "Checking your tags for clues…",
  ],
  tiebreaker: ["Thinking of a better question…", "Looking for what actually separates them…"],
  night: [
    "Scanning everyone's top tens…",
    "Ruling out anything you've already seen…",
    "Checking runtimes against bedtimes…",
    "Writing the pitch…",
  ],
  character: [
    "Casting you…",
    "Reading your watch history like a script…",
    "Holding auditions…",
    "Narrowing it down to two…",
  ],
} as const

// "in 13 minutes" / "in under a minute", for the 429 screen.
export function retryPhrase(seconds: number): string {
  if (seconds < 60) return "in under a minute"
  const minutes = Math.ceil(seconds / 60)
  if (minutes < 60) return `in ${minutes} ${minutes === 1 ? "minute" : "minutes"}`
  const hours = Math.round(minutes / 60)
  return `in about ${hours} ${hours === 1 ? "hour" : "hours"}`
}

const clock = new Intl.DateTimeFormat(undefined, { hour: "numeric", minute: "2-digit" })

export function clockAt(epochMs: number): string {
  return clock.format(epochMs)
}
