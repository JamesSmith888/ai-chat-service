package org.jim.aichatservice.notification;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Instant;
import java.util.List;

/**
 * Polls the {@code user_subscriptions} table every minute and, for each due
 * subscription, delegates execution to {@link SubscriptionExecutor}.
 *
 * <p>The actual Python call lives in a separate {@code @Component} so that
 * {@code @Async} is applied through the Spring AOP proxy — self-invocation on
 * the same bean would bypass the proxy and block the scheduler thread.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SubscriptionScheduler {

    private final UserSubscriptionRepository subscriptionRepository;
    private final SubscriptionExecutor executor;

    /**
     * Main poll tick — runs every 60 s.
     * Per-subscription work is offloaded to the async pool via
     * {@link SubscriptionExecutor#execute}.
     */
    @Scheduled(fixedDelay = 60_000)
    public void tick() {
        List<UserSubscription> due;
        try {
            due = subscriptionRepository.findDueSubscriptions(Instant.now());
        } catch (Exception e) {
            log.warn("subscription scheduler: DB unavailable, skipping tick — {}", e.getMessage());
            return;
        }
        if (due.isEmpty()) return;
        log.info("subscription scheduler tick: {} due subscriptions", due.size());
        for (UserSubscription sub : due) {
            executor.execute(sub);
        }
    }
}
