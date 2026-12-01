package com.aieng.medhelp.platform.support;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.atomic.AtomicInteger;

import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;

/**
 * Deterministic 384-dim word-hash embedder (test.md "Shared fixtures", D-session05-Q1).
 * Lower-cases, splits on {@code [^a-z0-9]+}, adds 1.0 at {@code floorMod(token.hashCode(), 384)} per token,
 * L2-normalises. Text without tokens → unit vector e0. Counts calls and embedded texts; can be set to throw on
 * text containing {@code failembed}.
 */
public class FakeEmbeddingModel implements EmbeddingModel {

    public static final int DIMENSIONS = 384;
    public static final String FAIL_MARKER = "failembed";

    private final AtomicInteger calls = new AtomicInteger();
    private final AtomicInteger embeddedTexts = new AtomicInteger();
    private volatile boolean failOnMarker;

    @Override
    public EmbeddingResponse call(EmbeddingRequest request) {
        calls.incrementAndGet();
        List<Embedding> results = new ArrayList<>();
        int i = 0;
        for (String text : request.getInstructions()) {
            results.add(new Embedding(vector(text), i++));
        }
        return new EmbeddingResponse(results);
    }

    @Override
    public float[] embed(Document document) {
        return call(new EmbeddingRequest(List.of(document.getText()), null)).getResult().getOutput();
    }

    @Override
    public int dimensions() {
        return DIMENSIONS;
    }

    public float[] vector(String text) {
        embeddedTexts.incrementAndGet();
        String lower = text.toLowerCase(Locale.ROOT);
        if (failOnMarker && lower.contains(FAIL_MARKER)) {
            throw new IllegalStateException("FakeEmbeddingModel: forced failure");
        }
        float[] v = new float[DIMENSIONS];
        boolean any = false;
        for (String token : lower.split("[^a-z0-9]+")) {
            if (token.isEmpty()) {
                continue;
            }
            v[Math.floorMod(token.hashCode(), DIMENSIONS)] += 1.0f;
            any = true;
        }
        if (!any) {
            v[0] = 1.0f;
            return v;
        }
        double norm = 0;
        for (float x : v) {
            norm += x * x;
        }
        float n = (float) Math.sqrt(norm);
        for (int k = 0; k < v.length; k++) {
            v[k] /= n;
        }
        return v;
    }

    public int calls() {
        return calls.get();
    }

    /** Number of individual texts embedded (one per chunk or query). */
    public int embeddedTexts() {
        return embeddedTexts.get();
    }

    public void resetCounts() {
        calls.set(0);
        embeddedTexts.set(0);
    }

    public void setFailOnMarker(boolean failOnMarker) {
        this.failOnMarker = failOnMarker;
    }
}
