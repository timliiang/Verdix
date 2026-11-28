package io.github.timliiang.review;

// The three first answers to "how was it?", Beli-style. Each tier owns one slice of the 0-10 scale
// and the slices never overlap, so every "liked" film outscores every "fine" one, whatever the
// head-to-heads said inside each tier.
//
// Declared best first: ordinal() is the tier's rank (LIKED = 0), which ReviewService uses to count
// the films above a tier for the member's overall rank.
//
// Bounds are in tenths (67 = 6.7) so the score math is integer arithmetic. With doubles, a midpoint
// like (6.7 + 10.0) / 2 is 8.349999..., which rounds the "wrong" way; tenths make 83.5 exact, and
// the frontend's copy of this formula (lib/reviewOptions.ts) rounds it the same way.
public enum ReviewTier {

    LIKED(67, 100),
    FINE(34, 66),
    DISLIKED(0, 33);

    private final int lowTenths;
    private final int highTenths;

    ReviewTier(int lowTenths, int highTenths) {
        this.lowTenths = lowTenths;
        this.highTenths = highTenths;
    }

    // The score of the film at index (0 = best) in a tier holding size films.
    //
    // Spread evenly from the top of the slice to the bottom, so the best film overall reaches 10.0
    // and the worst 0.0. A tier's only film sits in the middle of the slice: we know which tier it
    // belongs to, but not yet whether it is the best or worst of its kind.
    //
    // Measured up from the bottom of the slice (low + a rounded share) rather than down from the
    // top (high - a rounded share), so every halfway point rounds up, exactly like the one-film
    // midpoint: the middle of three LIKED films is 8.4, the same as a lone one, not 8.3.
    //
    // Neighbours can round to the same score once a tier has more films than its slice has tenths
    // (34 in LIKED); their order still lives in tierPosition, which every sort uses as a tiebreaker.
    public double scoreAt(int index, int size) {
        if (size < 1 || index < 0 || index >= size)
            throw new IllegalArgumentException("index " + index + " is outside a tier of " + size);
        long tenths = size == 1
                ? Math.round((lowTenths + highTenths) / 2.0)
                : lowTenths + Math.round((double) (highTenths - lowTenths) * (size - 1 - index) / (size - 1));
        return tenths / 10.0;
    }
}
