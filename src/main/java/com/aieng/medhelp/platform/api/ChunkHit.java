package com.aieng.medhelp.platform.api;

/** One search hit with the full chunk text (PLAT-S50). {@code year} and {@code section} are nullable. */
public record ChunkHit(String docId, String title, DocumentType type, Integer year, String section, String text,
                       double score) {
}
