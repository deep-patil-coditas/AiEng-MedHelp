package com.aieng.medhelp.platform.kb.ingest;

import java.util.List;

/** Fixed token windows for TXT and per-page PDF (PLAT-S16). */
public final class WindowChunker {

    public WindowChunker(TokenCounter tokens, int chunkSize, int overlap) {
    }

    /** Windows over {@code text}; {@code page} is copied to every chunk (null for TXT). */
    public List<TextChunk> chunk(String text, Integer page) {
        return List.of(); // stub (test-first)
    }
}
