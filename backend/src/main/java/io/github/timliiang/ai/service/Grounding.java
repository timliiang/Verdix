package io.github.timliiang.ai.service;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Stream;

// Checks that an answer only refers to what we sent. The model is told to use only ids from the
// context, but "told" isn't "guaranteed": a model can produce a plausible-looking tmdb id from
// memory. So every id in an answer is checked here, in Java, against the exact set that went into
// the prompt. An unknown id means the answer isn't grounded; AiGateway then asks once more.
//
// Each check returns the problem as text, or empty. Problems are written for the model to read on
// the retry, so they say what was wrong and what to do instead.
public final class Grounding {

    private Grounding() {}

    public static Optional<String> idsWithin(String field, Collection<Long> ids, Set<Long> allowed, String allowedName) {
        return ids.stream()
                .filter(id -> id == null || !allowed.contains(id))
                .findFirst()
                .map(bad -> field + " was " + bad + ", which is not a tmdb id from " + allowedName);
    }

    public static Optional<String> notBlank(String field, String value) {
        return value == null || value.isBlank() ? Optional.of(field + " was empty") : Optional.empty();
    }

    public static Optional<String> sizeBetween(String field, List<?> list, int min, int max) {
        int size = list == null ? 0 : list.size();
        return size < min || size > max
                ? Optional.of(field + " had " + size + " items; it needs " + (min == max ? min : min + " to " + max))
                : Optional.empty();
    }

    // The first problem among several checks, run in order. Suppliers, so later checks (which may
    // assume earlier ones passed, e.g. "the list is not null") only run when needed.
    @SafeVarargs
    public static Optional<String> first(Supplier<Optional<String>>... checks) {
        return Stream.of(checks).map(Supplier::get).flatMap(Optional::stream).findFirst();
    }
}
