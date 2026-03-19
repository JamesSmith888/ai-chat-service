package org.jim.aichatservice.memory.dto;

/** Response body for the user-facing GET + DELETE + CLEAR family. */
public record MemoryOperationResponse(boolean success, String message) {}
