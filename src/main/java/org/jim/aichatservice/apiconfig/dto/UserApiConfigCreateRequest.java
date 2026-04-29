package org.jim.aichatservice.apiconfig.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

/**
 * Request body for creating a new API key configuration.
 *
 * <p>Unlike the old {@code /save} endpoint this is a pure INSERT — it never
 * overwrites an existing record, and it does NOT auto-activate the new config.
 * The user must explicitly call {@code /activate} to start using it.
 *
 * <p>Multiple configs for the same provider are permitted since V10; the
 * optional {@code label} field lets the user tell them apart.
 */
public record UserApiConfigCreateRequest(

        @NotBlank(message = "Provider is required")
        @Pattern(
                regexp = "^(deepseek|openai|anthropic|google|custom|openrouter|minimax)$",
                message = "Provider must be one of: deepseek, openai, anthropic, google, custom, openrouter, minimax"
        )
        String provider,

        @NotBlank(message = "API key is required")
        @Size(min = 10, max = 500, message = "API key must be between 10 and 500 characters")
        String apiKey,

        @Size(max = 200, message = "Model name must be at most 200 characters")
        String model,

        @Size(max = 500, message = "Base URL must be at most 500 characters")
        String baseUrl,

        /**
         * Optional human-readable label, e.g. "工作账号", "personal".
         * When blank the UI displays the masked key suffix instead.
         */
        @Size(max = 100, message = "Label must be at most 100 characters")
        String label,

        /**
         * Whether the selected model supports multimodal (vision) input.
         * Defaults to {@code true} when null.
         */
        Boolean supportsVision,

        /**
         * Whether to enable extended thinking / chain-of-thought for the selected model.
         * Defaults to {@code false} when null — thinking is opt-in.
         */
        Boolean enableThinking,

        /**
         * Optional dedicated model for vision/image analysis tasks.
         * Uses the same provider and API key. Null means "use chat model or platform default".
         */
        @Size(max = 200, message = "Vision model name must be at most 200 characters")
        String visionModel,

        /**
         * Context window size (input tokens) for the selected model.
         *
         * <ul>
         *   <li>{@code null} — Python agent will resolve at runtime via the
         *       provider's {@code /models} field or its built-in heuristic
         *       table.  This is the recommended default — it always reflects
         *       the latest table without re-saving the config.</li>
         *   <li>positive integer — user-supplied override that wins over
         *       both the provider response and the heuristic table.</li>
         * </ul>
         *
         * <p>{@code 0} is rejected by validation; use the update endpoint with
         * {@code contextWindow=0} to clear an existing override.
         */
        @Min(value = 1, message = "Context window must be ≥ 1")
        @Max(value = 2_000_000, message = "Context window must be ≤ 2,000,000")
        Integer contextWindow
) {}
