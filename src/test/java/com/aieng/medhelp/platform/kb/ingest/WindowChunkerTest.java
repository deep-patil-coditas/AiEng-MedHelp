package com.aieng.medhelp.platform.kb.ingest;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Arrays;
import java.util.List;

import com.aieng.medhelp.platform.support.TestFiles;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class WindowChunkerTest {

    private final TokenCounter tokens = new TokenCounter();
    private final WindowChunker chunker = new WindowChunker(tokens, 200, 30);

    @Test
    @DisplayName("PLAT-T31 TXT is split into ≤ 200-token windows with a 30-token overlap, no section or page")
    void txtWindows() {
        int n = 100;
        while (tokens.count(TestFiles.numberedWords(n)) < 450) {
            n += 10;
        }
        String text = TestFiles.numberedWords(n);
        List<TextChunk> chunks = chunker.chunk(text, null);

        assertThat(chunks).hasSizeGreaterThanOrEqualTo(3);
        int[] previous = null;
        for (TextChunk c : chunks) {
            assertThat(c.section()).isNull();
            assertThat(c.page()).isNull();
            int[] t = tokens.encode(c.text());
            assertThat(t.length).isLessThanOrEqualTo(200);
            if (previous != null) {
                assertThat(Arrays.copyOf(t, 30)).isEqualTo(Arrays.copyOfRange(previous, previous.length - 30, previous.length));
            }
            previous = t;
        }
    }
}
