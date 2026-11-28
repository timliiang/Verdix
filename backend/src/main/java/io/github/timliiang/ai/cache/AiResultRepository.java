package io.github.timliiang.ai.cache;

import io.github.timliiang.ai.AiFeature;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;

import java.util.Optional;

public interface AiResultRepository extends JpaRepository<AiResult, Long> {

    Optional<AiResult> findByUserIdAndFeatureAndCacheKey(Long userId, AiFeature feature, String cacheKey);

    // Account deletion. AI answers quote the member's reviews and habits, so they go with the account.
    @Modifying
    @Query("delete from AiResult a where a.userId = :userId")
    int deleteAllOfUser(Long userId);
}
