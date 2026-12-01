package com.aieng.medhelp.platform.kb.store;

import java.util.Map;

import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

/**
 * Delegating embedder that serves vectors computed up front for the documents currently being added, so
 * {@link ChunkVectorStore#addEmbedded} never embeds inside {@code SimpleVectorStore.doAdd} (nothing half-indexed,
 * spec §6). Every other call (e.g. query embedding) goes to the real model.
 */
final class PrecomputedEmbeddingModel implements EmbeddingModel {

    private final EmbeddingModel delegate;
    private final ThreadLocal<Map<String, float[]>> provided = new ThreadLocal<>();

    PrecomputedEmbeddingModel(EmbeddingModel delegate) {
        this.delegate = delegate;
    }

    void provide(Map<String, float[]> vectorsById) {
        provided.set(vectorsById);
    }

    void clear() {
        provided.remove();
    }

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        return delegate.call(request);
    }

    @Override
    public float[] embed(Document document) {
        Map<String, float[]> vectors = provided.get();
        if (vectors != null && vectors.containsKey(document.getId())) {
            return vectors.get(document.getId());
        }
        return delegate.embed(document);
    }

    @Override
    public int dimensions() {
        return delegate.dimensions();
    }
}
