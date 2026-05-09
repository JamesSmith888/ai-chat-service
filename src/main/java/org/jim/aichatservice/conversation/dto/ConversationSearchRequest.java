package org.jim.aichatservice.conversation.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ConversationSearchRequest(
        @NotBlank @Size(max = 500) String query,
        @Min(1) @Max(20) Integer limit,
        Boolean includeGeneratedImages
) {}