package org.jim.aichatservice.skills.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;

public record UserSkillCreateRequest(
        @NotBlank
        @Size(max = 64)
        @Pattern(regexp = "^[a-z][a-z0-9-]*$",
                 message = "Name must start with a lowercase letter and contain only lowercase letters, digits, and hyphens")
        String name,

        @NotBlank
        @Size(max = 1024)
        String description,

        /** Main SKILL.md body (Markdown).  Optional — defaults to empty string. */
        String body,

        // ── Optional Agent Skills frontmatter fields ──────────────────────────

        /** License name or bundled license file path. Max 255 chars. */
        @Size(max = 255)
        String license,

        /** Environment requirements (intended product, packages, etc.). Max 500 chars. */
        @Size(max = 500)
        String compatibility,

        /** Arbitrary metadata map.  Values may be strings, lists, or nested maps. */
        Map<String, Object> metadata,

        /** Space-delimited pre-approved tools, e.g. "Bash(git:*) Read" (experimental). */
        String allowedTools,

        // ── Bundled files (Tier-3 resources) ─────────────────────────────────

        /**
         * Optional list of bundled files to create alongside the skill.
         * Each entry has a relative {@code filename} and UTF-8 {@code content}.
         */
        @Valid
        List<SkillFileEntry> files
) {}

