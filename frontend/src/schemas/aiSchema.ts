import { z } from 'zod';

// Runtime shapes of the five AI answers (backend ai/dto). Every response is parsed through these
// before it reaches a component. TypeScript types alone are a promise the server never signed: a
// model-backed endpoint is the likeliest place for a missing field or a renamed key to slip
// through, and a parse failure here becomes a friendly error state instead of a blank screen.
//
// Optional text the backend sends as "" (tastePattern, riskNote) is normalised to null, so
// components have one "absent" value to check.
const optionalText = z.string().nullish().transform((v) => (v && v.trim() ? v : null));

export const tasteRoastSchema = z.object({
    slides: z.array(z.object({
        headline: z.string(),
        body: z.string(),
        referencedStat: z.string(),
    })).min(1),
    personaTitle: z.string(),
    personaReason: z.string(),
});

export const confidenceSchema = z.enum(['LOW', 'MEDIUM', 'HIGH']);

export const rankExplanationSchema = z.object({
    summary: z.string(),
    reasons: z.array(z.object({ reason: z.string(), evidence: z.string() })),
    tastePattern: optionalText,
    confidence: confidenceSchema,
});

export const tiebreakerSchema = z.object({
    question: z.string(),
    followUp: optionalText,
});

const nightFilmSchema = z.object({
    tmdbId: z.number(),
    title: z.string(),
    releaseYear: z.number().nullish(),
    posterPath: z.string().nullish(),
    runtime: z.number().nullish(),
    reason: z.string(),
});

export const movieNightSchema = z.object({
    pick: nightFilmSchema,
    pitches: z.array(z.object({
        participantName: z.string(),
        pitch: z.string(),
        riskNote: optionalText,
    })),
    backups: z.array(nightFilmSchema),
});

export const characterMatchSchema = z.object({
    characterName: z.string(),
    movieTmdbId: z.number(),
    tagline: z.string(),
    sharedTraits: z.array(z.object({ trait: z.string(), evidence: z.string() })),
    runnerUp: z.object({
        characterName: z.string(),
        movieTmdbId: z.number(),
        reason: z.string(),
    }),
});

// The movie night form. Mirrors the backend's @Valid rules (MovieNightRequest) so the user hears
// about a bad value before a request is spent on it: at most 5 others, 60 to 300 minutes, a mood
// of up to 80 characters.
export const MOOD_MAX = 80;
export const RUNTIME_MIN = 60;
export const RUNTIME_MAX = 300;

export const MOOD_PRESETS = ['chill', 'scary', 'fun but not dumb', 'cry'] as const;

// Release years: the backend accepts 1900-2100; the form stops at this year, since a film from
// next year can't be watched tonight.
export const YEAR_MIN = 1900;
export const YEAR_MAX = new Date().getFullYear();

// A number input with valueAsNumber gives NaN when emptied. NaN is allowed through the field
// itself and judged in superRefine, and only while the year range is switched on: an emptied field
// the user then switched off must not block the form.
const yearField = z.union([z.number(), z.nan()]);

export const movieNightFormSchema = z.object({
    participantUserIds: z.array(z.number()).max(5, 'Up to 5 friends per movie night'),
    limitRuntime: z.boolean(),
    maxRuntime: z.number().min(RUNTIME_MIN).max(RUNTIME_MAX),
    limitYears: z.boolean(),
    fromYear: yearField,
    toYear: yearField,
    includeWatched: z.boolean(),
    // '' is "any mood"; 'custom' uses customMood.
    moodChoice: z.enum(['', ...MOOD_PRESETS, 'custom']),
    customMood: z.string().trim().max(MOOD_MAX, `Keep it under ${MOOD_MAX} characters`),
}).superRefine((v, ctx) => {
    if (v.moodChoice === 'custom' && v.customMood.length === 0) {
        ctx.addIssue({ code: 'custom', path: ['customMood'], message: 'Describe the mood, or pick one above' });
    }
    if (!v.limitYears) return;
    const inRange = (y: number) => Number.isInteger(y) && y >= YEAR_MIN && y <= YEAR_MAX;
    if (!inRange(v.fromYear)) ctx.addIssue({ code: 'custom', path: ['fromYear'], message: `A year from ${YEAR_MIN} to ${YEAR_MAX}` });
    if (!inRange(v.toYear)) ctx.addIssue({ code: 'custom', path: ['toYear'], message: `A year from ${YEAR_MIN} to ${YEAR_MAX}` });
    if (inRange(v.fromYear) && inRange(v.toYear) && v.fromYear > v.toYear) {
        ctx.addIssue({ code: 'custom', path: ['toYear'], message: 'The last year comes before the first' });
    }
});

export type TasteRoast = z.infer<typeof tasteRoastSchema>;
export type RoastSlide = TasteRoast['slides'][number];
export type Confidence = z.infer<typeof confidenceSchema>;
export type RankExplanation = z.infer<typeof rankExplanationSchema>;
export type Tiebreaker = z.infer<typeof tiebreakerSchema>;
export type MovieNight = z.infer<typeof movieNightSchema>;
export type NightFilm = MovieNight['pick'];
export type CharacterMatch = z.infer<typeof characterMatchSchema>;
export type MovieNightFormData = z.infer<typeof movieNightFormSchema>;

export interface MovieNightRequest {
    participantUserIds?: number[];
    maxRuntime?: number;
    mood?: string;
    // Films someone has logged may be picked (a rewatch), unless anyone disliked them.
    includeWatched?: boolean;
    fromYear?: number;
    toYear?: number;
}
