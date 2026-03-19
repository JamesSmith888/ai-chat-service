package org.jim.aichatservice.memory.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MemoryDeleteRequest(
        @NotBlank @Size(max = 50)  String memoryType,
        @NotBlank @Size(max = 255) String namespace,
        @NotBlank @Size(max = 255) String memKey
) {}
