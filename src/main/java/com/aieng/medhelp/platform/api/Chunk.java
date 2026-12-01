package com.aieng.medhelp.platform.api;

/** One stored chunk (PLAT-S51). {@code id} is {@code <docId>#<n>}; {@code section}/{@code page} are nullable. */
public record Chunk(String id, String docId, int chunkIndex, String section, Integer page, String text) {
}
