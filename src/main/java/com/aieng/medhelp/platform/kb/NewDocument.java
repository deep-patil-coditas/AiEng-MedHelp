package com.aieng.medhelp.platform.kb;

import java.time.Instant;
import java.util.List;

import com.aieng.medhelp.platform.api.DocumentType;
import com.aieng.medhelp.platform.kb.ingest.FileFormat;

/** A validated document to index (seed or upload). {@code diseases} are already normalised. */
public record NewDocument(String docId, String title, List<String> diseases, DocumentType type, String source,
                          Integer year, String uploadedBy, Instant uploadedAt, FileFormat format, byte[] bytes) {
}
