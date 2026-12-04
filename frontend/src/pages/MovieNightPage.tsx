import { useEffect, useId, useRef, useState, type InputHTMLAttributes, type Ref } from "react"
import { Link } from "react-router-dom"
import { useForm, useWatch } from "react-hook-form"
import { zodResolver } from "@hookform/resolvers/zod"
import { motion } from "motion/react"
import { AlertTriangle, Clock, Loader2, Lock, Popcorn, RotateCw, Sparkles } from "lucide-react"
import { AiPageFrame } from "../components/ai/AiPageFrame"
import { AiBadge, AiFailure, AiLoading, Bone } from "../components/ai/AiStates"
import { AiPoster } from "../components/ai/AiPoster"
import { loadingLines } from "../components/ai/aiCopy"
import { useMovieNight } from "../components/ai/useAi"
import { useReduceMotion } from "../components/ai/useReduceMotion"
import { buttonClass } from "../components/ui/buttonClass"
import { FormError } from "../components/ui/FormError"
import { useAuth } from "../context/AuthContext"
import { cn } from "../lib/utils"
import {
  MOOD_MAX,
  MOOD_PRESETS,
  RUNTIME_MAX,
  RUNTIME_MIN,
  YEAR_MAX,
  YEAR_MIN,
  movieNightFormSchema,
  type MovieNight,
  type MovieNightFormData,
  type MovieNightRequest,
  type NightFilm,
} from "../schemas/aiSchema"

// /movie-night, signed-in only. Pick a film for tonight: who's watching, how long you've got, which
// years, the mood, and whether a rewatch is fine. The model chooses from films the backend has
// already filtered to fit (CandidatePool), then pitches the pick to each person.
//
// react-hook-form holds the fields and zod (movieNightFormSchema) checks them before anything is
// sent. The result sits beside the form on wide screens, so changing an answer and pressing "Try
// Again" never loses sight of either.
export default function MovieNightPage() {
  const night = useMovieNight()
  const [lastRequest, setLastRequest] = useState<MovieNightRequest | null>(null)
  const resultRef = useRef<HTMLHeadingElement>(null)
  const sectionRef = useRef<HTMLElement>(null)
  const reduce = useReduceMotion()

  const submit = (request: MovieNightRequest) => {
    setLastRequest(request)
    night.mutate(request)
  }

  // The answer lands: focus its heading, so a screen reader starts there (instead of a live region
  // reading the whole result out at once). On phones the result is below the form, so scroll to it
  // when it starts off-screen; side by side on desktop, it's already in view.
  useEffect(() => {
    if (!night.isSuccess && !night.isError) return
    resultRef.current?.focus({ preventScroll: true })
    const top = sectionRef.current?.getBoundingClientRect().top ?? 0
    if (top > window.innerHeight * 0.6) sectionRef.current?.scrollIntoView({ behavior: reduce ? "auto" : "smooth", block: "start" })
  }, [night.isSuccess, night.isError, reduce])

  return (
    <AiPageFrame documentTitle="Movie night">
      <header className="flex flex-col gap-4">
        <AiBadge className="self-start" />
        <h1 className="text-balance text-display-sm font-bold text-ink sm:text-display">Movie night</h1>
        <p className="max-w-[52ch] text-pretty text-body text-graphite">One film for tonight, picked from everyone's taste.</p>
      </header>

      <div className="mt-10 grid items-start gap-10 lg:grid-cols-[minmax(0,24rem)_1fr] lg:gap-14">
        <NightForm pending={night.isPending} onSubmit={submit} />

        <section ref={sectionRef} aria-labelledby="night-result" className="min-w-0 scroll-mt-24">
          <h2 id="night-result" ref={resultRef} tabIndex={-1} className="sr-only">
            Tonight's pick
          </h2>
          <div>
            {night.isIdle && <ResultPlaceholder />}
            {night.isPending && (
              <AiLoading label="Picking a film for tonight" lines={loadingLines.night}>
                <ResultSkeleton />
              </AiLoading>
            )}
            {night.isError && lastRequest && (
              <AiFailure error={night.error} onRetry={() => submit(lastRequest)} retrying={night.isPending} />
            )}
            {night.isSuccess && lastRequest && <NightResult result={night.data} onTryAgain={() => submit(lastRequest)} />}
          </div>
        </section>
      </div>
    </AiPageFrame>
  )
}

