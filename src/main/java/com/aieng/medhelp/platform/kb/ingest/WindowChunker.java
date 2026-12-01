package com.aieng.medhelp.platform.kb.ingest;

import java.util.ArrayList;
import java.util.List;

/** Fixed token windows for TXT and per-page PDF (PLAT-S16). */
public final class WindowChunker {

    private final TokenCounter tokens;
    private final int chunkSize;
    private final int overlap;

    public WindowChunker(TokenCounter tokens, int chunkSize, int overlap) {
        if (chunkSize <= overlap || overlap < 0) {
            throw new IllegalArgumentException("chunkSize must be > overlap >= 0");
        }
        this.tokens = tokens;
        this.chunkSize = chunkSize;
        this.overlap = overlap;
    }

    /** Windows over {@code text}; {@code page} is copied to every chunk (null for TXT). */
    public List<TextChunk> chunk(String text, Integer page) {
        List<TextChunk> out = new ArrayList<>();
        for (String window : windows(tokens, text.strip(), "", chunkSize, overlap)) {
            out.add(new TextChunk(window, null, page));
        }
        return out;
    }

    /**
     * Splits {@code body} into token windows of at most {@code size} tokens including {@code prefix}, where
     * consecutive windows share {@code overlap} body tokens. Each returned text is {@code prefix + window}.
     */
    static List<String> windows(TokenCounter tokens, String body, String prefix, int size, int overlap) {
        List<String> out = new ArrayList<>();
        int[] t = tokens.encode(body);
        if (t.length == 0) {
            return out;
        }
        int window = size - tokens.count(prefix);
        if (window <= overlap) {
            throw new IllegalArgumentException("Heading too long for chunk size: " + prefix.strip());
        }
        int start = 0;
        while (true) {
            int end = Math.min(start + window, t.length);
            String text = prefix + tokens.decode(t, start, end);
            // Re-tokenising at the prefix/body seam can differ slightly; shrink until the whole chunk fits.
            while (tokens.count(text) > size && end > start + overlap + 1) {
                end--;
                text = prefix + tokens.decode(t, start, end);
            }
            if (!text.isBlank()) {
                out.add(text);
            }
            if (end >= t.length) {
                return out;
            }
            start = end - overlap;
        }
    }
}
