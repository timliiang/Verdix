package io.github.timliiang.ai.context;

import io.github.timliiang.review.Review;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;

import java.util.Collection;
import java.util.List;

// The reads the AI features need, kept in the ai package rather than added to ReviewRepository:
// they exist only to build prompts, and their shapes (rows with private fields like watchedWith)
// should not become part of the review API by accident.
//
// Extends Repository, the empty marker, rather than JpaRepository: this interface only reads, so
// it gets no save/delete methods to misuse. Every query is a constructor projection (no entities
// loaded, nothing dirty-checked).
public interface AiDataRepository extends Repository<Review, Long> {

    // One row per ranked film with its latest watch, in no particular order (TasteDataLoader sorts
    // by tier, then position: tier is stored as text, so SQL would order it alphabetically).
    @Query("""
            select new io.github.timliiang.ai.context.RankedEntryRow(
                r.id, m.id, m.tmdbId, m.title, m.releaseYear, m.posterPath,
                r.tier, r.tierPosition, r.score,
                w.reviewText, w.watchedDate, w.platform, w.watchedWith, w.tags, w.viewingNumber, r.createdAt)
            from Review r
              join Movie m on m.id = r.movieId
              join ReviewWatch w on w.reviewId = r.id
            where r.userId = :userId
              and w.viewingNumber = (select max(w2.viewingNumber) from ReviewWatch w2 where w2.reviewId = r.id)""")
    List<RankedEntryRow> findEntries(Long userId);

    // Every viewing the member logged, rewatches included: the raw material for habit stats
    // (how often in a theater, with whom, how many rewatches) and for "what happened this month".
    @Query("""
            select new io.github.timliiang.ai.context.WatchRow(
                w.reviewId, r.movieId, w.viewingNumber, w.watchedDate, w.createdAt,
                w.platform, w.watchedWith, w.tags)
            from ReviewWatch w join Review r on r.id = w.reviewId
            where r.userId = :userId""")
    List<WatchRow> findWatches(Long userId);

    // Genres for a set of films. A separate query because genres are an element collection, which
    // a constructor projection can't select as a list.
    @Query("""
            select new io.github.timliiang.ai.context.GenreRow(m.id, g)
            from Movie m join m.genres g
            where m.id in :movieIds""")
    List<GenreRow> findGenres(Collection<Long> movieIds);

    // What everyone else scored these films: the "crowd" the taste roast compares against. The
    // member's own review is excluded, or it would pull the average toward their own score.
    @Query("""
            select new io.github.timliiang.ai.context.CrowdScore(r.movieId, avg(r.score), count(r))
            from Review r
            where r.movieId in :movieIds and r.userId <> :userId
            group by r.movieId""")
    List<CrowdScore> findCrowdScores(Collection<Long> movieIds, Long userId);
}
