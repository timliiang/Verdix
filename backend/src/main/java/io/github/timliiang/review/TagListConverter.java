package io.github.timliiang.review;

import jakarta.persistence.AttributeConverter;
import jakarta.persistence.Converter;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

// A watch's tags <-> one VARCHAR column ("mind-bending,rewatchable").
//
// Why not a join table (@ElementCollection, like Movie.genres)? The list queries build their DTOs
// with JPQL constructor expressions, and a constructor can't take a collection-valued path; a
// converted basic column it can, so tags arrive on each row with no extra query. Commas are safe as
// the separator because tags are whitelisted slugs (WatchOptions.TAGS), never free text.
//
// The cost: the database can't index or filter by a single tag. Nothing does yet; if tag filters
// arrive, that is the moment to move to a join table.
@Converter
public class TagListConverter implements AttributeConverter<List<String>, String> {

    @Override
    public String convertToDatabaseColumn(List<String> tags) {
        return tags == null || tags.isEmpty() ? null : String.join(",", tags);
    }

    @Override
    public List<String> convertToEntityAttribute(String column) {
        if (column == null || column.isBlank()) return new ArrayList<>();
        return new ArrayList<>(Arrays.asList(column.split(",")));
    }
}
