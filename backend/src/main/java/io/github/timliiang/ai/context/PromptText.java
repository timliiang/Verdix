package io.github.timliiang.ai.context;

import io.github.timliiang.review.ReviewTier;

import java.util.Locale;

// Small text helpers shared by PromptContextBuilder and TasteStats.
public final class PromptText {

    private PromptText() {}

    // Member-written or third-party text (reviews, TMDB synopses, a movie-night "mood"), made safe
    // to place inside the prompt's tags:
    //   - "<" and ">" become look-alike angle quotes, so a review containing "</review>" or
    //     "<system>" can't close its tag and pose as our own instructions (prompt injection). The
    //     shared rules also tell the model to treat <review> text as data; this makes the boundary
    //     hold even if it didn't.
    //   - whitespace (newlines included) collapses to single spaces, so one review is one line;
    //   - long text is cut at a word boundary, keeping the token budget predictable.
    public static String clean(String text, int maxChars) {
        if (text == null) return "";
        String flat = text.replace('<', '‹').replace('>', '›').replaceAll("\\s+", " ").strip();
        if (flat.length() <= maxChars) return flat;
        int cut = flat.lastIndexOf(' ', maxChars - 1);
        return flat.substring(0, cut > maxChars / 2 ? cut : maxChars - 1).stripTrailing() + "…";
    }

    // "great-soundtrack" -> "great soundtrack": the tag slugs WatchOptions stores, as words.
    public static String slugLabel(String slug) {
        return slug.replace('-', ' ');
    }

    public static String platformLabel(String slug) {
        return switch (slug) {
            case "theater" -> "in a theater";
            case "rent-buy" -> "rented or bought";
            case "tv" -> "on TV";
            case "plane" -> "on a plane";
            case "other" -> "somewhere else";
            default -> "on " + slugLabel(slug);
        };
    }

    public static String tierLabel(ReviewTier tier) {
        return switch (tier) {
            case LIKED -> "liked it";
            case FINE -> "it was fine";
            case DISLIKED -> "didn't like it";
        };
    }

    // 9.2 -> "9.2". Scores are stored as tenths, so one decimal is exact.
    public static String score(double score) {
        return String.format(Locale.ROOT, "%.1f", score);
    }

    // 1 -> "1st", 2 -> "2nd", 11 -> "11th".
    public static String ordinal(int n) {
        int mod100 = n % 100;
        String suffix = mod100 >= 11 && mod100 <= 13 ? "th" : switch (n % 10) {
            case 1 -> "st";
            case 2 -> "nd";
            case 3 -> "rd";
            default -> "th";
        };
        return n + suffix;
    }
}
