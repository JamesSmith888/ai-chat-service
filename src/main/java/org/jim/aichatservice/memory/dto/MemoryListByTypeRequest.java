package org.jim.aichatservice.memory.dto;

import jakarta.validation.constraints.Size;

public record MemoryListByTypeRequest(
        @Size(max = 50) String memoryType
) {}
