package com.aieng.medhelp.platform.kb.ingest;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

import com.aieng.medhelp.platform.support.TestFiles;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

/** Unit tests with real jtokkit cl100k_base and the default 200/30. */
class MarkdownChunkerTest {

    static final int SIZE = 200;
    static final int OVERLAP = 30;

    private final TokenCounter tokens = new TokenCounter();
    private final MarkdownChunker chunker = new MarkdownChunker(tokens, SIZE, OVERLAP);

    private static String classpath(String path) throws IOException {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8).replace("\r\n", "\n");
        }
    }

    /** Text after the first line (the {@code ## heading} line). */
    private static String body(String chunkText) {
        int nl = chunkText.indexOf('\n');
        return nl < 0 ? "" : chunkText.substring(nl + 1);
    }

    private int[] tail(int[] a, int n) {
        return Arrays.copyOfRange(a, a.length - n, a.length);
    }

    @Test
    @DisplayName("PLAT-T27 TB FACT sheet chunks follow the ## sections in order, each ≤ 200 tokens")
    void tbFactSheetSections() throws IOException {
        List<TextChunk> chunks = chunker.chunk(classpath("seed/facts/tuberculosis.md"));

        List<String> distinct = new ArrayList<>();
        for (TextChunk c : chunks) {
            if (distinct.isEmpty() || !distinct.get(distinct.size() - 1).equals(c.section())) {
                distinct.add(c.section());
            }
            assertThat(tokens.count(c.text())).as("tokens of chunk in " + c.section()).isLessThanOrEqualTo(SIZE);
            assertThat(c.page()).isNull();
        }
        assertThat(distinct).containsExactly("intro", "Mortality", "Key symptoms", "Risk factors",
                "Diagnostic criteria", "Red flags", "Recommended investigations");
    }

    @Test
    @DisplayName("PLAT-T28 ### headings stay inside their ## section")
    void subHeadingsStayInSection() {
        String md = "## Workup\n\n### Imaging\n\nCT chest with contrast.\n\n### Labs\n\nFull blood count and cultures.\n";
        List<TextChunk> chunks = chunker.chunk(md);

        assertThat(chunks).isNotEmpty();
        assertThat(chunks).allSatisfy(c -> assertThat(c.section()).isEqualTo("Workup"));
        String all = String.join("\n", chunks.stream().map(TextChunk::text).toList());
        assertThat(all).contains("### Imaging", "CT chest with contrast.", "### Labs", "Full blood count and cultures.");
    }

    @Test
    @DisplayName("PLAT-T29 a long section is sub-split with the heading repeated and a 30-token body overlap")
    void longSectionIsSubSplit() {
        int n = 100;
        while (tokens.count(TestFiles.numberedWords(n)) < 500) {
            n += 10;
        }
        String sectionBody = TestFiles.numberedWords(n);
        List<TextChunk> chunks = chunker.chunk("## History\n" + sectionBody + "\n");

        assertThat(chunks).hasSizeGreaterThanOrEqualTo(3);
        List<int[]> bodies = new ArrayList<>();
        for (TextChunk c : chunks) {
            assertThat(c.section()).isEqualTo("History");
            assertThat(c.text()).startsWith("## History");
            assertThat(tokens.count(c.text())).isLessThanOrEqualTo(SIZE);
            bodies.add(tokens.encode(body(c.text())));
        }
        List<Integer> union = new ArrayList<>();
        for (int i = 0; i < bodies.size(); i++) {
            int[] b = bodies.get(i);
            if (i > 0) {
                assertThat(Arrays.copyOf(b, OVERLAP)).as("overlap %d→%d", i - 1, i)
                        .isEqualTo(tail(bodies.get(i - 1), OVERLAP));
            }
            for (int k = i == 0 ? 0 : OVERLAP; k < b.length; k++) {
                union.add(b[k]);
            }
        }
        assertThat(union).containsExactlyElementsOf(Arrays.stream(tokens.encode(sectionBody)).boxed().toList());
    }

    @Test
    @DisplayName("PLAT-T30 MD without any ## heading is all section intro")
    void noHeadingIsIntro() {
        List<TextChunk> chunks = chunker.chunk("# Title\n\nSome notes about fever.\n\n### Detail\n\nMore text.\n");

        assertThat(chunks).isNotEmpty();
        assertThat(chunks).allSatisfy(c -> assertThat(c.section()).isEqualTo("intro"));
    }
}
