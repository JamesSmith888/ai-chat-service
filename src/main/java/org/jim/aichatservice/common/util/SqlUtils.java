package org.jim.aichatservice.common.util;

/**
 * Shared SQL helpers.
 *
 * <p>The escape strategy is unified across the codebase: every JPQL / native
 * {@code LIKE} or {@code ILIKE} clause that interpolates a user-supplied keyword
 * MUST use {@code ESCAPE '\\'} together with {@link #escapeLikeKeyword(String)}.
 * Mixing escape characters (historically {@code '!'} in marketplace queries and
 * {@code '\\'} in memory queries) makes wildcard injection vulnerabilities easy
 * to introduce on refactors. See {@code AGENTS.md} core constraint #8.</p>
 */
public final class SqlUtils {

    private SqlUtils() {
        // utility class
    }

    /**
     * Escape special PostgreSQL {@code LIKE} / {@code ILIKE} pattern characters
     * in a user-supplied keyword so the string is matched literally rather than
     * as a wildcard pattern.
     *
     * <p>Characters escaped (order matters — backslash MUST be first):
     * {@code \}, {@code %}, {@code _}.</p>
     *
     * <p>Returns {@code null} unchanged so JPQL {@code IS NULL} short-circuits
     * still work.</p>
     *
     * <p>The escaped result is intended to be bound to a parameter consumed by
     * a query that declares {@code ESCAPE '\\'}.</p>
     */
    public static String escapeLikeKeyword(String keyword) {
        if (keyword == null) {
            return null;
        }
        return keyword
                .replace("\\", "\\\\") // backslash first
                .replace("%", "\\%")
                .replace("_", "\\_");
    }
}
