package org.jim.aichatservice.memory.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MemoryListByTypeRequest(
        @NotBlank @Size(max = 50) String memoryType
) {}
