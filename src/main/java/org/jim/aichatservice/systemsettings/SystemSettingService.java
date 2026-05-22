package org.jim.aichatservice.systemsettings;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.exception.BadRequestException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Service for global admin-tunable system settings.
 *
 * <p>Unlike {@link org.jim.aichatservice.preference.UserPreferenceService}
 * (per-user), this manages platform-wide knobs.  The Python agent reads
 * all settings at startup and periodically to overlay onto its env-var
 * defaults.
 *
 * <p>Validation is two-layer:
 * <ol>
 *   <li>Key must exist in the database (seeded by Flyway V34)</li>
 *   <li>Value must pass the per-key type/range validation below</li>
 * </ol>
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class SystemSettingService {

    private final SystemSettingRepository repository;

    // ── Value validation rules ─────────────────────────────────────────────

    private static final Map<String, Set<String>> ENUM_VALUES = Map.of(
            "tool_output_compression_level", Set.of("off", "basic", "aggressive"),
            "plan_step_failed_action", Set.of("abort", "skip", "retry_once"),
            "default_approval_mode", Set.of("manual", "conservative", "permissive")
    );

    private static final Map<String, int[]> INT_RANGES = Map.ofEntries(
            Map.entry("max_tool_rounds", new int[]{1, 100}),
            Map.entry("non_plan_max_tool_rounds", new int[]{4, 50}),
            Map.entry("web_search_max_concurrent", new int[]{1, 10}),
            Map.entry("plan_step_tool_budget_simple", new int[]{2, 50}),
            Map.entry("plan_step_tool_budget_medium", new int[]{4, 50}),
            Map.entry("plan_step_tool_budget_complex", new int[]{8, 50}),
            Map.entry("draft_max_continuations", new int[]{1, 50}),
            Map.entry("skill_activation_relevance_min_overlap", new int[]{1, 5}),
            Map.entry("tool_gate_max_tools_per_request", new int[]{1, 10}),
            Map.entry("tool_gate_max_approvals_per_turn", new int[]{0, 30}),
            Map.entry("tool_gate_catalog_max_results", new int[]{3, 50}),
            Map.entry("delivery_guard_max_continuations", new int[]{0, 5}),
            Map.entry("delivery_guard_min_response_chars", new int[]{50, 2000}),
            Map.entry("hitl_pending_ttl_seconds", new int[]{60, 86400}),
            Map.entry("checkpoint_ttl_hours", new int[]{1, 8760}),
            Map.entry("subagent_max_iterations", new int[]{2, 40}),
            Map.entry("subagent_timeout_seconds", new int[]{30, 600})
    );

    private static final Map<String, double[]> FLOAT_RANGES = Map.of(
            "context_window_slide_threshold", new double[]{0.3, 0.9},
            "context_window_critical_threshold", new double[]{0.6, 0.95},
            "tool_gate_judge_timeout_seconds", new double[]{5.0, 60.0},
            "tool_gate_min_confidence", new double[]{0.0, 1.0}
    );

    private static final Set<String> BOOL_KEYS = Set.of(
            "tool_output_compression_enabled",
            "plan_end_state_eval_enabled",
            "subagent_enabled",
            "tool_gate_recovery_enabled",
                "skill_context_tool_narrowing_enabled",
                "skill_activation_relevance_guard_enabled"
    );

    /** Freeform string keys (no value validation beyond length). */
    private static final Set<String> STRING_KEYS = Set.of(
            "tool_deny_rules"
    );

    private static final Pattern SAFE_STRING_VALUE = Pattern.compile("^[\\w\\-.*,\\s]{0,512}$");

    // ── Read operations ────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public List<SystemSetting> listAll() {
        return repository.findAll();
    }

    @Transactional(readOnly = true)
    public List<SystemSetting> listByCategory(String category) {
        return repository.findAllByCategory(category);
    }

    @Transactional(readOnly = true)
    public SystemSetting getByKey(String key) {
        return repository.findById(key)
                .orElseThrow(() -> new BadRequestException("Unknown setting key: " + key));
    }

    // ── Write operations (admin only) ──────────────────────────────────────

    /**
     * Update a system setting value.  Validates type and range.
     * Only keys seeded by the Flyway migration are accepted.
     */
    @Transactional
    public SystemSetting updateSetting(String key, String value, Long adminUserId) {
        SystemSetting existing = repository.findById(key)
                .orElseThrow(() -> new BadRequestException("Unknown setting key: " + key));

        String canonical = validateValue(key, value);

        int updated = repository.updateValue(key, canonical, Instant.now(), adminUserId);
        if (updated == 0) {
            throw new BadRequestException("Setting key disappeared during update: " + key);
        }

        log.info("system setting updated, key={} value={} by={}",
                key, canonical, adminUserId);

        // Re-fetch to return the updated entity
        return repository.findById(key).orElse(existing);
    }

    // ── Validation ─────────────────────────────────────────────────────────

    private String validateValue(String key, String value) {
        if (value == null) {
            throw new BadRequestException("value is required for key: " + key);
        }
        String trimmed = value.trim();

        // Enum validation
        Set<String> allowed = ENUM_VALUES.get(key);
        if (allowed != null) {
            String lower = trimmed.toLowerCase();
            if (!allowed.contains(lower)) {
                throw new BadRequestException(
                        "Invalid value '%s' for %s. Allowed: %s".formatted(trimmed, key, allowed));
            }
            return lower;
        }

        // Integer range validation
        int[] intRange = INT_RANGES.get(key);
        if (intRange != null) {
            try {
                int parsed = Integer.parseInt(trimmed);
                if (parsed < intRange[0] || parsed > intRange[1]) {
                    throw new BadRequestException(
                            "Value %d out of range [%d, %d] for %s".formatted(
                                    parsed, intRange[0], intRange[1], key));
                }
                return String.valueOf(parsed);
            } catch (NumberFormatException e) {
                throw new BadRequestException("Expected integer for " + key + ": " + trimmed);
            }
        }

        // Float range validation
        double[] floatRange = FLOAT_RANGES.get(key);
        if (floatRange != null) {
            try {
                double parsed = Double.parseDouble(trimmed);
                if (parsed < floatRange[0] || parsed > floatRange[1]) {
                    throw new BadRequestException(
                            "Value %s out of range [%s, %s] for %s".formatted(
                                    trimmed, floatRange[0], floatRange[1], key));
                }
                return trimmed;
            } catch (NumberFormatException e) {
                throw new BadRequestException("Expected number for " + key + ": " + trimmed);
            }
        }

        // Boolean validation
        if (BOOL_KEYS.contains(key)) {
            String lower = trimmed.toLowerCase();
            if (!"true".equals(lower) && !"false".equals(lower)) {
                throw new BadRequestException("Expected true/false for " + key + ": " + trimmed);
            }
            return lower;
        }

        // Freeform string validation
        if (STRING_KEYS.contains(key)) {
            if (!SAFE_STRING_VALUE.matcher(trimmed).matches()) {
                throw new BadRequestException(
                        "Invalid characters in value for " + key);
            }
            return trimmed;
        }

        // Unknown key type — reject
        throw new BadRequestException("No validation rule for key: " + key);
    }
}
