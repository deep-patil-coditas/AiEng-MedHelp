package com.aieng.medhelp.platform.kb;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

import com.aieng.medhelp.platform.api.Chunk;
import com.aieng.medhelp.platform.api.ChunkHit;
import com.aieng.medhelp.platform.api.DocumentType;
import com.aieng.medhelp.platform.api.KbQuery;
import com.aieng.medhelp.platform.api.KnowledgeBase;
import com.aieng.medhelp.platform.support.PlatformTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;

@PlatformTest
class KnowledgeBaseSearchTest {

    @Autowired
    KnowledgeBase kb;

    @Value("${medhelp.vector-store.path}")
    String storePath;

    /** chunkIndex → text of the stored chunks of one document, read from the store file. */
    private Map<Integer, String> storedChunks(String docId) throws IOException {
        JsonNode root = new ObjectMapper().readTree(Path.of(storePath).toFile());
        Map<Integer, String> out = new TreeMap<>();
        root.forEach(c -> {
            if (c.path("metadata").path("docId").asText().equals(docId)) {
                out.put(c.path("metadata").path("chunkIndex").asInt(), c.path("text").asText());
            }
        });
        return out;
    }

    @Test
    @DisplayName("PLAT-T54 search with normalised disease + type filter returns only that document, ≤ 5, best first, full text")
    void filteredSearch() throws IOException {
        List<ChunkHit> hits = kb.search(new KbQuery("mortality", "  TUBERCULOSIS ", DocumentType.FACT, null, null));

        assertThat(hits).isNotEmpty().hasSizeLessThanOrEqualTo(5);
        assertThat(hits).allSatisfy(h -> assertThat(h.docId()).isEqualTo("seed-fact-tuberculosis"));
        for (int i = 1; i < hits.size(); i++) {
            assertThat(hits.get(i).score()).isLessThanOrEqualTo(hits.get(i - 1).score());
        }
        Map<Integer, String> stored = storedChunks("seed-fact-tuberculosis");
        assertThat(hits).allSatisfy(h -> assertThat(stored.values()).contains(h.text()));
    }

    @Test
    @DisplayName("PLAT-T56 topK outside 1..5 or a blank query is rejected; null topK means at most 5")
    void searchArgumentRules() {
        assertThatThrownBy(() -> kb.search(new KbQuery("fever", null, null, null, 0)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> kb.search(new KbQuery("fever", null, null, null, 6)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> kb.search(new KbQuery("   ", null, null, null, null)))
                .isInstanceOf(IllegalArgumentException.class);

        assertThat(kb.search(new KbQuery("fever", null, null, null, null))).isNotEmpty().hasSizeLessThanOrEqualTo(5);
    }

    @Test
    @DisplayName("PLAT-T57 chunksOf returns all chunks in chunkIndex order with the stored text; unknown → empty")
    void chunksOf() throws IOException {
        List<Chunk> chunks = kb.chunksOf("seed-fact-tuberculosis");
        Map<Integer, String> stored = storedChunks("seed-fact-tuberculosis");

        assertThat(chunks).isNotEmpty().hasSize(stored.size());
        for (int i = 0; i < chunks.size(); i++) {
            Chunk c = chunks.get(i);
            assertThat(c.chunkIndex()).isEqualTo(i);
            assertThat(c.id()).isEqualTo("seed-fact-tuberculosis#" + i);
            assertThat(c.docId()).isEqualTo("seed-fact-tuberculosis");
            assertThat(c.text()).isEqualTo(stored.get(i));
        }
        assertThat(kb.chunksOf("nope")).isEmpty();
    }
}
