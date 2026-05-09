package org.jim.aichatservice.conversation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record ConversationThreadRequest(
        @NotBlank @Size(max = 64) String threadId,
        Boolean includeMessages,
        @Min(1) @Max(500) Integer messageLimit
) {}