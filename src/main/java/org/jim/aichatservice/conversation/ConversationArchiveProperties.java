package org.jim.aichatservice.conversation;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@Validated
@ConfigurationProperties(prefix = "conversation.archive")
public record ConversationArchiveProperties(
        @Min(1) @Max(500) int messageWindowLimit
) {
    public ConversationArchiveProperties {
        if (messageWindowLimit == 0) {
            messageWindowLimit = 100;
        }
    }
}