package org.jim.aichatservice.conversation.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ConversationDeleteRequest(
        @NotBlank @Size(max = 64) String threadId
) {}