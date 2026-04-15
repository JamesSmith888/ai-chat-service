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

        try {
            // ── 2. Call Python agent to generate content ──────────────────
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

            // ── 3. Parse and persist ──────────────────────────────────────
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

        } catch (RestClientException e) {
            log.error("HTTP error calling Python agent for subscription id={}", sub.getId(), e);
        } catch (Exception e) {
            log.error("unexpected error executing subscription id={}", sub.getId(), e);
        }
    }
}
