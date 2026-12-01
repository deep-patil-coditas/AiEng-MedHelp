package com.aieng.medhelp.platform.kb.store;

import java.io.File;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

import org.springframework.ai.content.Content;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.SimpleVectorStore;

/**
 * {@link SimpleVectorStore} with: adding pre-embedded chunks (nothing half-indexed, spec §6), removing a whole
 * document, listing all chunks, and similarity search with a Java-side metadata filter (D-session06-A3).
 * Writes are serialised by the caller ({@code DocumentIndexer}'s lock).
 */
public class ChunkVectorStore extends SimpleVectorStore {

    private final PrecomputedEmbeddingModel embeddings;

    public ChunkVectorStore(EmbeddingModel embeddingModel) {
        this(new PrecomputedEmbeddingModel(embeddingModel));
    }

    private ChunkVectorStore(PrecomputedEmbeddingModel embeddings) {
        super(SimpleVectorStore.builder(embeddings));
        this.embeddings = embeddings;
    }

    /** Adds documents whose vectors were already computed ({@code vectors.get(i)} belongs to {@code docs.get(i)}). */
    public void addEmbedded(List<Document> docs, List<float[]> vectors) {
        if (docs.size() != vectors.size()) {
            throw new IllegalArgumentException("One vector per document is required");
        }
        Map<String, float[]> byId = new HashMap<>();
        for (int i = 0; i < docs.size(); i++) {
            byId.put(docs.get(i).getId(), vectors.get(i));
        }
        embeddings.provide(byId);
        try {
            add(docs);
        } catch (RuntimeException e) {
            delete(docs.stream().map(Document::getId).toList());
            throw e;
        } finally {
            embeddings.clear();
        }
    }

    /** Removes every chunk of {@code docId}; returns how many were removed. */
    public int removeDoc(String docId) {
        List<String> ids = new ArrayList<>();
        for (Map.Entry<String, ? extends Content> e : chunks().entrySet()) {
            if (docId.equals(e.getValue().getMetadata().get(ChunkMetadata.DOC_ID))) {
                ids.add(e.getKey());
            }
        }
        if (!ids.isEmpty()) {
            delete(ids);
        }
        return ids.size();
    }

    /** Every stored chunk (id, text, metadata; no score). */
    public List<Document> all() {
        List<Document> out = new ArrayList<>(this.store.size());
        for (Map.Entry<String, ? extends Content> e : chunks().entrySet()) {
            out.add(new Document(e.getKey(), e.getValue().getText(), e.getValue().getMetadata()));
        }
        return out;
    }

    /** The stored chunks seen through the public {@link Content} interface (the content class is package-private). */
    private Map<String, ? extends Content> chunks() {
        return this.store;
    }

    public int size() {
        return this.store.size();
    }

    /** Similarity search over all chunks, keeping those whose metadata passes {@code filter}; best {@code topK}. */
    public List<Document> search(String query, Predicate<Map<String, Object>> filter, int topK) {
        if (this.store.isEmpty()) {
            return List.of();
        }
        List<Document> ranked = similaritySearch(SearchRequest.builder()
                .query(query)
                .topK(this.store.size())
                .similarityThresholdAll()
                .build());
        return ranked.stream().filter(d -> filter.test(d.getMetadata())).limit(topK).toList();
    }

    /** Loads the file into this store, replacing its content but keeping the concurrent map. */
    @Override
    public void load(File file) {
        ChunkVectorStore loaded = new ChunkVectorStore(this.embeddings);
        loaded.loadRaw(file);
        this.store.clear();
        this.store.putAll(loaded.store);
    }

    private void loadRaw(File file) {
        super.load(file);
    }
}
