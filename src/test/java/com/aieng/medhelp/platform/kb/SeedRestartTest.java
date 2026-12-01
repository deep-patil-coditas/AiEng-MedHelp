package com.aieng.medhelp.platform.kb;

import static org.assertj.core.api.Assertions.assertThat;

import java.net.http.HttpResponse;
import java.nio.file.Path;

import com.aieng.medhelp.platform.api.KnowledgeBase;
import com.aieng.medhelp.platform.support.Apps;
import com.aieng.medhelp.platform.support.FakeEmbeddingModel;
import com.aieng.medhelp.platform.support.Http;
import com.aieng.medhelp.platform.support.TestFiles;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.ConfigurableApplicationContext;

/** Restart-style tests (D-session05-A4): the app is started twice on the same store file. */
class SeedRestartTest {

    @Test
    @DisplayName("PLAT-T11 a restart rebuilds the catalog from the store file: upload kept, no re-embedding, registry empty")
    void restartKeepsUploadsAndResetsRegistry(@TempDir Path dir) throws Exception {
        Path store = dir.resolve("vector-store.json");
        ObjectMapper json = new ObjectMapper();
        String docId;
        JsonNode uploadedView;
        try (ConfigurableApplicationContext first = Apps.start(store)) {
            Http http = new Http(first);
            HttpResponse<String> created = http.uploadMd("leptospirosis.md", TestFiles.leptospirosisMd(),
                    TestFiles.LEPTOSPIROSIS_TITLE, "Leptospirosis", "FACT", "2024", "doctor");
            assertThat(created.statusCode()).isEqualTo(201);
            docId = json.readTree(created.body()).path("docId").asText();
            uploadedView = json.readTree(http.get("/api/documents/" + docId, "doctor").body());
            assertThat(http.get("/api/diseases/tuberculosis", "doctor").statusCode()).isEqualTo(200);
            assertThat(json.readTree(http.get("/api/registry", "admin").body()).path("totalElements").asInt())
                    .isEqualTo(1);
        }

        try (ConfigurableApplicationContext second = Apps.start(store)) {
            Http http = new Http(second);
            assertThat(json.readTree(http.get("/api/documents", "doctor").body())).hasSize(19);
            assertThat(json.readTree(http.get("/api/documents/" + docId, "doctor").body())).isEqualTo(uploadedView);
            assertThat(Apps.embedder(second).calls()).isZero();
            assertThat(json.readTree(http.get("/api/registry", "admin").body()).path("totalElements").asInt())
                    .isZero();
        }
    }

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
