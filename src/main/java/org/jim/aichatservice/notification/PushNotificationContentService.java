package org.jim.aichatservice.notification;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.jim.aichatservice.common.exception.BadRequestException;
import org.jim.aichatservice.notification.dto.NotificationContentResponse;
import org.jim.aichatservice.notification.dto.NotificationInboxResponse;
import org.jim.aichatservice.user.User;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collections;
import java.util.List;

@Slf4j
@Service
@RequiredArgsConstructor
public class PushNotificationContentService {

    private static final int DEFAULT_PAGE_SIZE = 20;

    private final PushNotificationContentRepository repository;
    private final ObjectMapper objectMapper;

    @Transactional(readOnly = true)
    public NotificationInboxResponse listInbox(Long userId, int page) {
        PageRequest pr = PageRequest.of(page, DEFAULT_PAGE_SIZE,
                Sort.by(Sort.Direction.DESC, "createdAt"));
        Page<PushNotificationContent> pageResult =
                repository.findByUserIdOrderByCreatedAtDesc(userId, pr);
        long unread = repository.countByUserIdAndReadFalse(userId);
        List<NotificationContentResponse> items = pageResult.getContent()
                .stream()
                .map(c -> toResponse(c, false))
                .toList();
        return new NotificationInboxResponse(
                items, unread, pageResult.getTotalElements(),
                page, DEFAULT_PAGE_SIZE, pageResult.getTotalPages());
    }

    @Transactional(readOnly = true)
    public NotificationContentResponse getDetail(Long userId, Long id) {
        PushNotificationContent c = repository.findById(id)
                .filter(n -> n.getUser().getId().equals(userId))
                .orElseThrow(() -> new BadRequestException("通知不存在"));
        return toResponse(c, true);
    }

    @Transactional(timeout = 30)
    public void markRead(Long userId, Long id) {
        int updated = repository.markReadByIdAndUserId(id, userId);
        if (updated == 0) throw new BadRequestException("通知不存在");
    }

    @Transactional(timeout = 30)
    public void markAllRead(Long userId) {
        repository.markAllReadByUserId(userId);
    }

    /** Called by the scheduler after Python returns generated content. */
    @Transactional(timeout = 30)
    public PushNotificationContent save(
            User user,
            UserSubscription subscription,
            String title,
            String content,
            String citationsJson) {
        // Guard against oversized titles produced by LLM output edge-cases.
        String safeTitle = (title != null && title.length() > 200)
                ? title.substring(0, 200) : title;
        PushNotificationContent item = PushNotificationContent.builder()
                .user(user)
                .subscription(subscription)
                .title(safeTitle)
                .content(content)
                .citations(citationsJson != null ? citationsJson : "[]")
                .build();
        return repository.save(item);
    }

    // ── Mapping ───────────────────────────────────────────────────────────────

    private NotificationContentResponse toResponse(PushNotificationContent c, boolean includeFullContent) {
        List<NotificationContentResponse.CitationItem> citationItems = parseCitations(c.getCitations());
        String subscriptionName = c.getSubscription() != null ? c.getSubscription().getName() : null;
        Long subscriptionId = c.getSubscription() != null ? c.getSubscription().getId() : null;
        String summary = c.getContent().length() > 200
                ? c.getContent().substring(0, 200) + "…"
                : c.getContent();
        return new NotificationContentResponse(
                String.valueOf(c.getId()),
                subscriptionId != null ? String.valueOf(subscriptionId) : null,
                subscriptionName,
                c.getTitle(),
                summary,
                includeFullContent ? c.getContent() : "",
                citationItems,
                c.isRead(),
                c.getCreatedAt());
    }

    @SuppressWarnings("unchecked")
    private List<NotificationContentResponse.CitationItem> parseCitations(String json) {
        if (json == null || json.isBlank() || "[]".equals(json)) {
            return Collections.emptyList();
        }
        try {
            List<java.util.Map<String, String>> raw = objectMapper.readValue(
                    json, new TypeReference<>() {});
            return raw.stream()
                    .map(m -> new NotificationContentResponse.CitationItem(
                            m.getOrDefault("title", ""),
                            m.getOrDefault("url", ""),
                            m.getOrDefault("snippet", "")))
                    .toList();
        } catch (Exception e) {
            log.warn("failed to parse citations json, returning empty list", e);
            return Collections.emptyList();
        }
    }
}
