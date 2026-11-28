package io.github.timliiang.ai.cache;

import io.github.timliiang.ai.AiFeature;
import lombok.AllArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Component;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.LocalDateTime;
import java.util.HexFormat;
import java.util.Optional;

// Saved AI answers, in Postgres (see AiResult for how the context hash keeps them fresh).
//
// Why the database and not Caffeine like the TMDB caches: these answers cost money and seconds to
// make, and are personal. They should survive a restart, and a member should see the same Wrapped
// on their phone and laptop until their data actually changes.
@Slf4j
@Component
@AllArgsConstructor
public class AiResultCache {

    private final AiResultRepository repository;
    private final ObjectMapper json;

    // The saved answer, if there is one and it was made from exactly this context.
    public <T> Optional<T> find(Long userId, AiFeature feature, String key, String contextHash, Class<T> type) {
        return repository.findByUserIdAndFeatureAndCacheKey(userId, feature, key)
                .filter(saved -> saved.getContextHash().equals(contextHash))
                .flatMap(saved -> read(saved, type));
    }

    public void save(Long userId, AiFeature feature, String key, String contextHash, Object result) {
        AiResult row = repository.findByUserIdAndFeatureAndCacheKey(userId, feature, key).orElseGet(AiResult::new);
        row.setUserId(userId);
        row.setFeature(feature);
        row.setCacheKey(key);
        row.setContextHash(contextHash);
        row.setResultJson(json.writeValueAsString(result));
        row.setCreatedAt(LocalDateTime.now());
        try {
            repository.save(row);
        } catch (DataIntegrityViolationException e) {
            // Two requests for the same answer raced and the other saved first. Its answer is
            // just as good; the member still gets this one.
            log.debug("AI result for user {} {} {} saved concurrently", userId, feature, key);
        }
    }

    // SHA-256 of the parts, separated by a character none of them contain, so ("ab", "c") and
    // ("a", "bc") can't hash alike.
    public static String hash(String... parts) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            for (String part : parts) {
                digest.update(part.getBytes(StandardCharsets.UTF_8));
                digest.update((byte) 0);
            }
            return HexFormat.of().formatHex(digest.digest());
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException("Every JVM ships SHA-256", e);
        }
    }

    // A row written by an older shape of the record (a field renamed since) reads as a miss, and
    // the next save overwrites it.
    private <T> Optional<T> read(AiResult saved, Class<T> type) {
        try {
            return Optional.ofNullable(json.readValue(saved.getResultJson(), type));
        } catch (JacksonException e) {
            log.info("Discarding unreadable cached {} result {}", saved.getFeature(), saved.getId());
            return Optional.empty();
        }
    }
}
