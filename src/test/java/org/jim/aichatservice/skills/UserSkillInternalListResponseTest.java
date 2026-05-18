package org.jim.aichatservice.skills;

import org.jim.aichatservice.skills.dto.UserSkillInternalListResponse;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class UserSkillInternalListResponseTest {

    @Test
    void internalSkillItemCarriesAllowedTools() {
        var item = new UserSkillInternalListResponse.UserSkillInternalItem(
                "apollo-http-config",
                "Use Apollo over HTTP.",
                "# Apollo",
                "Needs desktop network access.",
                Map.<String, Object>of("requiredEnv", "GRAYLOG_TOKEN", "allowedHosts", "graylog.example.com"),
                "desktop__http_request",
                List.of("references/apollo.md")
        );

            assertThat(item.compatibility()).isEqualTo("Needs desktop network access.");
            assertThat(item.metadata()).containsEntry("requiredEnv", "GRAYLOG_TOKEN");
        assertThat(item.allowedTools()).isEqualTo("desktop__http_request");
        assertThat(item.files()).containsExactly("references/apollo.md");
    }
}
