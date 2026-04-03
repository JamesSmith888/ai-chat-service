package org.jim.aichatservice.skills.dto;

/** Full content of a single bundled skill file. */
public record SkillFileContentResponse(
        String filename,
        String content
) {}
