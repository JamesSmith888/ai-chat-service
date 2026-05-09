package org.jim.aichatservice.conversation.dto;

import java.util.List;

public record ConversationListResponse(
        List<ConversationResponse> conversations
) {}