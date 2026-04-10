package org.jim.aichatservice.notification;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.exception.BadRequestException;
import org.jim.aichatservice.notification.dto.*;
import org.jim.aichatservice.user.User;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.*;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class UserSubscriptionService {

    private final UserSubscriptionRepository repository;
    private final ObjectMapper objectMapper;

    @Transactional(timeout = 30)
    public SubscriptionResponse create(User user, CreateSubscriptionRequest req) {
        if (repository.existsByUserIdAndName(user.getId(), req.name())) {
            throw new BadRequestException("已存在同名订阅: " + req.name());
        }
        Instant next = computeNextExecuteAt(
                req.frequency(), req.hourUtc(), req.minuteUtc(), req.dayOfWeek());
        UserSubscription sub = UserSubscription.builder()
                .user(user)
                .name(req.name())
                .prompt(req.prompt())
                .frequency(req.frequency())
                .hourUtc((short) req.hourUtc())
                .minuteUtc((short) req.minuteUtc())
                .dayOfWeek(req.dayOfWeek())
                .nextExecuteAt(next)
                .build();
        sub = repository.save(sub);
        log.info("subscription created, userId={} name={} next={}", user.getId(), req.name(), next);
        return toResponse(sub);
    }

    /** Internal variant used by Python agent tool — accepts userId directly. */
    @Transactional(timeout = 30)
    public SubscriptionResponse createInternal(Long userId, InternalCreateSubscriptionRequest req) {
        if (repository.existsByUserIdAndName(userId, req.name())) {
            throw new BadRequestException("已存在同名订阅: " + req.name());
        }
        Instant next = computeNextExecuteAt(
                req.frequency(), req.hourUtc(), req.minuteUtc(), req.dayOfWeek());
        // Build a minimal User with only the id set — sufficient for FK persistence
        User proxy = User.builder().id(userId).build();
        UserSubscription sub = UserSubscription.builder()
                .user(proxy)
                .name(req.name())
                .prompt(req.prompt())
                .frequency(req.frequency())
                .hourUtc((short) req.hourUtc())
                .minuteUtc((short) req.minuteUtc())
                .dayOfWeek(req.dayOfWeek())
                .nextExecuteAt(next)
                .build();
        sub = repository.save(sub);
        log.info("subscription created via agent tool, userId={} name={}", userId, req.name());
        return toResponse(sub);
    }

    @Transactional(timeout = 30)
    public SubscriptionResponse update(User user, UpdateSubscriptionRequest req) {
        UserSubscription sub = repository.findByIdAndUserId(req.id(), user.getId())
                .orElseThrow(() -> new BadRequestException("订阅不存在"));
        if (req.name() != null && !req.name().equals(sub.getName())) {
            if (repository.existsByUserIdAndName(user.getId(), req.name())) {
                throw new BadRequestException("已存在同名订阅: " + req.name());
            }
            sub.setName(req.name());
        }
        if (req.prompt() != null) sub.setPrompt(req.prompt());
        if (req.frequency() != null) sub.setFrequency(req.frequency());
        if (req.dayOfWeek() != null) sub.setDayOfWeek(req.dayOfWeek());
        if (req.hourUtc() != null) sub.setHourUtc(req.hourUtc().shortValue());
        if (req.minuteUtc() != null) sub.setMinuteUtc(req.minuteUtc().shortValue());
        // Recompute next execution after schedule change
        sub.setNextExecuteAt(computeNextExecuteAt(
                sub.getFrequency(), sub.getHourUtc(), sub.getMinuteUtc(), sub.getDayOfWeek()));
        log.info("subscription updated, userId={} id={}", user.getId(), req.id());
        return toResponse(sub);
    }

    /** Internal variant used by Python agent tool — accepts userId directly. */
    @Transactional(timeout = 30)
    public SubscriptionResponse updateInternal(Long userId, UpdateSubscriptionRequest req) {
        UserSubscription sub = repository.findByIdAndUserId(req.id(), userId)
                .orElseThrow(() -> new BadRequestException("订阅不存在"));
        if (req.name() != null && !req.name().equals(sub.getName())) {
            if (repository.existsByUserIdAndName(userId, req.name())) {
                throw new BadRequestException("已存在同名订阅: " + req.name());
            }
            sub.setName(req.name());
        }
        if (req.prompt() != null) sub.setPrompt(req.prompt());
        if (req.frequency() != null) sub.setFrequency(req.frequency());
        if (req.dayOfWeek() != null) sub.setDayOfWeek(req.dayOfWeek());
        if (req.hourUtc() != null) sub.setHourUtc(req.hourUtc().shortValue());
        if (req.minuteUtc() != null) sub.setMinuteUtc(req.minuteUtc().shortValue());
        sub.setNextExecuteAt(computeNextExecuteAt(
                sub.getFrequency(), sub.getHourUtc(), sub.getMinuteUtc(), sub.getDayOfWeek()));
        log.info("subscription updated via agent tool, userId={} id={}", userId, req.id());
        return toResponse(sub);
    }

    @Transactional(timeout = 30)
    public void delete(User user, Long id) {
        int deleted = repository.deleteByIdAndUserId(id, user.getId());
        if (deleted == 0) throw new BadRequestException("订阅不存在");
        log.info("subscription deleted, userId={} id={}", user.getId(), id);
    }

    @Transactional(timeout = 30)
    public SubscriptionResponse toggle(User user, Long id, boolean enabled) {
        UserSubscription sub = repository.findByIdAndUserId(id, user.getId())
                .orElseThrow(() -> new BadRequestException("订阅不存在"));
        sub.setEnabled(enabled);
        if (enabled) {
            // Re-arm next execution from now when re-enabling
            sub.setNextExecuteAt(computeNextExecuteAt(
                    sub.getFrequency(), sub.getHourUtc(), sub.getMinuteUtc(), sub.getDayOfWeek()));
        }
        return toResponse(sub);
    }

    @Transactional(readOnly = true)
    public SubscriptionListResponse listByUser(Long userId) {
        List<SubscriptionResponse> items = repository
                .findByUserIdOrderByCreatedAtDesc(userId)
                .stream()
                .map(this::toResponse)
                .toList();
        return new SubscriptionListResponse(items);
    }

    // ── Schedule computation ──────────────────────────────────────────────────

    /**
     * Returns the next UTC instant at which this subscription should fire.
     *
     * <p>For DAILY schedules the next occurrence of {@code hour:minute} UTC is returned
     * (today if not yet reached, tomorrow otherwise).  For WEEKLY, the next
     * occurrence of {@code dayOfWeek} at {@code hour:minute} UTC.
     */
    public static Instant computeNextExecuteAt(
            String frequency, int hourUtc, int minuteUtc, Short dayOfWeek) {
        ZonedDateTime now = ZonedDateTime.now(ZoneOffset.UTC);
        ZonedDateTime candidate = now.toLocalDate()
                .atTime(hourUtc, minuteUtc)
                .atZone(ZoneOffset.UTC);

        if ("WEEKLY".equals(frequency)) {
            // DayOfWeek in Java: MONDAY=1 … SUNDAY=7; our convention: 0=Mon … 6=Sun
            DayOfWeek target = DayOfWeek.of((dayOfWeek % 7) + 1);
            int daysUntil = (target.getValue() - now.getDayOfWeek().getValue() + 7) % 7;
            candidate = candidate.plusDays(daysUntil);
            if (!candidate.isAfter(now)) candidate = candidate.plusWeeks(1);
        } else {
            // DAILY
            if (!candidate.isAfter(now)) candidate = candidate.plusDays(1);
        }
        return candidate.toInstant();
    }

    // ── Mapping ───────────────────────────────────────────────────────────────

    SubscriptionResponse toResponse(UserSubscription s) {
        return new SubscriptionResponse(
                s.getId(), s.getName(), s.getPrompt(), s.getFrequency(),
                s.getDayOfWeek(), s.getHourUtc(), s.getMinuteUtc(),
                s.isEnabled(), s.getLastExecutedAt(), s.getNextExecuteAt(), s.getCreatedAt());
    }
}
