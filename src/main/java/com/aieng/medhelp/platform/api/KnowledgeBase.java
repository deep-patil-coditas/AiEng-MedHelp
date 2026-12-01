package com.aieng.medhelp.platform.api;

import java.util.List;
import java.util.Optional;

/** Read-only knowledge-base access for the agent modules (PLAT-S50, PLAT-S51). */
public interface KnowledgeBase {

    /** Similarity search with optional filters; at most topK hits, best first. */
    List<ChunkHit> search(KbQuery query);

    /** All chunks of a document in chunkIndex order; empty for an unknown docId. */
    List<Chunk> chunksOf(String docId);

    Optional<DocumentView> document(String docId);
}
