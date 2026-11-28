package io.github.timliiang.ai.context;

import io.github.timliiang.movie.MovieFacts;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

// Turns database rows into the prompt's user message: compact, tagged plain text.
//
//   <ranked_list>
//   #1 | tmdb:157336 | Interstellar (2014) | Sci-Fi, Drama | liked it, 9.2/10 | watched 2026-10-03 | in a theater | with: Sam | first watch | tags: great soundtrack
//     <review>Score carried the whole third act.</review>
//   </ranked_list>
//
// Why this shape and not JSON:
//   - Tokens. One pipe-separated line per film is roughly half the tokens of the same film as JSON
//     (no repeated keys, quotes or braces), and a prompt is billed and slowed per token.
//   - Tags separate kinds of data ("these are the candidates", "this is review text") in a form
//     models are trained to respect, and the shared rules can name them (<review>).
//   - Every field is optional: anything null or empty is left out entirely, never written as
//     "null" or "unknown", which a model might repeat as if it were a fact.
//
// Pure formatting: no repositories, no clock, no randomness. The same input always gives the same
// text, which is what makes the cache's context hash meaningful.
@Component
public class PromptContextBuilder {

    // How much of each film to write.
    public record EntryFormat(boolean watchFacts, boolean companions, boolean tags, int reviewChars) {
        // Rank, title, genres, verdict. For long reference lists ("their top 15").
        public static final EntryFormat COMPACT = new EntryFormat(false, false, false, 0);
        // Compact plus tags.
        public static final EntryFormat TAGGED = new EntryFormat(false, false, true, 0);
        // Everything, with the review text.
        public static final EntryFormat FULL = new EntryFormat(true, true, true, 400);
        // Everything, with a short review snippet.
        public static final EntryFormat SNIPPET = new EntryFormat(true, true, true, 120);
        // For a list shown to a model on behalf of someone else (movie night): watch facts and tags,
        // but not who they watched with (private to its author) and not their review text.
        public static final EntryFormat SHARED = new EntryFormat(true, false, true, 0);
    }

    // How to read everything below. Sent first in every context.
    public String legend() {
        return """
                <about>
                Each film line: #overall rank (1 = their favourite) | tmdb id | title (year) | genres | how they felt and their score out of 10 | watch details | tags.
                Every film sits in one of three tiers: "liked it" (scores 6.7-10.0), "it was fine" (3.4-6.6), "didn't like it" (0.0-3.3). Ranks come from head-to-head picks within each tier.
                Missing details were simply not recorded; don't guess them.
                </about>
                """;
    }

    public String rankedList(String tag, List<RankedEntry> entries, EntryFormat format) {
        if (entries.isEmpty()) return "";
        StringBuilder out = new StringBuilder("<").append(tag).append(">\n");
        for (RankedEntry e : entries) out.append(entryLines(e, format));
        return out.append("</").append(tag).append(">\n").toString();
    }

    String entryLines(RankedEntry e, EntryFormat format) {
        List<String> parts = new ArrayList<>();
        parts.add("#" + e.rank());
        parts.add("tmdb:" + e.tmdbId());
        parts.add(PromptText.clean(e.title(), 120) + (e.releaseYear() != null ? " (" + e.releaseYear() + ")" : ""));
        if (!e.genres().isEmpty()) parts.add(String.join(", ", e.genres()));
        parts.add(PromptText.tierLabel(e.tier()) + ", " + PromptText.score(e.score()) + "/10");
        if (format.watchFacts()) {
            if (e.watchedDate() != null) parts.add("watched " + e.watchedDate());
            if (e.platform() != null && !e.platform().isBlank()) parts.add(PromptText.platformLabel(e.platform()));
            if (format.companions() && e.watchedWith() != null && !e.watchedWith().isBlank()) {
                parts.add("with: " + PromptText.clean(e.watchedWith(), 60));
            }
            parts.add(e.viewingNumber() <= 1 ? "first watch" : "rewatch (" + PromptText.ordinal(e.viewingNumber()) + " viewing)");
        }
        if (format.tags() && !e.tags().isEmpty()) {
            parts.add("tags: " + String.join(", ", e.tags().stream().map(PromptText::slugLabel).toList()));
        }
        String line = String.join(" | ", parts) + "\n";

        String review = format.reviewChars() > 0 ? PromptText.clean(e.reviewText(), format.reviewChars()) : "";
        return review.isEmpty() ? line : line + "  <review>" + review + "</review>\n";
    }

    // Computed facts, one "key: value" per line. Null or blank values are skipped, so a caller can
    // put an optional stat in unconditionally. Insertion order is kept (pass a LinkedHashMap).
    public String facts(String tag, Map<String, ?> facts) {
        StringBuilder out = new StringBuilder("<").append(tag).append(">\n");
        boolean any = false;
        for (Map.Entry<String, ?> f : facts.entrySet()) {
            if (f.getValue() == null || f.getValue().toString().isBlank()) continue;
            out.append(f.getKey()).append(": ").append(f.getValue()).append('\n');
            any = true;
        }
        return any ? out.append("</").append(tag).append(">\n").toString() : "";
    }

    // A film from the catalogue (not necessarily on the member's list), with its synopsis. TMDB text
    // is third-party content, so it is cleaned like a review.
    public String film(String tag, MovieFacts film, RankedEntry theirEntry) {
        StringBuilder out = new StringBuilder("<").append(tag).append(">\n").append(catalogueLine(film, 600));
        if (theirEntry != null) {
            out.append("their entry: ").append(entryLines(theirEntry, EntryFormat.FULL));
        } else {
            out.append("not on their list yet (this is the film being ranked)\n");
        }
        return out.append("</").append(tag).append(">\n").toString();
    }

    // The movie-night candidates: one line each, synopsis cut to a single short sentence.
    public String candidates(List<MovieFacts> films) {
        StringBuilder out = new StringBuilder("<candidates>\n");
        for (MovieFacts f : films) out.append(catalogueLine(f, 140));
        return out.append("</candidates>\n").toString();
    }

    // A free-standing block of already-formatted text, wrapped in a tag (with attributes, if given).
    public String section(String openTag, String body) {
        String name = openTag.split(" ", 2)[0];
        return "<" + openTag + ">\n" + body + (body.endsWith("\n") ? "" : "\n") + "</" + name + ">\n";
    }

    private String catalogueLine(MovieFacts f, int overviewChars) {
        List<String> parts = new ArrayList<>();
        parts.add("tmdb:" + f.tmdbId());
        parts.add(PromptText.clean(f.title(), 120) + (f.releaseYear() != null ? " (" + f.releaseYear() + ")" : ""));
        if (f.genres() != null && !f.genres().isEmpty()) parts.add(String.join(", ", f.genres()));
        if (f.runtime() != null) parts.add(f.runtime() + " min");
        String overview = PromptText.clean(f.overview(), overviewChars);
        if (!overview.isEmpty()) parts.add(overview);
        return String.join(" | ", parts) + "\n";
    }
}
