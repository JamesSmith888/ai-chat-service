package org.jim.aichatservice.skills.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;
import java.util.Map;
import java.util.UUID;

public record UserSkillUpdateRequest(
        @NotNull
        UUID id,

        @NotBlank
        @Size(max = 1024)
        String description,

        /** Updated SKILL.md body. Optional. */
        String body,

        // ── Optional frontmatter fields ───────────────────────────────────────

        @Size(max = 255)
        String license,

        @Size(max = 500)
        String compatibility,

        Map<String, String> metadata,

        String allowedTools,

        // ── Bundled files (full replace semantics) ────────────────────────────
        /**
         * Full replacement file list.  When present, all existing files for
         * this skill are deleted and replaced with this list.  Pass null to
         * leave files unchanged; pass an empty list to delete all files.
         */
        @Valid
        List<SkillFileEntry> files
) {}

