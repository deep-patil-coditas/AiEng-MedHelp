package com.aieng.medhelp.platform.api;

import java.time.Instant;
import java.util.List;

/** Document metadata without chunk text (PLAT-S20, PLAT-S21). {@code source} and {@code year} are nullable. */
public record DocumentView(String docId, String title, List<String> diseases, DocumentType type, String source,
                           Integer year, String uploadedBy, Instant uploadedAt, int chunkCount, String contentHash) {
}
