package org.jim.aichatservice.conversation.dto;

import java.util.List;

public record ConversationSearchResponse(
        List<ConversationSearchHitResponse> hits
) {}