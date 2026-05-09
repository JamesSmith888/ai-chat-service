package org.jim.aichatservice.conversation.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record ConversationListRequest(
        @Min(1) @Max(100) Integer limit
) {}