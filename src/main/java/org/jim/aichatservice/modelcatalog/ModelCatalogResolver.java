package org.jim.aichatservice.modelcatalog;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.extern.slf4j.Slf4j;

import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import java.util.regex.PatternSyntaxException;

/**
 * Pure-Java resolver for (provider, model) → context window using a pre-loaded
 * snapshot of {@link ModelCatalogEntry} rows.
 *
 * <p>Match priority (smaller {@link ModelCatalogEntry#getPriority()} wins):
 * <ol>
 *   <li>{@code exact} type — model name equals pattern (case-insensitive)</li>
 *   <li>{@code prefix} type — model name lower-cased starts with pattern lower-cased</li>
 *   <li>{@code regex} type — pattern compiled and {@link java.util.regex.Matcher#find()}</li>
 * </ol>
 * Within the same priority, longer pattern wins (caller must already pass the
 * snapshot ordered by {@code priority ASC, LENGTH(pattern) DESC}).
 *
 * <p>This class is intentionally stateless — instantiate per call or as a
 * singleton; no I/O.
 */
@Slf4j
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class ModelCatalogResolver {

    /**
     * Walk the priority-ordered snapshot and return the first hit.
     *
     * @param snapshot rows ordered by {@code priority ASC, LENGTH(pattern) DESC}
     *                 — typically returned by {@link ModelCatalogRepository#findEnabledByProvider}
     * @param model    raw model name as the user/provider supplied it (case preserved)
     * @return first matching entry; empty when no row applies
     */
    public static Optional<ModelCatalogEntry> resolve(List<ModelCatalogEntry> snapshot, String model) {
        if (snapshot == null || snapshot.isEmpty() || model == null || model.isBlank()) {
            return Optional.empty();
        }
        String modelLower = model.toLowerCase();
        for (ModelCatalogEntry entry : snapshot) {
            if (matches(entry, model, modelLower)) {
                return Optional.of(entry);
            }
        }
        return Optional.empty();
    }

    private static boolean matches(ModelCatalogEntry entry, String model, String modelLower) {
        String pattern = entry.getPattern();
        if (pattern == null || pattern.isEmpty()) return false;
        String type = entry.getPatternType();
        return switch (type == null ? "prefix" : type) {
            case "exact"  -> model.equalsIgnoreCase(pattern);
            case "prefix" -> modelLower.startsWith(pattern.toLowerCase());
            case "regex"  -> safeRegexMatch(pattern, model);
            default -> {
                log.warn("ModelCatalogResolver: unknown pattern_type={} entryId={}", type, entry.getId());
                yield false;
            }
        };
    }

    private static boolean safeRegexMatch(String pattern, String model) {
        try {
            return Pattern.compile(pattern).matcher(model).find();
        } catch (PatternSyntaxException e) {
            log.warn("ModelCatalogResolver: invalid regex pattern={} reason={}", pattern, e.getMessage());
            return false;
        }
    }
}
