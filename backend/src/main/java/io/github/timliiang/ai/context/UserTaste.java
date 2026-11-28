package io.github.timliiang.ai.context;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

// A member's whole ranked list (best first) and every viewing they logged. The feature services take
// slices of it (top N, bottom N, a film's neighbours) so no prompt ever carries the full list: a
// member with 400 films would otherwise send 400 lines on every request.
public record UserTaste(Long userId, List<RankedEntry> entries, List<WatchRow> watches) {

    public int size() {
        return entries.size();
    }

    public List<RankedEntry> top(int n) {
        return entries.subList(0, Math.min(n, entries.size()));
    }

    // The n lowest, still in ranked order (worst last), and never overlapping top(keepClearOf):
    // with 12 films, top(10) and bottom(5, 10) give #1-10 and #11-12, not #8-12 twice over.
    public List<RankedEntry> bottom(int n, int keepClearOf) {
        int from = Math.max(Math.min(keepClearOf, entries.size()), entries.size() - n);
        return entries.subList(from, entries.size());
    }

    public Optional<RankedEntry> find(Long tmdbId) {
        return entries.stream().filter(e -> e.tmdbId().equals(tmdbId)).findFirst();
    }

    // Up to `count` films ranked directly above the entry, nearest last.
    public List<RankedEntry> above(RankedEntry entry, int count) {
        int i = entry.rank() - 1;
        return entries.subList(Math.max(0, i - count), i);
    }

    // Up to `count` films ranked directly below the entry, nearest first.
    public List<RankedEntry> below(RankedEntry entry, int count) {
        int i = entry.rank() - 1;
        return entries.subList(i + 1, Math.min(entries.size(), i + 1 + count));
    }

    public Set<Long> tmdbIds() {
        return entries.stream().map(RankedEntry::tmdbId).collect(Collectors.toSet());
    }
}
