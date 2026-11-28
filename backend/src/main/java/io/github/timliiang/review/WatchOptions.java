package io.github.timliiang.review;

import java.util.List;
import java.util.Set;

// The fixed choices for a watch's platform and tags, as stable slugs. The frontend owns the
// display labels (frontend/src/lib/reviewOptions.ts, which must list the same slugs); the API and
// the database only ever see slugs, so a label can be reworded without touching stored data.
//
// A whitelist rather than free text: dropdowns are the UI, and validating here means a hand-made
// request can't store a value the UI has no label for.
public final class WatchOptions {

    private WatchOptions() {}

    public static final int MAX_TAGS = 5;

    public static final Set<String> PLATFORMS = Set.of(
            "theater", "netflix", "prime-video", "disney-plus", "max", "hulu", "apple-tv",
            "paramount-plus", "peacock", "mubi", "criterion", "youtube", "rent-buy",
            "physical-media", "tv", "plane", "other");

    public static final List<String> TAGS = List.of(
            "mind-bending", "tearjerker", "feel-good", "edge-of-seat", "comfort-watch",
            "visually-stunning", "great-soundtrack", "slow-burn", "funny", "scary",
            "thought-provoking", "hidden-gem", "overrated", "underrated", "rewatchable",
            "date-night", "family-friendly", "fell-asleep");
}
