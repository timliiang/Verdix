package io.github.timliiang.ai.context;

import lombok.AllArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;

// Reads a member's ranked list and watch history in three queries (entries, genres, watches) and
// puts them in ranked order. Feature services call this once per request and slice the result.
@Service
@AllArgsConstructor
public class TasteDataLoader {

    // Best first: tier (LIKED, FINE, DISLIKED, the enum's declared order), then the member's own
    // order within it. reviewId only breaks a tie that ReviewService's renumbering would also fix.
    private static final Comparator<RankedEntryRow> RANKED_ORDER = Comparator
            .comparing((RankedEntryRow r) -> r.tier().ordinal())
            .thenComparingInt(RankedEntryRow::tierPosition)
            .thenComparing(RankedEntryRow::reviewId);

    private final AiDataRepository data;

    // readOnly: one consistent snapshot for the three reads (a review deleted halfway can't leave
    // a watch pointing at a film the list no longer has), and no dirty-checking.
    @Transactional(readOnly = true)
    public UserTaste load(Long userId) {
        List<RankedEntryRow> rows = new ArrayList<>(data.findEntries(userId));
        rows.sort(RANKED_ORDER);

        Map<Long, List<String>> genres = rows.isEmpty() ? Map.of()
                : data.findGenres(rows.stream().map(RankedEntryRow::movieId).toList()).stream()
                        .collect(Collectors.groupingBy(GenreRow::movieId,
                                Collectors.mapping(GenreRow::genre, Collectors.toList())));

        List<RankedEntry> entries = new ArrayList<>(rows.size());
        for (int i = 0; i < rows.size(); i++) {
            RankedEntryRow row = rows.get(i);
            entries.add(RankedEntry.of(i + 1, row, genres.getOrDefault(row.movieId(), List.of())));
        }
        return new UserTaste(userId, List.copyOf(entries), List.copyOf(data.findWatches(userId)));
    }

    // Other members' average for each film, keyed by movie id. Films nobody else reviewed are absent.
    @Transactional(readOnly = true)
    public Map<Long, CrowdScore> crowdScores(Collection<Long> movieIds, Long userId) {
        if (movieIds.isEmpty()) return Map.of();
        return data.findCrowdScores(movieIds, userId).stream()
                .collect(Collectors.toMap(CrowdScore::movieId, Function.identity()));
    }
}