function minutesLabel(total: number): string {
  const h = Math.floor(total / 60)
  const m = total % 60
  return m ? `${h}h ${m}m` : `${h}h`
}

const MOOD_LABELS: Record<(typeof MOOD_PRESETS)[number], string> = {
  chill: "Chill",
  scary: "Scary",
  "fun but not dumb": "Fun but not dumb",
  cry: "A good cry",
}

const chip =
  "inline-flex cursor-pointer select-none items-center rounded-full border border-hairline-soft bg-hairline px-4 py-2 text-link-sm text-graphite transition-colors hover:border-highlight/40 hover:text-ink has-[:checked]:border-transparent has-[:checked]:bg-action has-[:checked]:text-on-action has-[:focus-visible]:outline-2 has-[:focus-visible]:outline-offset-2 has-[:focus-visible]:outline-highlight"

function NightForm({ pending, onSubmit }: { pending: boolean; onSubmit: (request: MovieNightRequest) => void }) {
  const { username } = useAuth()
  const customId = useId()
  const runtimeId = useId()
  const fromYearId = useId()
  const toYearId = useId()
  const rewatchHintId = useId()
  const {
    register,
    handleSubmit,
    control,
    formState: { errors },
  } = useForm<MovieNightFormData>({
    resolver: zodResolver(movieNightFormSchema),
    defaultValues: {
      participantUserIds: [],
      limitRuntime: false,
      maxRuntime: 150,
      limitYears: false,
      fromYear: 1990,
      toYear: YEAR_MAX,
      includeWatched: false,
      moodChoice: "",
      customMood: "",
    },
  })
  // useWatch, not watch(): a subscription the React Compiler can reason about, and it re-renders
  // only this form when one of these changes.
  const [limitRuntime, maxRuntime, limitYears, moodChoice, customMood] = useWatch({
    control,
    name: ["limitRuntime", "maxRuntime", "limitYears", "moodChoice", "customMood"],
  })

  const send = (v: MovieNightFormData) => {
    const mood = v.moodChoice === "custom" ? v.customMood.trim() : v.moodChoice
    onSubmit({
      participantUserIds: v.participantUserIds.length ? v.participantUserIds : undefined,
      maxRuntime: v.limitRuntime ? v.maxRuntime : undefined,
      mood: mood || undefined,
      // Only sent when on, so a request without the new options is exactly what it was before.
      includeWatched: v.includeWatched || undefined,
      fromYear: v.limitYears ? v.fromYear : undefined,
      toYear: v.limitYears ? v.toYear : undefined,
    })
  }

  return (
    <form onSubmit={handleSubmit(send)} noValidate className="flex flex-col gap-8 lg:sticky lg:top-24">
      <fieldset className="flex flex-col gap-3">
        <legend className="mb-3 text-body-tight font-semibold text-ink">Who's watching</legend>
        <div className="flex flex-wrap gap-2">
          {/* The member is always part of their own movie night; shown, never removable. */}
          <span className="inline-flex items-center gap-2 rounded-full border border-transparent bg-action px-4 py-2 text-link-sm text-on-action">
            <span translate="no">{username ?? "You"}</span>
            <span className="font-normal opacity-80">(you)</span>
          </span>
        </div>
        <p className="flex items-start gap-2 text-meta text-slate">
          <Lock className="mt-0.5 size-3.5 shrink-0" aria-hidden="true" />
          Inviting friends unlocks once you can follow people on Verdix. Tonight is a solo night.
        </p>
      </fieldset>

      <fieldset className="flex flex-col gap-3">
        <legend className="mb-3 text-body-tight font-semibold text-ink">How long have you got?</legend>
        <label className="flex cursor-pointer items-center gap-3 text-body text-graphite">
          <input type="checkbox" {...register("limitRuntime")} className="size-5 cursor-pointer accent-[var(--color-action)]" />
          Set a time limit
        </label>
        <div className={cn("flex flex-col gap-2 transition-opacity", !limitRuntime && "opacity-50")}>
          <div className="flex items-baseline justify-between">
            <label htmlFor={runtimeId} className="text-meta text-slate">
              At most
            </label>
            <output htmlFor={runtimeId} className="text-body-tight font-semibold tabular-nums text-ink">
              {minutesLabel(maxRuntime)}
            </output>
          </div>
          <input
            id={runtimeId}
            type="range"
            min={RUNTIME_MIN}
            max={RUNTIME_MAX}
            step={10}
            disabled={!limitRuntime}
            aria-valuetext={minutesLabel(maxRuntime)}
            {...register("maxRuntime", { valueAsNumber: true })}
            className="w-full cursor-pointer accent-[var(--color-action)] disabled:cursor-not-allowed"
          />
          <div aria-hidden="true" className="flex justify-between text-meta tabular-nums text-slate">
            <span>1h</span>
            <span>5h</span>
          </div>
        </div>
      </fieldset>

      <fieldset className="flex flex-col gap-3">
        <legend className="mb-3 text-body-tight font-semibold text-ink">Released when?</legend>
        <label className="flex cursor-pointer items-center gap-3 text-body text-graphite">
          <input type="checkbox" {...register("limitYears")} className="size-5 cursor-pointer accent-[var(--color-action)]" />
          Pick a range of years
        </label>
        <div className={cn("grid grid-cols-2 gap-3 transition-opacity", !limitYears && "opacity-50")}>
          <YearInput id={fromYearId} label="From" disabled={!limitYears} error={errors.fromYear?.message} {...register("fromYear", { valueAsNumber: true })} />
          <YearInput id={toYearId} label="To" disabled={!limitYears} error={errors.toYear?.message} {...register("toYear", { valueAsNumber: true })} />
        </div>
      </fieldset>

      <fieldset className="flex flex-col gap-3">
        <legend className="mb-3 text-body-tight font-semibold text-ink">What's the mood?</legend>
        <div className="flex flex-wrap gap-2">
          <label className={chip}>
            <input type="radio" value="" {...register("moodChoice")} className="sr-only" />
            Anything
          </label>
          {MOOD_PRESETS.map((m) => (
            <label key={m} className={chip}>
              <input type="radio" value={m} {...register("moodChoice")} className="sr-only" />
              {MOOD_LABELS[m]}
            </label>
          ))}
          <label className={chip}>
            <input type="radio" value="custom" {...register("moodChoice")} className="sr-only" />
            Something else…
          </label>
        </div>
        {moodChoice === "custom" && (
          <div className="flex flex-col gap-2">
            <label htmlFor={customId} className="text-meta text-slate">
              Describe it
            </label>
            <input
              id={customId}
              type="text"
              autoComplete="off"
              maxLength={MOOD_MAX}
              placeholder="e.g. a heist where nobody gets hurt…"
              aria-invalid={errors.customMood ? true : undefined}
              aria-describedby={`${customId}-count`}
              {...register("customMood")}
              className="w-full rounded-xl border border-hairline-soft bg-canvas px-4 py-3 text-body text-ink placeholder:text-stone focus-visible:border-ink focus-visible:outline-none aria-[invalid]:border-tier-disliked"
            />
            <div className="flex items-start justify-between gap-3">
              {errors.customMood ? <FormError message={errors.customMood.message ?? ""} /> : <span />}
              <span id={`${customId}-count`} className="shrink-0 text-meta tabular-nums text-slate">
                {customMood.length}/{MOOD_MAX}
              </span>
            </div>
          </div>
        )}
      </fieldset>

      <fieldset className="flex flex-col gap-2">
        <legend className="mb-3 text-body-tight font-semibold text-ink">Seen it before?</legend>
        <label className="flex cursor-pointer items-center gap-3 text-body text-graphite">
          <input
            type="checkbox"
            aria-describedby={rewatchHintId}
            {...register("includeWatched")}
            className="size-5 cursor-pointer accent-[var(--color-action)]"
          />
          Include rewatches
        </label>
        <p id={rewatchHintId} className="text-meta text-slate">
          Films you've already logged can come up too, except any rated "didn't like it".
        </p>
      </fieldset>

      <button type="submit" disabled={pending} className={buttonClass("primary", "self-start disabled:cursor-wait")}>
        {pending ? (
          <Loader2 className="size-4 motion-safe:animate-spin" aria-hidden="true" />
        ) : (
          <Sparkles className="size-4" aria-hidden="true" />
        )}
        {pending ? "Picking…" : "Pick a Film"}
      </button>
    </form>
  )
}

