import { useEffect, useState } from "react"
import { Link } from "react-router-dom"
import { AnimatePresence, motion } from "motion/react"
import { useReduceMotion } from "../components/ai/useReduceMotion"
import { RefreshCw, SkipForward } from "lucide-react"
import { AiPageFrame } from "../components/ai/AiPageFrame"
import { AiBadge, AiFailure, AiLoading, Bone } from "../components/ai/AiStates"
import { AiPoster } from "../components/ai/AiPoster"
import { loadingLines } from "../components/ai/aiCopy"
import { ShareButton } from "../components/ai/ShareButton"
import { useCharacterMatch } from "../components/ai/useAi"
import { useMovieDetail } from "../components/movie/useMovieDetail"
import { buttonClass } from "../components/ui/buttonClass"
import type { CharacterMatch } from "../schemas/aiSchema"

// /character-match, signed-in only. "Which film character are you?", from the member's top films
// and habits. The answer lands behind a short anticipation beat (a casting call), then the reveal:
// name, the film's poster and a tagline, three shared traits with evidence, and a runner-up.
//
// The answer only names the film (movieTmdbId); its title and poster come from the film data the
// rest of the app uses (useMovieDetail), so they are always TMDB's current ones.
export default function CharacterMatchPage() {
  const match = useCharacterMatch()
  // Bumped by Regenerate: remounts the reveal so the anticipation plays again.
  const [take, setTake] = useState(0)

  const regenerate = () => {
    setTake((t) => t + 1)
    match.refetch()
  }

  return (
    <AiPageFrame documentTitle="Character match">
      <header className="flex flex-col gap-4">
        <AiBadge className="self-start" />
        <h1 className="text-balance text-display-sm font-bold text-ink sm:text-display">Which character are you?</h1>
        <p className="max-w-[52ch] text-pretty text-body text-graphite">Cast from your top films, your tags and how you watch.</p>
      </header>

      <div className="mt-10">
        {(match.isPending || (match.isFetching && !match.isError)) && (
          <AiLoading label="Casting you as a film character" lines={loadingLines.character}>
            <RevealSkeleton />
          </AiLoading>
        )}
        {match.isError && !match.isFetching && <AiFailure error={match.error} onRetry={() => match.refetch()} retrying={match.isFetching} />}
        {match.isSuccess && !match.isFetching && <Reveal key={take} match={match.data} onRegenerate={regenerate} />}
      </div>
    </AiPageFrame>
  )
}

const BEAT_MS = 2600

