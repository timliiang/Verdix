package io.github.timliiang.ai.service;

import io.github.timliiang.movie.tmdb.TmdbListMovie;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MoodTest {

    @Test
    void genreAndLanguage_areRecognised_inAnyCasingOrPunctuation() {
        Mood mood = Mood.parse("  Chinese ROMANCE!! ");

        assertThat(mood.genreIds()).containsExactly(10749L);
        // Mandarin and Cantonese: TMDB's code for Cantonese is "cn".
        assertThat(mood.languages()).containsExactlyInAnyOrder("zh", "cn");
        assertThat(mood.describe()).isEqualTo("Romance films in Chinese");
    }

    @Test
    void severalGenres_mustAllBePresent() {
        Mood mood = Mood.parse("a rom-com");

        assertThat(mood.genreIds()).containsExactlyInAnyOrder(10749L, 35L);
        assertThat(mood.matchesGenreNames(List.of("Romance", "Comedy", "Drama"))).isTrue();
        assertThat(mood.matchesGenreNames(List.of("Romance"))).isFalse();
    }

    @Test
    void vibesWithNoGenreOrLanguage_giveNoFilter() {
        assertThat(Mood.parse("chill").filters()).isFalse();
        assertThat(Mood.parse("fun but not dumb").filters()).isFalse();
        assertThat(Mood.parse(null)).isEqualTo(Mood.NONE);
        // Whole words only: "warm" is not "war", "scarf" is not "scary".
        assertThat(Mood.parse("something warm, like a scarf").filters()).isFalse();
    }

    @Test
    void presets_mapToTheGenreTheyMean() {
        assertThat(Mood.parse("scary").genreIds()).containsExactly(27L);
        assertThat(Mood.parse("cry").genreIds()).containsExactly(18L);
    }

    @Test
    void listFilms_matchOnGenreIdsAndOriginalLanguage() {
        Mood mood = Mood.parse("korean thriller");

        assertThat(mood.matches(new TmdbListMovie(1L, "A", "2019-05-30", null, List.of(53L, 18L), 50, "ko"))).isTrue();
        assertThat(mood.matches(new TmdbListMovie(2L, "B", "2019-05-30", null, List.of(53L), 50, "en"))).isFalse();
        assertThat(mood.matches(new TmdbListMovie(3L, "C", "2019-05-30", null, null, 50, "ko"))).isFalse();
    }
}
