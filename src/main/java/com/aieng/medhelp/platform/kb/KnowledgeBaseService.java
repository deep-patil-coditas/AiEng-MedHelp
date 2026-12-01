package com.aieng.medhelp.platform.kb;

import java.util.List;
import java.util.Optional;

import com.aieng.medhelp.platform.api.Chunk;
import com.aieng.medhelp.platform.api.ChunkHit;
import com.aieng.medhelp.platform.api.DocumentView;
import com.aieng.medhelp.platform.api.KbQuery;
import com.aieng.medhelp.platform.api.KnowledgeBase;
import org.springframework.stereotype.Service;

/** Stub (test-first). */
@Service
class KnowledgeBaseService implements KnowledgeBase {

    @Override
    public List<ChunkHit> search(KbQuery query) {
        return List.of();
    }

    @Override
    public List<Chunk> chunksOf(String docId) {
        return List.of();
    }

    @Override
    public Optional<DocumentView> document(String docId) {
        return Optional.empty();
    }
}
