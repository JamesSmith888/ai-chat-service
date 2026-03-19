package org.jim.aichatservice.memory.dto;

/** Used by the user-facing list endpoint to optionally filter by memory type. */
public record MemoryUserListRequest(String memoryType) {} // nullable — null = all types