// One end of the year range. Rendered by NightForm with register()'s props spread in, which carry
// the ref, name and change handlers; the error sits under the field it belongs to.
function YearInput({
  id,
  label,
  error,
  ...field
}: { id: string; label: string; error?: string } & InputHTMLAttributes<HTMLInputElement> & { ref?: Ref<HTMLInputElement> }) {
  return (
    <div className="flex flex-col gap-2">
      <label htmlFor={id} className="text-meta text-slate">
        {label}
      </label>
      <input
        id={id}
        type="number"
        inputMode="numeric"
        min={YEAR_MIN}
        max={YEAR_MAX}
        step={1}
        aria-invalid={error ? true : undefined}
        aria-describedby={error ? `${id}-error` : undefined}
        {...field}
        className="w-full rounded-xl border border-hairline-soft bg-canvas px-4 py-3 text-body tabular-nums text-ink focus-visible:border-ink focus-visible:outline-none disabled:cursor-not-allowed aria-[invalid]:border-tier-disliked"
      />
      {error && (
        <span id={`${id}-error`}>
          <FormError message={error} />
        </span>
      )}
    </div>
  )
}

function ResultPlaceholder() {
  return (
    <div className="flex flex-col items-start gap-4 rounded-3xl border border-dashed border-hairline-soft px-6 py-12 sm:px-10">
      <Popcorn className="size-10 text-slate" strokeWidth={1.5} aria-hidden="true" />
      <p className="text-heading-sm font-bold text-ink">Tonight's film shows up here</p>
      <p className="max-w-[44ch] text-pretty text-body text-graphite">Set the mood and how long you've got, or leave both open and let it surprise you.</p>
    </div>
  )
}

