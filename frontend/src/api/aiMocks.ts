import { AiRequestError } from './aiError';
import type { CharacterMatch, MovieNight, RankExplanation, TasteRoast, Tiebreaker } from '../schemas/aiSchema';

// Mock mode (VITE_AI_MOCK=true in .env.local): aiApi.ts answers from these fixtures after a short
// delay instead of calling the model. Free, offline-friendly and deterministic, for building and
// screenshotting the AI screens without spending tokens. Everything else (sign-in, films) still
// talks to the real backend.
//
// Each error screen can be forced from the URL, on any AI page:
//   ?aiMock=empty   422, not enough ranked films
//   ?aiMock=limit   429, rate limited (Retry-After: 754 seconds)
//   ?aiMock=error   502, the model's answer was unusable
//   ?aiMock=slow    the normal answer, after 6 seconds (to watch the loading copy rotate)
export const AI_MOCK = import.meta.env.VITE_AI_MOCK === 'true';

type MockMode = 'empty' | 'limit' | 'error' | 'slow' | null;

function mockMode(): MockMode {
    const value = new URLSearchParams(window.location.search).get('aiMock');
    return value === 'empty' || value === 'limit' || value === 'error' || value === 'slow' ? value : null;
}

const EMPTY_MESSAGES = {
    roast: 'You need at least 5 films ranked in this period for a roast. You have 2.',
    explain: 'Rank at least 3 films so there is something to compare this one against.',
    tiebreaker: 'Rank at least one film first.',
    night: 'You need at least 3 ranked films so we know your taste.',
    character: 'You need at least 5 ranked films for a character match. You have 3.',
} as const;

export async function mockAnswer<T>(feature: keyof typeof EMPTY_MESSAGES, answer: T, signal?: AbortSignal): Promise<T> {
    const mode = mockMode();
    await new Promise<void>((resolve, reject) => {
        const timer = window.setTimeout(resolve, mode === 'slow' ? 6000 : 1400);
        signal?.addEventListener('abort', () => {
            window.clearTimeout(timer);
            reject(new DOMException('Aborted', 'AbortError'));
        });
    });
    if (mode === 'empty') throw new AiRequestError('not-enough-data', EMPTY_MESSAGES[feature]);
    if (mode === 'limit') throw new AiRequestError('rate-limited', null, 754);
    if (mode === 'error') throw new AiRequestError('unavailable');
    return structuredClone(answer);
}

export const mockRoast: TasteRoast = {
    slides: [
        {
            headline: 'Twelve films. Zero comedies.',
            body: 'You spent November in the dark, mostly at the cinema, mostly with Sam. Laughter was not on the menu.',
            referencedStat: '12 films',
        },
        {
            headline: 'Christopher Nolan has a key to your house.',
            body: 'Three of your top five are his. At this point the top is still spinning because you keep rewatching it.',
            referencedStat: '3 of your top 5',
        },
        {
            headline: 'You cried at a linguistics film.',
            body: 'Arrival got the tearjerker tag. Your review says “about linguistics, somehow”. We believe you.',
            referencedStat: 'Arrival, tagged tearjerker',
        },
        {
            headline: 'Fight Club? Overhyped, apparently.',
            body: 'Your lowest score of the month went to the film every film bro owns on Blu-ray. Brave.',
            referencedStat: 'Fight Club, 2.4',
        },
        {
            headline: 'The plane is not a cinema.',
            body: 'You watched The Shawshank Redemption on a plane, cried, and still ranked it near the bottom. The seat was the problem.',
            referencedStat: 'Watched on a plane',
        },
    ],
    personaTitle: 'The Organ-Swell Loyalist',
    personaReason: 'Big screens, bigger scores, and a soft spot for anything Hans Zimmer leans on.',
};

export const mockExplanation: RankExplanation = {
    summary: 'Inception sits just under Interstellar because you love Nolan most when he makes you feel something, not only think.',
    reasons: [
        { reason: 'You reward films that stay with you after the credits.', evidence: 'Still arguing about the top.' },
        { reason: 'Interstellar beat it on emotion, which you rank highest.', evidence: "The docking scene. Zimmer's organ." },
        { reason: 'It beat The Matrix on ideas rather than action.', evidence: 'Tagged mind-bending' },
    ],
    tastePattern: 'Puzzle films land high for you, but the ones with a heart land highest.',
    confidence: 'MEDIUM',
};

export const mockLowConfidence: RankExplanation = {
    summary: 'This one is a close call against its neighbours, and you left no words to go on.',
    reasons: [{ reason: 'Its score is within a tenth of the film above it.', evidence: 'Scored 8.4 vs 8.5' }],
    tastePattern: null,
    confidence: 'LOW',
};

export const mockTiebreaker: Tiebreaker = {
    question: 'Which one would you rather rewatch tonight with the phone in another room?',
    followUp: 'Which ending did you still think about the next morning?',
};

export const mockMovieNight: MovieNight = {
    pick: {
        tmdbId: 546554,
        title: 'Knives Out',
        releaseYear: 2019,
        posterPath: '/pThyQovXQrw2m0s9x82twj48Jq4.jpg',
        runtime: 131,
        reason: 'A tight, twisty whodunit that keeps the tension you like without asking for a three-hour commitment.',
    },
    pitches: [
        {
            participantName: 'Tim',
            pitch: 'Like Heat, it is two sharp minds circling each other, but with knitwear instead of shootouts.',
            riskNote: 'Lighter in tone than your usual top ten.',
        },
    ],
    backups: [
        {
            tmdbId: 419430,
            title: 'Get Out',
            releaseYear: 2017,
            posterPath: '/tFXcEccSQMf3lfhfXKSU9iRBpa3.jpg',
            runtime: 104,
            reason: 'Tense from the first scene, and short enough for a weeknight.',
        },
        {
            tmdbId: 496243,
            title: 'Parasite',
            releaseYear: 2019,
            posterPath: '/7IiTTgloJzvGI1TAYymCfbfl3vT.jpg',
            runtime: 133,
            reason: 'Slow-burn dread that pays off, the way Prisoners did for you.',
        },
    ],
};

export const mockCharacter: CharacterMatch = {
    characterName: 'Louise Banks',
    movieTmdbId: 329865,
    tagline: 'You read the ending first and still cry when you get there.',
    sharedTraits: [
        { trait: 'Patient with slow films', evidence: 'You tagged three films slow-burn and scored all of them above 8.' },
        { trait: 'Moved by big ideas', evidence: 'Arrival: “Made me cry about linguistics, somehow.”' },
        { trait: 'Watches with company', evidence: 'Half your films were watched with Sam or Priya.' },
    ],
    runnerUp: {
        characterName: 'Cobb',
        movieTmdbId: 27205,
        reason: 'You keep returning to the same puzzle, hoping it ends differently.',
    },
};
