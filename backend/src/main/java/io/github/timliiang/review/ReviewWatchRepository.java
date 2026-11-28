package io.github.timliiang.review;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface ReviewWatchRepository extends JpaRepository<ReviewWatch, Long> {

    // A review's watches, latest first: index 0 is the current one.
    List<ReviewWatch> findByReviewIdOrderByViewingNumberDesc(Long reviewId);

    // Bulk deletes, straight in the database (no entities loaded). Both need the caller's
    // transaction: ReviewService.deleteReview and SettingsService's account deletion.
    @Modifying
    @Query("delete from ReviewWatch w where w.reviewId = :reviewId")
    void deleteByReviewId(Long reviewId);

    @Modifying
    @Query("delete from ReviewWatch w where w.reviewId in (select r.id from Review r where r.userId = :userId)")
    int deleteAllOfUser(Long userId);
}
