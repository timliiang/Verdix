package io.github.timliiang.review;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

// One viewing of a film by the member who reviewed it: the diary entry. Creating a review writes
// the first one; each re-review appends another; Edit changes only the latest.
//
// viewingNumber counts viewings, not entries: someone logging a film they have already seen three
// times starts at 3, and their next re-review is 4. The latest entry (highest viewingNumber) is the
// review's "current" text, shown on the film page and in lists.
//
// reviewId is a plain column, not a @ManyToOne, like Review.userId: the queries join explicitly,
// and nothing ever needs a Review object loaded just to reach its watches.
@Entity
@Table(name = "review_watches",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_review_watches_viewing", columnNames = {"reviewId", "viewingNumber"}))
@Data
public class ReviewWatch {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long reviewId;

    @Column(nullable = false)
    private int viewingNumber;

    // Optional: null when the member didn't say when they watched it.
    private LocalDate watchedDate;

    // A slug from WatchOptions.PLATFORMS, or null.
    @Column(length = 32)
    private String platform;

    // Free text ("Sam and Priya"). Private: only the author ever sees it.
    @Column(length = 100)
    private String watchedWith;

    // "" for a score with no words, never null.
    @Column(columnDefinition = "TEXT", nullable = false)
    private String reviewText = "";

    // Slugs from WatchOptions.TAGS, stored as one "slug,slug" column (TagListConverter).
    @Convert(converter = TagListConverter.class)
    @Column(length = 400)
    private List<String> tags = new ArrayList<>();

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    public void onCreate() {
        this.createdAt = LocalDateTime.now();
    }
}
