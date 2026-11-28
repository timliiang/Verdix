import type { z } from 'zod';
import api from './axios';
import { AiRequestError, toAiError } from './aiError';
import { AI_MOCK, mockAnswer, mockCharacter, mockExplanation, mockLowConfidence, mockMovieNight, mockRoast, mockTiebreaker } from './aiMocks';
import {
    characterMatchSchema,
    movieNightSchema,
    rankExplanationSchema,
    tasteRoastSchema,
    tiebreakerSchema,
    type CharacterMatch,
    type MovieNight,
    type MovieNightRequest,
    type RankExplanation,
    type TasteRoast,
    type Tiebreaker,
} from '../schemas/aiSchema';

// Calls the backend's AI endpoints (/api/ai/*), same shape as authApi.ts: one function per
// endpoint, the shared Axios instance (it attaches the JWT and ends an expired session).
//
// Two things on top of authApi's pattern:
// - Every answer is parsed with its zod schema. A response that doesn't match is treated like a
//   502 ("unavailable") rather than rendered half-empty.
// - Every failure becomes an AiRequestError, so screens branch on kind (422, 429, 5xx) and never
//   see an Axios error or raw server text.
// With VITE_AI_MOCK=true the same functions answer from fixtures (aiMocks.ts) instead.

async function call<S extends z.ZodType>(schema: S, request: () => Promise<unknown>): Promise<z.output<S>> {
    let data: unknown;
    try {
        data = await request();
    } catch (err) {
        throw toAiError(err);
    }
    const parsed = schema.safeParse(data);
    if (!parsed.success) {
        // Kept in the console for whoever is debugging the prompt; the user sees the apology screen.
        console.warn('AI response did not match its schema', parsed.error.issues);
        throw new AiRequestError('unavailable');
    }
    return parsed.data;
}

export function fetchTasteRoast(period: string, signal?: AbortSignal): Promise<TasteRoast> {
    if (AI_MOCK) return mockAnswer('roast', mockRoast, signal);
    return call(tasteRoastSchema, async () =>
        (await api.get('/api/ai/taste-roast', { params: { period }, signal })).data);
}

export function fetchRankExplanation(tmdbId: number, signal?: AbortSignal): Promise<RankExplanation> {
    // Odd ids get the LOW-confidence fixture in mock mode, so both versions can be seen.
    if (AI_MOCK) return mockAnswer('explain', tmdbId % 2 ? mockLowConfidence : mockExplanation, signal);
    return call(rankExplanationSchema, async () =>
        (await api.get(`/api/ai/rank-explanation/${tmdbId}`, { signal })).data);
}

// Both ids are TMDB ids, as everywhere else in the frontend.
export function fetchTiebreaker(movieAId: number, movieBId: number): Promise<Tiebreaker> {
    if (AI_MOCK) return mockAnswer('tiebreaker', mockTiebreaker);
    return call(tiebreakerSchema, async () =>
        (await api.post('/api/ai/tiebreaker', { movieAId, movieBId })).data);
}

// The signed-in member is always included by the backend; participantUserIds lists only the others.
export function fetchMovieNight(request: MovieNightRequest): Promise<MovieNight> {
    if (AI_MOCK) return mockAnswer('night', mockMovieNight);
    return call(movieNightSchema, async () => (await api.post('/api/ai/movie-night', request)).data);
}

export function fetchCharacterMatch(signal?: AbortSignal): Promise<CharacterMatch> {
    if (AI_MOCK) return mockAnswer('character', mockCharacter, signal);
    return call(characterMatchSchema, async () => (await api.get('/api/ai/character-match', { signal })).data);
}
