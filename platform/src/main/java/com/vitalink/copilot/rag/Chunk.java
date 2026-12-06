package com.vitalink.copilot.rag;

/** One retrievable unit of a source document. */
public record Chunk(String text, String section, int index) {}
