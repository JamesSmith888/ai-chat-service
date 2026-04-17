package org.jim.aichatservice.notification;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.auth.TokenService;
import org.jim.aichatservice.user.User;
import org.jim.aichatservice.user.UserRepository;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.time.Instant;
import java.util.List;
import java.util.Map;

/**
 * Executes a single subscription asynchronously: calls the Python AI agent,
 * parses the result, and persists the generated content.
 *
 * <p>Split into its own Spring {@code @Component} so that {@code @Async} is
 * applied via the Spring AOP proxy — self-invocation on the same bean would
 * bypass the proxy and run synchronously on the scheduler thread.
 */
@Slf4j
@Component
public class SubscriptionExecutor {

    private final UserSubscriptionRepository subscriptionRepository;
    private final PushNotificationContentService contentService;
    private final UserRepository userRepository;
    private final TokenService tokenService;
    private final ObjectMapper objectMapper;
    private final RestClient subscriptionAgentRestClient;

    @Value("${agent.service-url:http://localhost:8001}")
    private String agentServiceUrl;

    public SubscriptionExecutor(
            UserSubscriptionRepository subscriptionRepository,
            PushNotificationContentService contentService,
            UserRepository userRepository,
            TokenService tokenService,
            ObjectMapper objectMapper,
            @Qualifier("subscriptionAgentRestClient") RestClient subscriptionAgentRestClient) {
        this.subscriptionRepository = subscriptionRepository;
        this.contentService = contentService;
        this.userRepository = userRepository;
        this.tokenService = tokenService;
        this.objectMapper = objectMapper;
        this.subscriptionAgentRestClient = subscriptionAgentRestClient;
    }

    /**
     * Runs on the Spring async thread pool (not the scheduler thread).
     * Advances {@code next_execute_at} eagerly before calling Python to
     * prevent duplicate execution across ticks.
     */
    @Async
    public void execute(UserSubscription sub) {
        // ── 1. Advance scheduling timestamps atomically ───────────────────
        try {
            Instant next = UserSubscriptionService.computeNextExecuteAt(
                    sub.getFrequency(), sub.getHourUtc(), sub.getMinuteUtc(), sub.getDayOfWeek());
            sub.setLastExecutedAt(Instant.now());
            sub.setNextExecuteAt(next);
            subscriptionRepository.save(sub);
        } catch (Exception e) {
            log.error("failed to advance next_execute_at for subscription id={}", sub.getId(), e);
            return;
        }

        Long userId = sub.getUser().getId();
        log.info("executing subscription id={} userId={} name={}", sub.getId(), userId, sub.getName());

        // Retry transient failures up to MAX_ATTEMPTS with exponential backoff.
        // Permanent errors (4xx other than 429) are not retried to avoid wasting
        // the thread pool on hopeless requests.
        final int MAX_ATTEMPTS = 3;
        final long BASE_DELAY_MS = 2_000;
        int attempt = 0;
        Exception lastException = null;

        while (attempt < MAX_ATTEMPTS) {
            try {
                _executeOnce(sub, userId);
                return; // success — exit retry loop
            } catch (ResourceAccessException e) {
                // Network-level transient error (connection refused, read timeout, etc.)
                lastException = e;
                log.warn("transient error on attempt {}/{} for subscription id={}: {}",
                        attempt + 1, MAX_ATTEMPTS, sub.getId(), e.getMessage());
            } catch (RestClientException e) {
                // HTTP 5xx or 429 — retryable; 4xx non-429 — permanent failure
                int status = e instanceof org.springframework.web.client.HttpStatusCodeException hsc
                        ? hsc.getStatusCode().value() : 0;
                if (status >= 400 && status < 500 && status != 429) {
                    log.error("permanent HTTP {} error for subscription id={}", status, sub.getId(), e);
                    return; // not retryable
                }
                lastException = e;
                log.warn("retryable HTTP error on attempt {}/{} for subscription id={}: {}",
                        attempt + 1, MAX_ATTEMPTS, sub.getId(), e.getMessage());
            } catch (Exception e) {
                log.error("unexpected error executing subscription id={}", sub.getId(), e);
                return; // unexpected — don't retry
            }
            attempt++;
            if (attempt < MAX_ATTEMPTS) {
                long delay = BASE_DELAY_MS * (1L << (attempt - 1)); // 2s, 4s
                log.info("retrying subscription id={} in {}ms (attempt {}/{})",
                        sub.getId(), delay, attempt + 1, MAX_ATTEMPTS);
                try {
                    Thread.sleep(delay);
                } catch (InterruptedException ie) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
        log.error("subscription id={} failed after {} attempts, last error: {}",
                sub.getId(), MAX_ATTEMPTS, lastException != null ? lastException.getMessage() : "unknown");
    }

    private void _executeOnce(UserSubscription sub, Long userId) throws Exception {
        // Use a user-level internal JWT so the Python endpoint can extract
        // the caller's uid from the token via get_internal_token_uid().
        // generateInternalServiceToken() lacks the uid claim and would cause
        // a 401 on the Python side (AGENTS.md constraint #6).
        String internalToken = tokenService.generateInternalTokenForUser(String.valueOf(userId));
        Map<String, Object> requestBody = Map.of(
                "subscription_id", sub.getId(),
                "prompt", sub.getPrompt()
        );

        String responseJson = subscriptionAgentRestClient
                .post()
                .uri("/api/v1/subscriptions/execute")
                .header("Authorization", "Bearer " + internalToken)
                .contentType(MediaType.APPLICATION_JSON)
                .body(requestBody)
                .retrieve()
                .body(String.class);

        if (responseJson == null) {
            log.warn("empty response from agent for subscription id={}", sub.getId());
            return;
        }

        @SuppressWarnings("unchecked")
        Map<String, Object> result = objectMapper.readValue(responseJson, Map.class);

        if (result.containsKey("error")) {
            log.warn("agent returned error for subscription id={}: {}", sub.getId(), result.get("error"));
            return;
        }

        String title = (String) result.getOrDefault("title", sub.getName());
        String content = (String) result.getOrDefault("content", "");
        String citationsJson = objectMapper.writeValueAsString(
                result.getOrDefault("citations", List.of()));

        User user = userRepository.findById(userId).orElse(null);
        if (user == null) {
            log.warn("user not found for subscription id={} userId={}", sub.getId(), userId);
            return;
        }
        contentService.save(user, sub, title, content, citationsJson);
        log.info("subscription content saved, userId={} subscriptionId={}", userId, sub.getId());
    }
}
