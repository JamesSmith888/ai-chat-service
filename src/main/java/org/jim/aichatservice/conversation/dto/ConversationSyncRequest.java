package org.jim.aichatservice.conversation.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ConversationSyncRequest(
        @NotBlank @Size(max = 64) String threadId,
        @NotBlank @Size(max = 256) String title,
        @Size(max = 128) String workspaceId,
        @Size(max = 50) String source,
        @Valid @Size(max = 200) List<ConversationMessageSyncRequest> messages
) {}