function NightResult({ result, onTryAgain }: { result: MovieNight; onTryAgain: () => void }) {
  const reduce = useReduceMotion()
  const enter = (i: number) =>
    reduce
      ? {}
      : { initial: { opacity: 0, y: 18 }, animate: { opacity: 1, y: 0 }, transition: { type: "spring" as const, stiffness: 220, damping: 26, delay: i * 0.08 } }

  return (
    <div className="flex flex-col gap-8">
      <motion.article {...enter(0)} data-surface="stage" className="relative isolate grid gap-6 overflow-hidden rounded-3xl bg-night p-5 text-white sm:grid-cols-[11rem_1fr] sm:p-8 xl:grid-cols-[14rem_1fr]">
        <div aria-hidden="true" className="pointer-events-none absolute -right-24 -top-24 -z-10 size-80 rounded-full bg-action/25 blur-[100px]" />
        <Link to={`/movies/${result.pick.tmdbId}`} tabIndex={-1} aria-hidden="true" className="w-36 sm:w-full">
          <AiPoster path={result.pick.posterPath} sizes="(min-width: 1280px) 224px, 176px" eager className="shadow-2xl ring-white/10" />
        </Link>
        <div className="flex flex-col gap-4">
          <p className="text-eyebrow uppercase text-white/70">Tonight's pick</p>
          <h3 className="text-balance break-words text-[clamp(2rem,5vw,3.25rem)] font-black leading-[0.95] tracking-tight">
            <Link to={`/movies/${result.pick.tmdbId}`} className="rounded-inline underline-offset-4 hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-white">
              {result.pick.title}
            </Link>
          </h3>
          <FilmMeta film={result.pick} className="text-white/75" />
          <p className="max-w-[48ch] text-pretty text-subtitle leading-snug text-white/90">{result.pick.reason}</p>
        </div>
      </motion.article>

      {result.pitches.length > 0 && (
        <section aria-labelledby="night-pitches" className="flex flex-col gap-4">
          <h3 id="night-pitches" className="text-heading-sm font-bold text-ink">
            The pitch
          </h3>
          <ul className="grid gap-4 md:grid-cols-2">
            {result.pitches.map((p, i) => (
              <motion.li key={p.participantName} {...enter(i + 1)} className="flex flex-col gap-3 rounded-2xl border border-hairline-soft bg-hairline p-5">
                <p className="text-micro-caps font-semibold uppercase tracking-wide text-slate">
                  For <span translate="no">{p.participantName}</span>
                </p>
                <p className="text-pretty text-body text-ink">{p.pitch}</p>
                {p.riskNote && (
                  <p className="flex items-start gap-2 text-meta text-graphite">
                    <AlertTriangle className="mt-0.5 size-3.5 shrink-0 text-tier-fine" aria-hidden="true" />
                    <span>
                      <span className="sr-only">Heads up: </span>
                      {p.riskNote}
                    </span>
                  </p>
                )}
              </motion.li>
            ))}
          </ul>
        </section>
      )}

      {result.backups.length > 0 && (
        <section aria-labelledby="night-backups" className="flex flex-col gap-4">
          <h3 id="night-backups" className="text-heading-sm font-bold text-ink">
            If that's a no
          </h3>
          <ul className="grid gap-4 sm:grid-cols-2">
            {result.backups.map((b, i) => (
              <motion.li key={b.tmdbId} {...enter(i + 2)} className="flex gap-4 rounded-2xl border border-hairline-soft bg-hairline p-4">
                <Link to={`/movies/${b.tmdbId}`} tabIndex={-1} aria-hidden="true" className="w-16 shrink-0 sm:w-20">
                  <AiPoster path={b.posterPath} sizes="80px" className="rounded-lg" />
                </Link>
                <div className="flex min-w-0 flex-col gap-1.5">
                  <h4 className="text-body-tight font-semibold text-ink">
                    <Link to={`/movies/${b.tmdbId}`} className="rounded-inline underline-offset-4 hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-highlight">
                      {b.title}
                    </Link>
                  </h4>
                  <FilmMeta film={b} className="text-slate" />
                  <p className="text-pretty text-meta text-graphite">{b.reason}</p>
                </div>
              </motion.li>
            ))}
          </ul>
        </section>
      )}

      <div>
        <button type="button" onClick={onTryAgain} className={buttonClass("ghost")}>
          <RotateCw className="size-4" aria-hidden="true" />
          Try Again
        </button>
      </div>
    </div>
  )
}

