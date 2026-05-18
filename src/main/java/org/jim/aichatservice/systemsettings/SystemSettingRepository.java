package org.jim.aichatservice.systemsettings;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface SystemSettingRepository extends JpaRepository<SystemSetting, String> {

    List<SystemSetting> findAllByCategory(String category);

    /**
     * Atomic UPDATE for a known setting key (constraint #9 in AGENTS.md).
     * Returns 1 if the key existed and was updated, 0 otherwise.
     */
    @Modifying
    @Query("""
            UPDATE SystemSetting s
            SET s.settingValue = :value, s.updatedAt = :updatedAt, s.updatedBy = :updatedBy
            WHERE s.settingKey = :key
            """)
    int updateValue(
            @Param("key") String settingKey,
            @Param("value") String settingValue,
            @Param("updatedAt") Instant updatedAt,
            @Param("updatedBy") Long updatedBy);
}
