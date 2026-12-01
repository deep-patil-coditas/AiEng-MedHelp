package com.aieng.medhelp.platform.kb;

import static com.aieng.medhelp.platform.kb.store.ChunkMetadata.CHUNK_INDEX;
import static com.aieng.medhelp.platform.kb.store.ChunkMetadata.CONTENT_HASH;
import static com.aieng.medhelp.platform.kb.store.ChunkMetadata.DISEASES;
import static com.aieng.medhelp.platform.kb.store.ChunkMetadata.DOC_ID;
import static com.aieng.medhelp.platform.kb.store.ChunkMetadata.PAGE;
import static com.aieng.medhelp.platform.kb.store.ChunkMetadata.SECTION;
import static com.aieng.medhelp.platform.kb.store.ChunkMetadata.SOURCE;
import static com.aieng.medhelp.platform.kb.store.ChunkMetadata.TITLE;
import static com.aieng.medhelp.platform.kb.store.ChunkMetadata.TYPE;
import static com.aieng.medhelp.platform.kb.store.ChunkMetadata.UPLOADED_AT;
import static com.aieng.medhelp.platform.kb.store.ChunkMetadata.UPLOADED_BY;
import static com.aieng.medhelp.platform.kb.store.ChunkMetadata.YEAR;

import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.locks.ReentrantLock;

import com.aieng.medhelp.platform.api.DocumentView;
import com.aieng.medhelp.platform.kb.catalog.DocumentEntity;
import com.aieng.medhelp.platform.kb.catalog.DocumentRepository;
import com.aieng.medhelp.platform.kb.ingest.FileFormat;
import com.aieng.medhelp.platform.kb.ingest.MarkdownChunker;
import com.aieng.medhelp.platform.kb.ingest.TextChunk;
import com.aieng.medhelp.platform.kb.ingest.TextExtractor;
import com.aieng.medhelp.platform.kb.ingest.WindowChunker;
import com.aieng.medhelp.platform.kb.store.ChunkMetadata;
import com.aieng.medhelp.platform.kb.store.ChunkVectorStore;
import com.aieng.medhelp.platform.kb.store.VectorStorePersister;
import com.aieng.medhelp.platform.web.ApiException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.stereotype.Component;

/**
 * The single write path for seeds and uploads, serialised by one lock (PLAT-S08): hash → duplicate check →
 * extract → chunk → embed all → add → save (rolled back on failure) → catalog row. Also deletes.
 */
@Component
public class DocumentIndexer {

    private static final Logger log = LoggerFactory.getLogger(DocumentIndexer.class);

    private final ReentrantLock lock = new ReentrantLock();
    private final ChunkVectorStore store;
    private final VectorStorePersister persister;
    private final DocumentRepository documents;
    private final TextExtractor extractor;
    private final MarkdownChunker markdownChunker;
    private final WindowChunker windowChunker;
    private final EmbeddingModel embeddingModel;

    DocumentIndexer(ChunkVectorStore store, VectorStorePersister persister, DocumentRepository documents,
                    TextExtractor extractor, MarkdownChunker markdownChunker, WindowChunker windowChunker,
                    EmbeddingModel embeddingModel) {
        this.store = store;
        this.persister = persister;
        this.documents = documents;
        this.extractor = extractor;
        this.markdownChunker = markdownChunker;
        this.windowChunker = windowChunker;
        this.embeddingModel = embeddingModel;
    }

    /** Indexes and saves the store file (uploads). */
    public DocumentView index(NewDocument doc) {
        return index(doc, true);
    }

    /**
     * Indexes one document. With {@code persist=false} the caller saves the store later (seed loading saves once).
     */
    public DocumentView index(NewDocument doc, boolean persist) {
        lock.lock();
        try {
            String hash = sha256(doc.bytes());
            Optional<DocumentEntity> existing = documents.findByContentHash(hash);
            if (existing.isPresent()) {
                throw ApiException.duplicate(existing.get().getDocId());
            }
            List<TextChunk> chunks = chunk(doc);
            if (chunks.isEmpty()) {
                throw ApiException.noExtractableText();
            }
            List<float[]> vectors = embeddingModel.embed(chunks.stream().map(TextChunk::text).toList());

            DocumentView view = new DocumentView(doc.docId(), doc.title(), List.copyOf(doc.diseases()), doc.type(),
                    doc.source(), doc.year(), doc.uploadedBy(), doc.uploadedAt(), chunks.size(), hash);
            List<Document> docs = new ArrayList<>(chunks.size());
            for (int i = 0; i < chunks.size(); i++) {
                docs.add(new Document(ChunkMetadata.chunkId(doc.docId(), i), chunks.get(i).text(),
                        metadata(view, chunks.get(i), i)));
            }
            store.addEmbedded(docs, vectors);
            if (persist) {
                try {
                    persister.save();
                } catch (RuntimeException e) {
                    store.removeDoc(doc.docId());
                    throw e;
                }
            }
            documents.save(DocumentEntity.of(view));
            log.info("Indexed document docId={} title=\"{}\" chunkCount={} username={}", view.docId(), view.title(),
                    view.chunkCount(), view.uploadedBy());
            return view;
        } finally {
            lock.unlock();
        }
    }

    /** Removes the document's chunks and catalog row, then saves the store. Returns false for an unknown docId. */
    public boolean delete(String docId) {
        lock.lock();
        try {
            if (!documents.existsById(docId)) {
                return false;
            }
            store.removeDoc(docId);
            persister.save();
            documents.deleteById(docId);
            return true;
        } finally {
            lock.unlock();
        }
    }

    /** Saves the store file under the write lock. */
    public void save() {
        lock.lock();
        try {
            persister.save();
        } finally {
            lock.unlock();
        }
    }

    private List<TextChunk> chunk(NewDocument doc) {
        List<TextExtractor.PageText> pages = extractor.extract(doc.bytes(), doc.format());
        if (doc.format() == FileFormat.MD) {
            return markdownChunker.chunk(pages.get(0).text());
        }
        List<TextChunk> out = new ArrayList<>();
        for (TextExtractor.PageText p : pages) {
            out.addAll(windowChunker.chunk(p.text(), p.page()));
        }
        return out;
    }

    private static Map<String, Object> metadata(DocumentView v, TextChunk chunk, int index) {
        Map<String, Object> m = new HashMap<>();
        m.put(DOC_ID, v.docId());
        m.put(TITLE, v.title());
        m.put(DISEASES, List.copyOf(v.diseases()));
        m.put(TYPE, v.type().name());
        if (v.year() != null) {
            m.put(YEAR, v.year());
        }
        if (v.source() != null) {
            m.put(SOURCE, v.source());
        }
        if (chunk.section() != null) {
            m.put(SECTION, chunk.section());
        }
        if (chunk.page() != null) {
            m.put(PAGE, chunk.page());
        }
        m.put(CHUNK_INDEX, index);
        m.put(UPLOADED_BY, v.uploadedBy());
        m.put(UPLOADED_AT, v.uploadedAt().toString());
        m.put(CONTENT_HASH, v.contentHash());
        return m;
    }

    static String sha256(byte[] bytes) {
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(bytes));
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }
}
