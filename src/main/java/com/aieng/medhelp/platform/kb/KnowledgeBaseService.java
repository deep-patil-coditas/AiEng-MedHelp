package com.aieng.medhelp.platform.kb;

import static com.aieng.medhelp.platform.kb.store.ChunkMetadata.CHUNK_INDEX;
import static com.aieng.medhelp.platform.kb.store.ChunkMetadata.DISEASES;
import static com.aieng.medhelp.platform.kb.store.ChunkMetadata.DOC_ID;
import static com.aieng.medhelp.platform.kb.store.ChunkMetadata.PAGE;
import static com.aieng.medhelp.platform.kb.store.ChunkMetadata.SECTION;
import static com.aieng.medhelp.platform.kb.store.ChunkMetadata.TITLE;
import static com.aieng.medhelp.platform.kb.store.ChunkMetadata.TYPE;
import static com.aieng.medhelp.platform.kb.store.ChunkMetadata.YEAR;

import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Predicate;

import com.aieng.medhelp.platform.api.Chunk;
import com.aieng.medhelp.platform.api.ChunkHit;
import com.aieng.medhelp.platform.api.DiseaseNames;
import com.aieng.medhelp.platform.api.DocumentType;
import com.aieng.medhelp.platform.api.DocumentView;
import com.aieng.medhelp.platform.api.KbQuery;
import com.aieng.medhelp.platform.api.KnowledgeBase;
import com.aieng.medhelp.platform.config.MedHelpProperties;
import com.aieng.medhelp.platform.kb.catalog.DocumentEntity;
import com.aieng.medhelp.platform.kb.catalog.DocumentRepository;
import com.aieng.medhelp.platform.kb.store.ChunkVectorStore;
import org.springframework.ai.document.Document;
import org.springframework.stereotype.Service;

/** Agent-facing knowledge base access (PLAT-S50, PLAT-S51). */
@Service
class KnowledgeBaseService implements KnowledgeBase {

    static final int MAX_TOP_K = 5;

    private final ChunkVectorStore store;
    private final DocumentRepository documents;
    private final int defaultTopK;

    KnowledgeBaseService(ChunkVectorStore store, DocumentRepository documents, MedHelpProperties props) {
        this.store = store;
        this.documents = documents;
        this.defaultTopK = props.search().topK();
    }

    @Override
    public List<ChunkHit> search(KbQuery q) {
        if (q == null || q.query() == null || q.query().isBlank()) {
            throw new IllegalArgumentException("query must not be blank");
        }
        int topK = q.topK() == null ? Math.min(defaultTopK, MAX_TOP_K) : q.topK();
        if (topK < 1 || topK > MAX_TOP_K) {
            throw new IllegalArgumentException("topK must be between 1 and " + MAX_TOP_K);
        }
        return store.search(q.query(), filter(q), topK).stream().map(KnowledgeBaseService::hit).toList();
    }

    @Override
    public List<Chunk> chunksOf(String docId) {
        return store.all().stream()
                .filter(d -> docId != null && docId.equals(d.getMetadata().get(DOC_ID)))
                .map(KnowledgeBaseService::chunk)
                .sorted(Comparator.comparingInt(Chunk::chunkIndex))
                .toList();
    }

    @Override
    public Optional<DocumentView> document(String docId) {
        return docId == null ? Optional.empty() : documents.findById(docId).map(DocumentEntity::toView);
    }

    private static Predicate<Map<String, Object>> filter(KbQuery q) {
        String disease = DiseaseNames.normalise(q.disease());
        Predicate<Map<String, Object>> p = m -> true;
        if (disease != null && !disease.isEmpty()) {
            p = p.and(m -> m.get(DISEASES) instanceof List<?> l && l.contains(disease));
        }
        if (q.type() != null) {
            String type = q.type().name();
            p = p.and(m -> type.equals(m.get(TYPE)));
        }
        if (q.yearFrom() != null) {
            int from = q.yearFrom();
            p = p.and(m -> m.get(YEAR) instanceof Number n && n.intValue() >= from);
        }
        return p;
    }

    private static ChunkHit hit(Document d) {
        Map<String, Object> m = d.getMetadata();
        return new ChunkHit((String) m.get(DOC_ID), (String) m.get(TITLE), DocumentType.valueOf((String) m.get(TYPE)),
                m.get(YEAR) instanceof Number n ? n.intValue() : null, (String) m.get(SECTION), d.getText(),
                d.getScore() == null ? 0.0 : d.getScore());
    }

    private static Chunk chunk(Document d) {
        Map<String, Object> m = d.getMetadata();
        return new Chunk(d.getId(), (String) m.get(DOC_ID), ((Number) m.get(CHUNK_INDEX)).intValue(),
                (String) m.get(SECTION), m.get(PAGE) instanceof Number n ? n.intValue() : null, d.getText());
    }
}
