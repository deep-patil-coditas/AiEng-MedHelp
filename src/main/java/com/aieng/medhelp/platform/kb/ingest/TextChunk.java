package com.aieng.medhelp.platform.kb.ingest;

/** One chunk before embedding. {@code section} is set for MD only, {@code page} for PDF only. */
public record TextChunk(String text, String section, Integer page) {
}
