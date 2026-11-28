// Query keys are arrays, and invalidation matches by prefix: invalidating ["movie", 550] refreshes
// both ["movie", 550, "details", "GB"] and ["movie", 550, "reviews"]. So everything about one film
// lives under one prefix, and a review write refreshes exactly that film's score and list.
// Search results: the first page alone (nav dropdown) and the paged list (/search) are separate
// keys because one is a plain query and the other an infinite query, which cache different shapes.
export const searchKeys = {
    preview: (text: string) => ['search', text, 'preview'] as const,
    pages: (text: string) => ['search', text, 'pages'] as const,
};

// The signed-in member's review list (/reviews). Keyed by username so another account never sees a
// cached list, and by sort because each order is a different set of pages.
export const myReviewKeys = {
    all: ['my-reviews'] as const,
    list: (username: string, sort: string) => ['my-reviews', username, sort] as const,
};

// One tier of the signed-in member's ranked list, for the head-to-heads. Every review write changes
// some tier, so writes invalidate the whole prefix.
export const rankingKeys = {
    all: ['ranking'] as const,
    tier: (username: string, tier: string) => ['ranking', username, tier] as const,
};

export const movieKeys = {
    // Every film at once: a review write can rescore other films in the member's tier.
    everyFilm: ['movie'] as const,
    all: (tmdbId: number) => ['movie', tmdbId] as const,
    details: (tmdbId: number, region: string) => ['movie', tmdbId, 'details', region] as const,
    reviews: (tmdbId: number) => ['movie', tmdbId, 'reviews'] as const,
    // The signed-in member's own review. Keyed by username too, so signing in as someone else never
    // shows the previous account's cached review. Still under ['movie', id], so writes refresh it.
    mine: (tmdbId: number, username: string) => ['movie', tmdbId, 'mine', username] as const,
};

// Member profiles (/u/:username). The profile and its review list share the ['profile', name]
// prefix, so one invalidation (after a photo or favourite change) refreshes both. Each filter
// combination is its own set of pages, hence the query object in the list key.
export const profileKeys = {
    all: ['profile'] as const,
    detail: (username: string) => ['profile', username] as const,
    reviews: (username: string, query: object) => ['profile', username, 'reviews', query] as const,
};

// The signed-in member's own account (avatar for the nav). Keyed by username like myReviewKeys.
export const meKeys = {
    detail: (username: string) => ['me', username] as const,
};

// The signed-in member's settings (/settings). Keyed by username like meKeys, so a different
// account never sees the previous one's email.
export const settingsKeys = {
    detail: (username: string) => ['settings', username] as const,
};

// AI answers (/api/ai/*), keyed by username like myReviewKeys so another account on the same
// browser never sees a cached roast. Everything under ['ai', name], so a review write can
// invalidate the lot: every one of these is computed from the member's ranked list.
export const aiKeys = {
    all: ['ai'] as const,
    roast: (username: string, period: string) => ['ai', username, 'roast', period] as const,
    explanation: (username: string, tmdbId: number) => ['ai', username, 'explain', tmdbId] as const,
    character: (username: string) => ['ai', username, 'character'] as const,
};
