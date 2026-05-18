package org.jim.aichatservice.preference;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.exception.BadRequestException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Per-user preference store.
 *
 * <p>The service layer is the single source of truth for whitelisted
 * preference keys and their permitted values.  Anything not in
 * {@link #ALLOWED_VALUES_BY_KEY} is rejected with
 * {@link IllegalArgumentException} — this prevents arbitrary key/value
 * pairs from being used as a covert channel and keeps the schema's
 * 64-character key budget meaningful.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class UserPreferenceService {

    /** Approval-mode preference (constraint #86 in ai-chat-agent). */
    public static final String KEY_APPROVAL_MODE = "approval_mode";

    /** Tool output compression toggle (RTK-inspired terminal noise reduction). */
    public static final String KEY_OUTPUT_COMPRESSION = "output_compression";

    /**
     * Whitelisted preference keys.  Adding a new key requires:
     *   1. Adding the key constant + entry to {@link #ALLOWED_VALUES_BY_KEY}.
     *   2. Updating {@code docs/API_REFERENCE.md} with the new key.
     *   3. Updating the Python {@code BusinessClient.get_user_preference}
     *      caller to use the new key.
     */
    private static final Map<String, Set<String>> ALLOWED_VALUES_BY_KEY = Map.of(
            KEY_APPROVAL_MODE, Set.of("manual", "conservative", "permissive"),
            KEY_OUTPUT_COMPRESSION, Set.of("true", "false")
    );

    /**
     * Pre-compiled validator for keys not bound to a fixed enum.  Currently
     * unused (every whitelisted key is enum-bound) but kept for future
     * free-form preferences.
     */
    private static final Pattern SAFE_FREEFORM_VALUE = Pattern.compile("^[\\w\\-./@]{1,256}$");

    private final UserPreferenceRepository repository;

    /**
     * Look up a single preference value, or {@code null} if not set.
     *
     * <p>Used by both the public REST endpoint and the internal endpoint
     * consumed by the Python agent.
     */
    @Transactional(readOnly = true)
    public String getPreference(Long userId, String prefKey) {
        validateKnownKey(prefKey);
        return repository.findByUserIdAndPrefKey(userId, prefKey)
                .map(UserPreference::getPrefValue)
                .orElse(null);
    }

    /**
     * List every preference set for the user.  Order is not guaranteed.
     */
    @Transactional(readOnly = true)
    public List<UserPreference> listPreferences(Long userId) {
        return repository.findAllByUserId(userId);
    }

    /**
     * UPSERT a preference value.  Validates the key/value pair against
     * {@link #ALLOWED_VALUES_BY_KEY} before writing.
     *
     * <p>Returns the canonical (lowercased) value that was persisted, so
     * the caller can echo it back in the API response without re-querying.
     */
    @Transactional
    public String setPreference(Long userId, String prefKey, String prefValue) {
        String canonicalKey = validateKnownKey(prefKey);
        String canonicalValue = canonicaliseValue(canonicalKey, prefValue);
        repository.upsert(userId, canonicalKey, canonicalValue, Instant.now());
        log.info("preference upserted, userId={} key={} value={}",
                userId, canonicalKey, canonicalValue);
        return canonicalValue;
    }

    /**
     * Delete a single preference.  Idempotent — returns the number of rows
     * deleted (0 or 1).
     */
    @Transactional
    public int deletePreference(Long userId, String prefKey) {
        String canonicalKey = validateKnownKey(prefKey);
        int deleted = repository.deleteByUserIdAndPrefKey(userId, canonicalKey);
        log.info("preference deleted, userId={} key={} rows={}",
                userId, canonicalKey, deleted);
        return deleted;
    }

    private String validateKnownKey(String prefKey) {
        if (prefKey == null || prefKey.isBlank()) {
            throw new BadRequestException("prefKey is required");
        }
        String canonical = prefKey.trim().toLowerCase(Locale.ROOT);
        if (!ALLOWED_VALUES_BY_KEY.containsKey(canonical)) {
            throw new BadRequestException("unsupported preference key: " + prefKey);
        }
        return canonical;
    }

    private String canonicaliseValue(String canonicalKey, String prefValue) {
        if (prefValue == null) {
            throw new BadRequestException("prefValue is required");
        }
        String trimmed = prefValue.trim();
        if (trimmed.isEmpty()) {
            throw new BadRequestException("prefValue must be non-blank");
        }
        if (trimmed.length() > 256) {
            throw new BadRequestException("prefValue exceeds 256 chars");
        }
        Set<String> allowed = ALLOWED_VALUES_BY_KEY.get(canonicalKey);
        // Enum-bound key: enforce membership.
        String canonical = trimmed.toLowerCase(Locale.ROOT);
        if (!allowed.contains(canonical)) {
            throw new BadRequestException(
                    "value '" + prefValue + "' is not allowed for key '"
                            + canonicalKey + "' (allowed: " + allowed + ")");
        }
        return canonical;
    }
}
