package org.jim.aichatservice.conversation;

import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class ConversationServiceTest {

    @Test
    void searchMetadataReturnsOnlySupplementAllowList() {
        Map<String, Object> metadata = Map.of(
                "isSupplement", true,
                "supplementId", "sup-1",
                "supplementMode", "steer",
                "supplementAcknowledged", true,
                "supplementAutoSent", false,
                "usage", Map.of("totalTokens", 100),
                "planSteps", "large payload",
                "citations", "not for search hits"
        );

        Map<String, Object> out = ConversationService.searchMetadata(metadata);

        assertThat(out).containsEntry("isSupplement", true);
        assertThat(out).containsEntry("supplementId", "sup-1");
        assertThat(out).containsEntry("supplementMode", "steer");
        assertThat(out).containsEntry("supplementAcknowledged", true);
        assertThat(out).containsEntry("supplementAutoSent", false);
        assertThat(out).doesNotContainKeys("usage", "planSteps", "citations");
    }

    @Test
    void searchMetadataReturnsEmptyMapForUnrelatedMetadata() {
        Map<String, Object> out = ConversationService.searchMetadata(
                Map.of("usage", Map.of("totalTokens", 100))
        );

        assertThat(out).isEmpty();
    }

    @Test
    void sanitizeMessageMetadataKeepsOnlySupplementFields() {
        Map<String, Object> out = ConversationService.sanitizeMessageMetadata(Map.of(
                "isSupplement", true,
                "supplementId", "sup-1",
                "_internal", "must not persist",
                "lesson_bad", "reserved",
                "citations", List.of(Map.of("url", "https://example.test"))
        ));

        assertThat(out).containsOnlyKeys("isSupplement", "supplementId");
        assertThat(out).containsEntry("isSupplement", true);
        assertThat(out).containsEntry("supplementId", "sup-1");
    }

    @Test
    void sanitizeGeneratedImagesKeepsCompactAllowList() {
        List<Map<String, Object>> out = ConversationService.sanitizeGeneratedImages(List.of(Map.of(
                "imageUrl", "file:///tmp/a.png",
                "prompt", "p".repeat(600),
                "model", "image-model",
                "aspectRatio", "16:9",
                "cached", true,
                "debug", "drop"
        )));

        assertThat(out).hasSize(1);
        assertThat(out.getFirst()).containsEntry("image_url", "file:///tmp/a.png");
        assertThat(out.getFirst()).containsEntry("model", "image-model");
        assertThat(out.getFirst()).containsEntry("aspect_ratio", "16:9");
        assertThat(out.getFirst()).containsEntry("cached", true);
        assertThat((String) out.getFirst().get("prompt")).hasSizeLessThanOrEqualTo(503);
        assertThat(out.getFirst()).doesNotContainKey("debug");
    }

    @Test
    void sanitizeCitationsKeepsCompactAllowList() {
        List<Map<String, Object>> out = ConversationService.sanitizeCitations(List.of(Map.of(
                "title", "Source",
                "url", "https://example.test/article?tracking=1",
                "snippet", "useful excerpt",
                "thumbnailUrl", "https://example.test/thumb.png",
                "rawHtml", "drop"
        )));

        assertThat(out).hasSize(1);
        assertThat(out.getFirst()).containsEntry("title", "Source");
        assertThat(out.getFirst()).containsEntry("url", "https://example.test/article?tracking=1");
        assertThat(out.getFirst()).containsEntry("snippet", "useful excerpt");
        assertThat(out.getFirst()).containsEntry("thumbnail_url", "https://example.test/thumb.png");
        assertThat(out.getFirst()).doesNotContainKey("rawHtml");
    }

    @Test
    void sanitizeUsageMetadataNormalisesSnakeCase() {
        Map<String, Object> out = ConversationService.sanitizeUsageMetadata(Map.of(
                "total_tokens", 100,
                "request_tokens", 70,
                "response_tokens", 30,
                "context_window", 128000,
                "provider", "drop"
        ));

        assertThat(out).containsEntry("totalTokens", 100);
        assertThat(out).containsEntry("requestTokens", 70);
        assertThat(out).containsEntry("responseTokens", 30);
        assertThat(out).containsEntry("contextWindow", 128000);
        assertThat(out).doesNotContainKey("provider");
    }

    @Test
    void sanitizePlanMetadataKeepsCompactStepSummaries() {
        Map<String, Object> out = ConversationService.sanitizePlanMetadata(Map.of(
                "totalSteps", 2,
                "planSteps", List.of(Map.of(
                        "id", "s1",
                        "title", "Research",
                        "description", "drop long description",
                        "status", "done",
                        "result", "ok"
                ))
        ));

        assertThat(out).containsEntry("totalSteps", 2);
        assertThat(out).containsKey("planSteps");
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> steps = (List<Map<String, Object>>) out.get("planSteps");
        assertThat(steps).hasSize(1);
        assertThat(steps.getFirst()).containsEntry("id", "s1");
        assertThat(steps.getFirst()).containsEntry("title", "Research");
        assertThat(steps.getFirst()).doesNotContainKey("description");
    }
}
