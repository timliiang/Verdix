package io.github.timliiang.user;

import jakarta.persistence.*;
import lombok.Data;

import java.time.LocalDateTime;


@Entity
@Table(name = "users")
@Data
public class User {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, unique = true)
    private String username;

    @Column(nullable = false, unique = true)
    private String email;

    @Column(nullable = false)
    private String password;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "image_url", length = 1024)
    private String imageUrl;

    @Column(length = 255)
    private String bio;

    // The film the member pinned as their favourite: a movies.id, and always one they reviewed
    // (ProfileService checks on set; deleting that review clears it). Null when none is picked.
    // A plain id column, like Review.userId/movieId, rather than a @ManyToOne.
    @Column(name = "favourite_movie_id")
    private Long favouriteMovieId;

    // --- Settings (/settings). ---
    //
    // Every column below is nullable, and null means "the default", read through the helpers at
    // the bottom. That is deliberate: ddl-auto=update adds new columns to the existing users table,
    // and Postgres refuses ALTER TABLE ... ADD COLUMN ... NOT NULL on a table that already has rows
    // (the old rows would have no value). Wrapper types (Boolean, not boolean) keep them nullable.

    // A friendly name with spaces and capitals ("Tim Liang"), shown instead of the username where
    // people read it. The username stays the fixed handle in URLs and in the sign-in token.
    @Column(name = "display_name", length = 50)
    private String displayName;

    // ISO 3166 country code ("CA"). Null: guess from the browser's language settings.
    @Column(length = 2)
    private String country;

    // Appearance & accessibility, synced to the account so they follow the member between devices.
    @Column(length = 10)
    private String theme;            // system | light | dark
    @Column(name = "text_size", length = 10)
    private String textSize;         // default | large | larger
    @Column(name = "reduce_motion")
    private Boolean reduceMotion;
    @Column(name = "high_contrast")
    private Boolean highContrast;

    // Privacy & data.
    @Column(name = "profile_private")
    private Boolean profilePrivate;
    @Column(name = "hide_from_film_pages")
    private Boolean hideFromFilmPages;

    @PrePersist
    protected void onCreate() {
        this.createdAt = LocalDateTime.now();
    }

    // Null-safe reads of the settings columns: null (an account from before settings existed, or
    // a setting never touched) means the default.
    public boolean isProfilePrivate() {
        return Boolean.TRUE.equals(profilePrivate);
    }

    public boolean isHiddenFromFilmPages() {
        return Boolean.TRUE.equals(hideFromFilmPages);
    }

}