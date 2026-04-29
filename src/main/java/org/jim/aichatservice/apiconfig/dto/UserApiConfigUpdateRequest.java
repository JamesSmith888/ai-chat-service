package org.jim.aichatservice.apiconfig.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.UUID;

/**
 * Request body for updating an existing API key configuration by ID.
 *
 * <p>All mutable fields are optional — send only the fields you want to change.
 * {@code null} means "keep the existing value".  Blank {@code apiKey} means
 * "keep the existing encrypted key" (same as the old save endpoint's edit path).
 *
 * <p>The {@code provider} field is immutable after creation and is therefore
 * not accepted here.  The {@code active} flag is also not touched by this
 * endpoint; use {@code /activate} and {@code /deactivate} for that.
 */
public record UserApiConfigUpdateRequest(

        @NotNull(message = "Config ID is required")
        UUID id,

        /**
         * New API key.  When null or blank the existing encrypted key is kept.
         */
        @Size(min = 10, max = 500, message = "API key must be between 10 and 500 characters")
        String apiKey,

        @Size(max = 200, message = "Model name must be at most 200 characters")
        String model,

        @Size(max = 500, message = "Base URL must be at most 500 characters")
        String baseUrl,

        /**
         * Human-readable label (optional).  Null = keep existing value.
         * Empty string explicitly clears the label.
         */
        @Size(max = 100, message = "Label must be at most 100 characters")
        String label,

        /**
         * Vision capability flag.  Null = keep existing value.
         */
        Boolean supportsVision,

        /**
         * Extended thinking toggle.  Null = keep existing value.
         */
        Boolean enableThinking,

        /**
         * Dedicated vision model.  Null = keep existing value.
         * Empty string explicitly clears the vision model.
         */
        @Size(max = 200, message = "Vision model name must be at most 200 characters")
        String visionModel,

        /**
         * Context window in input tokens for the selected model.
         *
         * <ul>
         *   <li>{@code null} — keep the existing value (partial update).</li>
         *   <li>{@code 0} — explicitly clear the manual override; the
         *       Python agent will then re-resolve the value from the
         *       provider's {@code /models} response (when available) or its
         *       built-in heuristic table on every chat turn.</li>
         *   <li>positive integer — user-supplied override that wins over
         *       both the provider response and the heuristic table.</li>
         * </ul>
         *
         * <p>The upper bound (2,000,000) is a sanity clamp — well above any
         * real model in production today (Gemini 1.5 Pro at 2 M is the
         * current ceiling) and protects against typos like an extra zero.
         */
        @Min(value = 0, message = "Context window must be ≥ 0")
        @Max(value = 2_000_000, message = "Context window must be ≤ 2,000,000")
        Integer contextWindow
) {}
