package io.github.timliiang.ai.context;

import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.function.Predicate;
import java.util.stream.Collectors;

// "The backend does the math, the model does the words." Every number a prompt states is computed
// here, in plain Java, and handed to the model as a finished fact ("Drama: 6 of 9 films (67%)").
//
// Why: language models are unreliable at counting and arithmetic over long lists, and a wrong
// number in a "Wrapped" slide is the kind of mistake people screenshot. Pure static functions over
// lists, so each one is trivially unit-testable without a database or a model.
public final class TasteStats {

    private TasteStats() {}

    // A label and how often it occurs.
    public record Count(String label, long count) {}

    // Most common first; ties alphabetically, so the same data always gives the same order (and
    // the same prompt text, which keeps the cache hash stable).
    private static final Comparator<Count> MOST_FIRST =
            Comparator.comparingLong(Count::count).reversed().thenComparing(Count::label);

    public static List<Count> genres(Collection<RankedEntry> entries) {
        return ranked(entries.stream().flatMap(e -> e.genres().stream()).toList(), Function.identity());
    }

    public static List<Count> entryTags(Collection<RankedEntry> entries) {
        return ranked(entries.stream().flatMap(e -> e.tags().stream()).toList(), PromptText::slugLabel);
    }

    public static List<Count> watchTags(Collection<WatchRow> watches) {
        return ranked(watches.stream().flatMap(w -> w.tags() == null ? java.util.stream.Stream.<String>empty() : w.tags().stream()).toList(),
                PromptText::slugLabel);
    }

    public static List<Count> platforms(Collection<WatchRow> watches) {
        return ranked(watches.stream().map(WatchRow::platform).filter(p -> p != null && !p.isBlank()).toList(),
                PromptText::platformLabel);
    }

    // Who they watch with most. "Sam", "sam " and "SAM" are one person; the first spelling seen is
    // the one shown. Free text, so "Sam and Priya" stays one entry rather than being split.
    public static Optional<Count> topCompanion(Collection<WatchRow> watches) {
        Map<String, String> display = new LinkedHashMap<>();
        Map<String, Long> counts = new LinkedHashMap<>();
        for (WatchRow w : watches) {
            if (!w.hasCompany()) continue;
            String shown = w.watchedWith().strip();
            String key = shown.toLowerCase(Locale.ROOT);
            display.putIfAbsent(key, shown);
            counts.merge(key, 1L, Long::sum);
        }
        return counts.entrySet().stream()
                .map(e -> new Count(display.get(e.getKey()), e.getValue()))
                .min(MOST_FIRST);
    }

    public static long count(Collection<WatchRow> watches, Predicate<WatchRow> test) {
        return watches.stream().filter(test).count();
    }

    // Whole-number percentage, rounded half up; 0 when there is nothing to divide by.
    public static int percent(long part, long whole) {
        return whole == 0 ? 0 : (int) Math.round(part * 100.0 / whole);
    }

    // "3 of 12 (25%)": the form every share takes in a prompt, so the model has both the raw counts
    // and the percentage and never has to derive one from the other.
    public static String share(long part, long whole) {
        return part + " of " + whole + " (" + percent(part, whole) + "%)";
    }

    // "slow burn ×4, great soundtrack ×3", the first n.
    public static String list(List<Count> counts, int n) {
        return counts.stream().limit(n).map(c -> c.label() + " ×" + c.count()).collect(Collectors.joining(", "));
    }

    public static double average(Collection<RankedEntry> entries) {
        return entries.stream().mapToDouble(RankedEntry::score).average().orElse(0);
    }

    private static <T> List<Count> ranked(List<T> items, Function<T, String> label) {
        return items.stream()
                .collect(Collectors.groupingBy(label, LinkedHashMap::new, Collectors.counting()))
                .entrySet().stream()
                .map(e -> new Count(e.getKey(), e.getValue()))
                .sorted(MOST_FIRST)
                .toList();
    }
}
