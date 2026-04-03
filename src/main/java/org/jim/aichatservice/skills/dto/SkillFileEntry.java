package org.jim.aichatservice.skills.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * A single bundled file to create or update alongside an Agent Skill.
 *
 * <p>{@code filename} is a relative path from the skill root such as
 * {@code "references/api.md"} or {@code "scripts/extract.py"}.
 * It must use forward slashes and may not contain path traversal sequences.
 */
public record SkillFileEntry(
        /**
         * Relative file path.  Must be a forward-slash-delimited relative path
         * with no traversal sequences.  Max 255 chars.
         *
         * Examples: {@code "references/api.md"}, {@code "scripts/extract.py"},
         * {@code "assets/template.txt"}.
         */
        @NotBlank
        @Size(max = 255)
        @Pattern(
            regexp = "^(?!.*\\.\\.)(?!.*//)[a-zA-Z0-9][a-zA-Z0-9._/\\-]*$",
            message = "filename must be a relative path with no traversal sequences"
        )
        String filename,

        /** UTF-8 text content of the file. */
        String content
) {}
