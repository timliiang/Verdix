package io.github.timliiang.review;

import io.github.timliiang.review.dto.MovieReviewResponse;
import io.github.timliiang.review.dto.MyReviewResponse;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;
import java.util.Optional;

public interface ReviewRepository extends JpaRepository<Review, Long> {
    Page<Review> findByUserId(Long userId, Pageable pageable);
    Page<Review> findByMovieId(Long movieId, Pageable pageable);
    boolean existsByUserIdAndMovieId(Long userId, Long movieId);
    Optional<Review> findByUserIdAndMovieId(Long userId, Long movieId);

    // Just the scores, for the film's rating summary: one small column instead of whole entities.
    @Query("select r.rating from Review r where r.movieId = :movieId")
    List<Integer> findRatingsByMovieId(Long movieId);

    // Review rows joined to their author, projected into the public DTO in the query itself (a JPQL
    // "constructor expression"), so no entity is loaded and nothing private leaves the database.
    // Review stores userId as a plain column rather than a @ManyToOne, hence the explicit join on.
    // The count query is given separately: Spring cannot derive a count from a constructor select.
    //
    // Authors who chose "Hide from film pages" are anonymised here, in the query, so their name and
    // photo never leave the database for this page. The exception is the author reading their own
    // review (viewerId; -1 for signed-out readers, matching nobody), who still sees it as theirs.
    // "= true" rather than a bare boolean: the column is nullable, and null must mean "not hidden".
    @Query(value = """
            select new io.github.timliiang.review.dto.MovieReviewResponse(
                r.id,
                case when u.hideFromFilmPages = true and u.id <> :viewerId then null else u.username end,
                case when u.hideFromFilmPages = true and u.id <> :viewerId then null else u.displayName end,
                case when u.hideFromFilmPages = true and u.id <> :viewerId then null else u.imageUrl end,
                r.rating, r.reviewText, r.watchedDate, r.createdAt)
            from Review r join User u on u.id = r.userId
            where r.movieId = :movieId""",
            countQuery = "select count(r) from Review r where r.movieId = :movieId")
    Page<MovieReviewResponse> findPublicByMovieId(Long movieId, Long viewerId, Pageable pageable);

    // One member's reviews joined to their films, for "Your reviews" and profile pages. The order
    // comes from the Pageable (MyReviewSort), which may name either alias: r for the review, m for
    // the film.
    //
    // Optional filters use the "(:param is null or ...)" idiom: one fixed query whose conditions
    // switch themselves off when their parameter is null, instead of string-building JPQL per
    // combination. The score range is never null (ReviewFilter defaults it to 1-10), so it is a
    // plain between. A film with no release year can never match a decade, which is what you'd
    // expect: "1990s" means films known to be from the 1990s.
    //
    // The count query repeats the join and filters: the page's total must count the same rows.
    @Query(value = """
            select new io.github.timliiang.review.dto.MyReviewResponse(
                r.id, m.tmdbId, m.title, m.releaseYear, m.posterPath,
                r.rating, r.reviewText, r.watchedDate, r.createdAt)
            from Review r join Movie m on m.id = r.movieId
            where r.userId = :userId
              and (:genre is null or :genre member of m.genres)
              and r.rating between :minRating and :maxRating
              and (:fromYear is null or m.releaseYear >= :fromYear)
              and (:toYear is null or m.releaseYear < :toYear)""",
            countQuery = """
            select count(r)
            from Review r join Movie m on m.id = r.movieId
            where r.userId = :userId
              and (:genre is null or :genre member of m.genres)
              and r.rating between :minRating and :maxRating
              and (:fromYear is null or m.releaseYear >= :fromYear)
              and (:toYear is null or m.releaseYear < :toYear)""")
    Page<MyReviewResponse> findWithFilm(Long userId, String genre, int minRating, int maxRating,
                                        Integer fromYear, Integer toYear, Pageable pageable);

    // A single review with its film, for the profile's favourite. Empty if the member never
    // reviewed that film (or the review was deleted).
    @Query("""
            select new io.github.timliiang.review.dto.MyReviewResponse(
                r.id, m.tmdbId, m.title, m.releaseYear, m.posterPath,
                r.rating, r.reviewText, r.watchedDate, r.createdAt)
            from Review r join Movie m on m.id = r.movieId
            where r.userId = :userId and r.movieId = :movieId""")
    Optional<MyReviewResponse> findOneWithFilm(Long userId, Long movieId);

    // --- Profile stats. Each is one aggregate query: the database counts, Java never loads rows. ---

    long countByUserId(Long userId);

    // Null when the member has no reviews (avg over zero rows is SQL NULL, not 0).
    @Query("select avg(r.rating) from Review r where r.userId = :userId")
    Double averageRatingByUserId(Long userId);

    // How many of the member's reviews fall in each genre. A film is in several genres, so these
    // counts add up to more than the review count. "join m.genres g" walks the element collection
    // (the movie_genres table), one row per film-genre pair.
    @Query("""
            select new io.github.timliiang.profile.dto.GenreCount(g, count(r))
            from Review r join Movie m on m.id = r.movieId join m.genres g
            where r.userId = :userId
            group by g""")
    List<io.github.timliiang.profile.dto.GenreCount> countGenresByUserId(Long userId);

    // Release years of the member's reviewed films (null years left out), for the decade filter.
    @Query("""
            select distinct m.releaseYear
            from Review r join Movie m on m.id = r.movieId
            where r.userId = :userId and m.releaseYear is not null""")
    List<Integer> findReleaseYearsByUserId(Long userId);

    // Account deletion: all of a member's reviews in one statement, not one DELETE per row.
    @Modifying
    @Query("delete from Review r where r.userId = :userId")
    int deleteAllOfUser(Long userId);

    // A favourite must be a film the member reviewed, so deleting that review un-pins it. A bulk
    // JPQL update: it runs straight in the database (no User entity loaded) and needs the caller's
    // transaction (ReviewService.deleteReview is @Transactional).
    @Modifying
    @Query("""
            update User u set u.favouriteMovieId = null
            where u.id = :userId and u.favouriteMovieId = :movieId""")
    void clearFavouriteIfMatches(Long userId, Long movieId);
}
