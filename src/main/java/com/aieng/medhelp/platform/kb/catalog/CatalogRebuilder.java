package com.aieng.medhelp.platform.kb.catalog;

import static com.aieng.medhelp.platform.kb.store.ChunkMetadata.CONTENT_HASH;
import static com.aieng.medhelp.platform.kb.store.ChunkMetadata.DISEASES;
import static com.aieng.medhelp.platform.kb.store.ChunkMetadata.DOC_ID;
import static com.aieng.medhelp.platform.kb.store.ChunkMetadata.SOURCE;
import static com.aieng.medhelp.platform.kb.store.ChunkMetadata.TITLE;
import static com.aieng.medhelp.platform.kb.store.ChunkMetadata.TYPE;
import static com.aieng.medhelp.platform.kb.store.ChunkMetadata.UPLOADED_AT;
import static com.aieng.medhelp.platform.kb.store.ChunkMetadata.UPLOADED_BY;
import static com.aieng.medhelp.platform.kb.store.ChunkMetadata.YEAR;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import com.aieng.medhelp.platform.api.DocumentType;
import com.aieng.medhelp.platform.api.DocumentView;
import com.aieng.medhelp.platform.kb.store.ChunkVectorStore;
import org.springframework.ai.document.Document;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/** Rebuilds the H2 document catalog from chunk metadata (PLAT-S07 step 2). */
@Component
public class CatalogRebuilder {

    private final ChunkVectorStore store;
    private final DocumentRepository documents;

    CatalogRebuilder(ChunkVectorStore store, DocumentRepository documents) {
        this.store = store;
        this.documents = documents;
    }

    /** Returns the number of documents in the rebuilt catalog. */
    @Transactional
    public int rebuild() {
        Map<String, List<Document>> byDoc = new LinkedHashMap<>();
        for (Document chunk : store.all()) {
            byDoc.computeIfAbsent((String) chunk.getMetadata().get(DOC_ID), k -> new java.util.ArrayList<>()).add(chunk);
        }
        documents.deleteAll();
        for (var e : byDoc.entrySet()) {
            documents.save(DocumentEntity.of(view(e.getKey(), e.getValue().get(0).getMetadata(), e.getValue().size())));
        }
        return byDoc.size();
    }

    @SuppressWarnings("unchecked")
    static DocumentView view(String docId, Map<String, Object> m, int chunkCount) {
        return new DocumentView(docId, (String) m.get(TITLE), List.copyOf((List<String>) m.get(DISEASES)),
                DocumentType.valueOf((String) m.get(TYPE)), (String) m.get(SOURCE),
                m.get(YEAR) instanceof Number n ? n.intValue() : null, (String) m.get(UPLOADED_BY),
                Instant.parse((String) m.get(UPLOADED_AT)), chunkCount, (String) m.get(CONTENT_HASH));
    }
}
