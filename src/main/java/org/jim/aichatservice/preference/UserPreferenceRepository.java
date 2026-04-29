package org.jim.aichatservice.preference;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
public interface UserPreferenceRepository
        extends JpaRepository<UserPreference, UserPreference.UserPreferenceId> {

    Optional<UserPreference> findByUserIdAndPrefKey(Long userId, String prefKey);

    List<UserPreference> findAllByUserId(Long userId);

    /**
     * Atomic UPSERT honouring constraint #9 in
     * {@code ai-chat-service/AGENTS.md} — never read-modify-write.
     *
     * <p>Inserts the row when {@code (user_id, pref_key)} is new; otherwise
     * updates {@code pref_value} and {@code updated_at} in a single SQL
     * round-trip.  Concurrency-safe under any number of competing writers.
     */
    @Modifying
    @Query(value = """
            INSERT INTO user_preferences (user_id, pref_key, pref_value, updated_at)
            VALUES (:userId, :prefKey, :prefValue, :updatedAt)
            ON CONFLICT (user_id, pref_key)
            DO UPDATE SET pref_value = EXCLUDED.pref_value,
                          updated_at = EXCLUDED.updated_at
            """, nativeQuery = true)
    void upsert(
            @Param("userId") Long userId,
            @Param("prefKey") String prefKey,
            @Param("prefValue") String prefValue,
            @Param("updatedAt") Instant updatedAt);

    @Modifying
    @Query("DELETE FROM UserPreference p WHERE p.userId = :userId AND p.prefKey = :prefKey")
    int deleteByUserIdAndPrefKey(@Param("userId") Long userId, @Param("prefKey") String prefKey);
}
