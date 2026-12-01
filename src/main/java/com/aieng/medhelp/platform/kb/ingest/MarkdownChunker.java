package com.aieng.medhelp.platform.kb.ingest;

import java.util.ArrayList;
import java.util.List;

/**
 * Heading-aware MD chunking (PLAT-S15): one chunk per {@code ##} section (text before the first one is
 * {@code intro}; {@code ###} and deeper stay inside). A section over {@code chunkSize} tokens is sub-split into
 * windows that each start with the {@code ## heading} line and share {@code overlap} body tokens.
 */
public final class MarkdownChunker {

    public static final String INTRO = "intro";

    private final TokenCounter tokens;
    private final int chunkSize;
    private final int overlap;

    public MarkdownChunker(TokenCounter tokens, int chunkSize, int overlap) {
        if (chunkSize <= overlap || overlap < 0) {
            throw new IllegalArgumentException("chunkSize must be > overlap >= 0");
        }
        this.tokens = tokens;
        this.chunkSize = chunkSize;
        this.overlap = overlap;
    }

    public List<TextChunk> chunk(String markdown) {
        List<TextChunk> out = new ArrayList<>();
        String section = INTRO;
        String heading = null;
        StringBuilder body = new StringBuilder();
        for (String line : markdown.replace("\r\n", "\n").replace('\r', '\n').split("\n", -1)) {
            if (line.startsWith("## ")) {
                emit(out, section, heading, body.toString());
                heading = line.strip();
                section = line.substring(3).strip();
                body.setLength(0);
            } else {
                body.append(line).append('\n');
            }
        }
        emit(out, section, heading, body.toString());
        return out;
    }

    private void emit(List<TextChunk> out, String section, String heading, String rawBody) {
        String body = rawBody.strip();
        if (heading == null && body.isEmpty()) {
            return;
        }
        String prefix = heading == null ? "" : heading + "\n";
        String whole = body.isEmpty() ? heading : prefix + body;
        if (tokens.count(whole) <= chunkSize) {
            out.add(new TextChunk(whole, section, null));
            return;
        }
        for (String text : WindowChunker.windows(tokens, body, prefix, chunkSize, overlap)) {
            out.add(new TextChunk(text, section, null));
        }
    }
}