function Reveal({ match, onRegenerate }: { match: CharacterMatch; onRegenerate: () => void }) {
  const reduce = useReduceMotion()
  const [revealed, setRevealed] = useState(Boolean(reduce))
  const film = useMovieDetail(match.movieTmdbId).query.data
  const runnerUpFilm = useMovieDetail(match.runnerUp.movieTmdbId).query.data

  useEffect(() => {
    if (revealed) return
    const timer = window.setTimeout(() => setRevealed(true), BEAT_MS)
    return () => window.clearTimeout(timer)
  }, [revealed])

  const filmTitle = film ? `${film.title}${film.releaseDate ? ` (${film.releaseDate.slice(0, 4)})` : ""}` : null

  return (
    <div>
      {/* One short announcement for the reveal, rather than a live region reading the whole page. */}
      <p role="status" className="sr-only">
        {revealed ? `You are ${match.characterName}${film ? `, from ${film.title}` : ""}.` : "Casting complete. Revealing your character."}
      </p>
      <AnimatePresence mode="wait">
        {!revealed ? (
          <motion.div
            key="beat"
            exit={{ opacity: 0, scale: 1.04 }}
            transition={{ duration: 0.3 }}
            data-surface="stage"
            className="relative grid min-h-[22rem] place-items-center overflow-hidden rounded-3xl bg-night px-6 text-center sm:min-h-[28rem]"
          >
            {/* A spotlight sweeping the stage. transform only; skipped under reduced motion. */}
            <motion.div
              aria-hidden="true"
              initial={{ x: "-60%" }}
              animate={{ x: ["-60%", "60%", "0%"] }}
              transition={{ duration: BEAT_MS / 1000, ease: [0.65, 0, 0.35, 1] }}
              className="pointer-events-none absolute inset-y-0 w-2/3 bg-[radial-gradient(closest-side,color-mix(in_oklab,var(--color-action)_38%,transparent),transparent)]"
            />
            <div className="relative flex flex-col items-center gap-5">
              <p className="text-eyebrow uppercase text-white/70">Casting complete</p>
              <p className="text-balance text-[clamp(2rem,6vw,3.5rem)] font-black leading-none tracking-tight text-white">And the role goes to…</p>
              <button type="button" onClick={() => setRevealed(true)} className={buttonClass("text-link", "text-white/80")}>
                <SkipForward className="size-4" aria-hidden="true" />
                Skip
              </button>
            </div>
          </motion.div>
        ) : (
          <motion.div key="reveal" initial={reduce ? false : { opacity: 0 }} animate={{ opacity: 1 }} className="flex flex-col gap-section">
            <section data-surface="stage" aria-labelledby="character-name" className="relative isolate grid gap-8 overflow-hidden rounded-3xl bg-night p-6 text-white sm:p-10 md:grid-cols-[minmax(0,18rem)_1fr] md:items-center lg:gap-14 lg:p-14">
              <div aria-hidden="true" className="pointer-events-none absolute -right-32 -top-32 -z-10 size-[28rem] rounded-full bg-action/25 blur-[120px]" />
              <motion.div
                initial={reduce ? false : { opacity: 0, rotate: -8, y: 24 }}
                animate={{ opacity: 1, rotate: -3, y: 0 }}
                transition={{ type: "spring", stiffness: 160, damping: 16, delay: 0.1 }}
                className="mx-auto w-44 sm:w-56 md:w-full"
              >
                {film && (
                  <Link to={`/movies/${film.tmdbId}`} tabIndex={-1} aria-hidden="true" className="block">
                    <AiPoster path={film.posterPath} sizes="(min-width: 768px) 288px, 224px" eager className="shadow-2xl ring-white/10" />
                  </Link>
                )}
                {!film && <AiPoster path={null} sizes="224px" />}
              </motion.div>

              <div className="flex flex-col gap-5">
                <p className="text-eyebrow uppercase text-white/70">You are</p>
                <motion.h2
                  id="character-name"
                  initial={reduce ? false : { opacity: 0, y: 28, scale: 0.94 }}
                  animate={{ opacity: 1, y: 0, scale: 1 }}
                  transition={{ type: "spring", stiffness: 140, damping: 18, delay: 0.25 }}
                  className="origin-left text-balance break-words text-[clamp(2.75rem,8vw,5.5rem)] font-black leading-[0.92] tracking-tight text-action"
                >
                  {match.characterName}
                </motion.h2>
                {filmTitle ? (
                  <p className="text-body-tight text-white/80">
                    in{" "}
                    <Link to={`/movies/${match.movieTmdbId}`} className="font-semibold text-white underline-offset-4 hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-white">
                      {filmTitle}
                    </Link>
                  </p>
                ) : (
                  <Bone className="h-4 w-48 bg-white/10" />
                )}
                <p className="max-w-[40ch] text-pretty text-subtitle leading-snug text-white/90">{match.tagline}</p>
                <div className="mt-2 flex flex-wrap items-start gap-3">
                  <ShareButton
                    variant="primary"
                    title="My Verdix character match"
                    text={`Verdix says I'm ${match.characterName}${film ? ` from ${film.title}` : ""}. “${match.tagline}”`}
                    url={`${window.location.origin}/`}
                  />
                  <button type="button" onClick={onRegenerate} className={buttonClass("ghost")}>
                    <RefreshCw className="size-4" aria-hidden="true" />
                    Regenerate
                  </button>
                </div>
              </div>
            </section>

            {match.sharedTraits.length > 0 && (
            <section aria-labelledby="shared-traits">
              <h2 id="shared-traits" className="text-heading-sm font-bold text-ink">
                What you have in common
              </h2>
              {/* One wide trait and two beside it: the first is the strongest match, so it leads. */}
              <ol className="mt-6 grid gap-4 md:grid-cols-2 lg:grid-cols-[1.3fr_1fr_1fr]">
                {match.sharedTraits.map((t, i) => (
                  <motion.li
                    key={i}
                    initial={reduce ? false : { opacity: 0, y: 20 }}
                    whileInView={{ opacity: 1, y: 0 }}
                    viewport={{ once: true, amount: 0.4 }}
                    transition={{ type: "spring", stiffness: 200, damping: 24, delay: i * 0.08 }}
                    className={
                      i === 0
                        ? "flex flex-col gap-3 rounded-2xl bg-action p-6 text-on-action md:col-span-2 lg:col-span-1"
                        : "flex flex-col gap-3 rounded-2xl border border-hairline-soft bg-hairline p-6"
                    }
                  >
                    <p className={i === 0 ? "text-heading-sm font-bold" : "text-heading-sm font-bold text-ink"}>{t.trait}</p>
                    <p className={i === 0 ? "text-pretty text-body text-on-action/85" : "text-pretty text-body text-graphite"}>{t.evidence}</p>
                  </motion.li>
                ))}
              </ol>
            </section>
            )}

            <section aria-labelledby="runner-up" className="flex max-w-xl items-center gap-4 rounded-2xl border border-hairline-soft bg-hairline p-4 sm:gap-5 sm:p-5">
              <div className="w-16 shrink-0 sm:w-20">
                <AiPoster path={runnerUpFilm?.posterPath} sizes="80px" className="rounded-lg" />
              </div>
              <div className="flex min-w-0 flex-col gap-1">
                <p className="text-micro-caps font-semibold uppercase tracking-wide text-slate">Runner-up</p>
                <h2 id="runner-up" className="text-body-tight font-semibold text-ink">
                  {match.runnerUp.characterName}
                  {runnerUpFilm && (
                    <span className="font-normal text-slate">
                      {" "}
                      in{" "}
                      <Link to={`/movies/${runnerUpFilm.tmdbId}`} className="underline-offset-4 hover:text-ink hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-highlight">
                        {runnerUpFilm.title}
                      </Link>
                    </span>
                  )}
                </h2>
                <p className="text-pretty text-meta text-graphite">{match.runnerUp.reason}</p>
              </div>
            </section>
          </motion.div>
        )}
      </AnimatePresence>
    </div>
  )
}

function RevealSkeleton() {
  return (
    <div className="grid gap-8 rounded-3xl border border-hairline-soft bg-hairline p-6 sm:p-10 md:grid-cols-[18rem_1fr]">
      <Bone className="mx-auto aspect-[2/3] w-44 sm:w-56 md:w-full" />
      <div className="flex flex-col gap-5">
        <Bone className="h-4 w-20" />
        <Bone className="h-16 w-3/4" />
        <Bone className="h-4 w-40" />
        <Bone className="h-6 w-full" />
        <Bone className="h-6 w-2/3" />
      </div>
    </div>
  )
}