function FilmMeta({ film, className }: { film: NightFilm; className?: string }) {
  if (!film.releaseYear && !film.runtime) return null
  return (
    <p className={cn("flex flex-wrap items-center gap-x-3 gap-y-1 text-meta tabular-nums", className)}>
      {film.releaseYear && <span>{film.releaseYear}</span>}
      {film.runtime ? (
        <span className="inline-flex items-center gap-1">
          <Clock className="size-3.5" aria-hidden="true" />
          {minutesLabel(film.runtime)}
        </span>
      ) : null}
    </p>
  )
}

function ResultSkeleton() {
  return (
    <div className="flex flex-col gap-8">
      <div className="grid gap-6 rounded-3xl border border-hairline-soft bg-hairline p-5 sm:grid-cols-[11rem_1fr] sm:p-8">
        <Bone className="aspect-[2/3] w-36 sm:w-full" />
        <div className="flex flex-col gap-4">
          <Bone className="h-4 w-28" />
          <Bone className="h-12 w-3/4" />
          <Bone className="h-4 w-24" />
          <Bone className="h-6 w-full" />
          <Bone className="h-6 w-2/3" />
        </div>
      </div>
      <div className="grid gap-4 md:grid-cols-2">
        <Bone className="h-32 rounded-2xl" />
        <Bone className="h-32 rounded-2xl" />
      </div>
    </div>
  )
}
