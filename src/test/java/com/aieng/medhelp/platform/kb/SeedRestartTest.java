package com.aieng.medhelp.platform.kb;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;

import com.aieng.medhelp.platform.api.KnowledgeBase;
import com.aieng.medhelp.platform.support.Apps;
import com.aieng.medhelp.platform.support.FakeEmbeddingModel;
import com.aieng.medhelp.platform.support.Http;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.ConfigurableApplicationContext;

/** Restart-style tests (D-session05-A4): the app is started twice on the same store file. */
class SeedRestartTest {

    @Test
    @DisplayName("PLAT-T12 a deleted seed document is re-indexed (and only it) at the next startup")
    void deletedSeedComesBack(@TempDir Path dir) {
        Path store = dir.resolve("vector-store.json");
        try (ConfigurableApplicationContext first = Apps.start(store)) {
            assertThat(new Http(first).delete("/api/documents/seed-fact-dengue", "admin").statusCode()).isEqualTo(204);
        }

        try (ConfigurableApplicationContext second = Apps.start(store)) {
            Http http = new Http(second);
            assertThat(http.get("/api/documents/seed-fact-dengue", "doctor").statusCode()).isEqualTo(200);
            int dengueChunks = second.getBean(KnowledgeBase.class).chunksOf("seed-fact-dengue").size();
            FakeEmbeddingModel embedder = Apps.embedder(second);
            assertThat(dengueChunks).isPositive();
            assertThat(embedder.embeddedTexts()).isEqualTo(dengueChunks);
        }
    }
}
