import axios from 'axios';

// What went wrong with an AI request, in the terms the screens care about. The general
// parseApiError (apiError.ts) maps 422 and 429 to "unknown"; here they are the two most common
// answers, each with its own screen:
//   not-enough-data  422: too few ranked films for this feature. The backend's message says how many.
//   rate-limited     429: too many AI requests this hour. retryAfterSeconds from Retry-After.
//   not-found        404: the film isn't on the member's ranked list (rank explanation).
//   forbidden        403: a movie night guest they can't see.
//   unavailable      502/503/5xx, or an answer that failed our schema: our side, worth a retry.
//   network          no response at all.
export type AiErrorKind = 'not-enough-data' | 'rate-limited' | 'not-found' | 'forbidden' | 'unavailable' | 'network' | 'invalid';

export class AiRequestError extends Error {
    readonly kind: AiErrorKind;
    readonly retryAfterSeconds: number | null;
    // The backend's own wording, kept only for 4xx answers it wrote for people (422's "You need
    // at least 5 ranked films"). 5xx text is never shown.
    readonly serverMessage: string | null;

    constructor(kind: AiErrorKind, serverMessage: string | null = null, retryAfterSeconds: number | null = null) {
        super(`AI request failed: ${kind}`);
        this.name = 'AiRequestError';
        this.kind = kind;
        this.serverMessage = serverMessage;
        this.retryAfterSeconds = retryAfterSeconds;
    }
}

function messageOf(body: unknown): string | null {
    if (typeof body !== 'object' || body === null) return null;
    const record = body as Record<string, unknown>;
    const text = record.error ?? record.message;
    return typeof text === 'string' && text.trim() ? text : null;
}

// Retry-After is either seconds ("120") or an HTTP date; the backend sends seconds, but both are legal.
function retryAfterOf(header: unknown): number | null {
    if (typeof header !== 'string' || !header.trim()) return null;
    const seconds = Number(header);
    if (Number.isFinite(seconds)) return Math.max(0, Math.ceil(seconds));
    const at = Date.parse(header);
    return Number.isNaN(at) ? null : Math.max(0, Math.ceil((at - Date.now()) / 1000));
}

export function toAiError(err: unknown): AiRequestError {
    if (err instanceof AiRequestError) return err;
    if (!axios.isAxiosError(err)) return new AiRequestError('unavailable');
    if (!err.response) return new AiRequestError('network');
    const { status, data, headers } = err.response;
    if (status === 422) return new AiRequestError('not-enough-data', messageOf(data));
    if (status === 429) return new AiRequestError('rate-limited', null, retryAfterOf(headers['retry-after']));
    if (status === 404) return new AiRequestError('not-found', messageOf(data));
    if (status === 403) return new AiRequestError('forbidden', messageOf(data));
    if (status === 400) return new AiRequestError('invalid', messageOf(data));
    return new AiRequestError('unavailable');
}

// TanStack Query retry rule for AI reads. These calls are slow and cost real money, and the
// backend already retries the model once itself, so the client only repeats a request that never
// arrived. 422 and 429 in particular would fail identically (and a 429 retry burns the quota).
export function retryAiRead(failureCount: number, error: unknown): boolean {
    return failureCount < 1 && error instanceof AiRequestError && error.kind === 'network';
}
