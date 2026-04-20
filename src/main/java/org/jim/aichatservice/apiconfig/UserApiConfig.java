package org.jim.aichatservice.apiconfig;

import jakarta.persistence.*;
import lombok.*;
import org.jim.aichatservice.user.User;

import java.time.Instant;
import java.util.UUID;

/**
 * JPA entity for a user's LLM provider API key configuration.
 * The API key is stored AES-256-GCM encrypted via {@link org.jim.aichatservice.apiconfig.crypto.ApiKeyEncryptor}.
 *
 * <p>Since V10 there is no unique constraint on (user_id, provider) — users may
 * configure multiple keys for the same provider (e.g. work vs personal).
 * Exactly one config per user may have {@code active = true} at any time;
 * that invariant is enforced by the service layer.
 */
@Entity
@Table(name = "user_api_configs")
@Getter
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UserApiConfig {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "user_id", nullable = false, updatable = false)
    private User user;

    /** Provider identifier: deepseek | openai | anthropic | custom */
    @Column(name = "provider", nullable = false, length = 50, updatable = false)
    private String provider;

    /** AES-256-GCM encrypted API key, Base64-encoded. Never returned in plaintext to the client. */
    @Setter
    @Column(name = "encrypted_api_key", nullable = false, columnDefinition = "TEXT")
    private String encryptedApiKey;

    /** Selected model name, e.g. "deepseek-chat", "gpt-4o". */
    @Setter
    @Column(name = "model", length = 100)
    private String model;

    /** Base URL for custom OpenAI-compatible gateways. Null for standard providers. */
    @Setter
    @Column(name = "base_url", length = 500)
    private String baseUrl;

    /**
     * Optional user-supplied label to distinguish multiple keys for the same
     * provider (e.g. "工作账号", "personal").  When blank the UI falls back to
     * displaying the masked key suffix.  Previously called {@code display_name};
     * renamed in V10 so it applies to all providers, not just 'custom'.
     */
    @Setter
    @Column(name = "label", length = 100)
    private String label;

    /** Whether this is the currently active configuration for the user. */
    @Setter
    @Column(name = "active", nullable = false)
    @Builder.Default
    private boolean active = false;

    /**
     * Set to true by the Python agent when it detects an API key authentication failure.
     * Cleared to false when the user saves a new key via the save endpoint.
     */
    @Setter
    @Column(name = "needs_update", nullable = false)
    @Builder.Default
    private boolean needsUpdate = false;

    /**
     * Whether the saved model supports multimodal (image/document/audio/video) input.
     * Derived from the ModelInfo returned by the Python model-list API when the user
     * selects a model.  Defaults to true.
     */
    @Setter
    @Column(name = "supports_vision", nullable = false, columnDefinition = "boolean default true")
    @Builder.Default
    private boolean supportsVision = true;

    /**
     * Whether extended thinking / chain-of-thought is enabled for this configuration.
     * Defaults to false — thinking is opt-in and must be explicitly enabled by the user.
     * When true, the Python agent injects provider-specific reasoning parameters
     * ({@code reasoning: {enabled: true}} for OpenRouter, {@code enable_thinking: true}
     * for DeepSeek) before each LLM call.  Increases response quality at the cost of
     * higher latency and token usage.
     */
    @Setter
    @Column(name = "enable_thinking", nullable = false, columnDefinition = "boolean default false")
    @Builder.Default
    private boolean enableThinking = false;

    /**
     * Optional dedicated model for vision/image-analysis tasks.
     * Uses the same provider and API key as this config entry.
     * When null, the system falls back to the chat model (if it supports vision)
     * or the platform-level VISION_PROVIDER environment variables.
     */
    @Setter
    @Column(name = "vision_model", length = 100)
    private String visionModel;

    /**
     * Advertised context window size (tokens) from the provider's model-listing API.
     * Set when the user selects a model; null for older configs or when unknown.
     * Used by the Python agent to compute optimal history window size.
     */
    @Setter
    @Column(name = "context_window")
    private Integer contextWindow;

    @Column(name = "created_at", nullable = false, updatable = false)
    @Builder.Default
    private Instant createdAt = Instant.now();

    @Setter
    @Column(name = "updated_at", nullable = false)
    @Builder.Default
    private Instant updatedAt = Instant.now();
}
