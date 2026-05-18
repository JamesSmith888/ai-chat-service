package org.jim.aichatservice.systemsettings.dto;

/**
 * Wire format for a single system setting.  Used by both admin UI
 * and the internal bulk-read endpoint consumed by the Python agent.
 */
public record SystemSettingResponse(
        String key,
        String value,
        String category,
        String valueType,
        String description
) {}
