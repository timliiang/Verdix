package io.github.timliiang.review;

import io.github.timliiang.common.exception.BadRequestException;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.JpaSort;

import java.util.Arrays;
import java.util.stream.Collectors;

// The orders "Your reviews" offers, as a whitelist. The client sends a public name (?sort=title);
// each maps to an exact ORDER BY. Not Spring's generic ?sort=property,dir: that lets a client sort
// on any entity field, including ones never meant to be offered, and couples the URL to the schema.
//
// JpaSort.unsafe because the orders name query aliases (r = Review, m = Movie, w = latest watch)
// and expressions; "unsafe" only means Spring doesn't check them against the entity. They are
// constants here, never client input, so nothing from the request reaches the query text.
//
// Every order ends in r.id: paging by offset needs a total order. Without a final unique key, two
// reviews with the same score could swap between page 1 and page 2, so one repeats and one is lost.
public enum MyReviewSort {

    // The ranked list itself. Score alone is not enough: neighbours in a big tier can round to the
    // same score, and tierPosition is the member's real order. Score first still works across
    // tiers, because tier slices never overlap (every LIKED score is above every FINE one).
    RATING_DESC("rating-desc", JpaSort.unsafe(Sort.Direction.DESC, "r.score")
            .andUnsafe(Sort.Direction.ASC, "r.tierPosition")
            .andUnsafe(Sort.Direction.DESC, "r.id")),
    RATING_ASC("rating-asc", JpaSort.unsafe(Sort.Direction.ASC, "r.score")
            .andUnsafe(Sort.Direction.DESC, "r.tierPosition")
            .andUnsafe(Sort.Direction.DESC, "r.id")),
    NEWEST("newest", JpaSort.unsafe(Sort.Direction.DESC, "r.createdAt", "r.id")),
    OLDEST("oldest", JpaSort.unsafe(Sort.Direction.ASC, "r.createdAt", "r.id")),
    // The latest watch's date, undated reviews last. Spelled out as a CASE rather than NULLS LAST:
    // databases disagree on where NULL sorts by default (Postgres puts it first in DESC, H2 last),
    // and the CASE says the same thing on both without relying on NULLS LAST support for an
    // unsafe (expression) order. The parentheses matter: Spring Data treats an order with none as a
    // property path and would prefix it with an alias ("r.case when ..."), which isn't JPQL.
    WATCHED("watched", JpaSort.unsafe(Sort.Direction.ASC, "(case when w.watchedDate is null then 1 else 0 end)")
            .andUnsafe(Sort.Direction.DESC, "w.watchedDate", "r.createdAt", "r.id")),
    TITLE("title", JpaSort.unsafe(Sort.Direction.ASC, "lower(m.title)")
            .andUnsafe(Sort.Direction.DESC, "r.id"));

    public static final MyReviewSort DEFAULT = RATING_DESC;

    private final String param;
    private final Sort sort;

    MyReviewSort(String param, Sort sort) {
        this.param = param;
        this.sort = sort;
    }

    public Sort sort() {
        return sort;
    }

    public static MyReviewSort fromParam(String value) {
        return Arrays.stream(values())
                .filter(s -> s.param.equals(value))
                .findFirst()
                .orElseThrow(() -> new BadRequestException("Unknown sort. Use one of: " +
                        Arrays.stream(values()).map(s -> s.param).collect(Collectors.joining(", "))));
    }
}
