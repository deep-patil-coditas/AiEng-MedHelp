package com.aieng.medhelp.platform.kb;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.aieng.medhelp.platform.support.Apps;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.core.NestedExceptionUtils;
import org.springframework.jdbc.core.JdbcTemplate;

/** Restart-style startup tests (D-session05-A4). */
class KnowledgeBaseStartupTest {

    static Set<String> storeDocIds(Path storeFile) throws IOException {
        JsonNode root = new ObjectMapper().readTree(storeFile.toFile());
        Set<String> ids = new HashSet<>();
        root.forEach(chunk -> ids.add(chunk.path("metadata").path("docId").asText()));
        return ids;
    }

    @Test
    @DisplayName("PLAT-T10 first start indexes the 18 seed documents into the catalog and the store file")
    void firstStartIndexesSeeds(@TempDir Path dir) throws IOException {
        Path store = dir.resolve("vector-store.json");
        try (ConfigurableApplicationContext ctx = Apps.start(store)) {
            JdbcTemplate jdbc = ctx.getBean(JdbcTemplate.class);
            assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM documents", Integer.class)).isEqualTo(18);
            Map<String, Object> byType = Map.of(
                    "FACT", jdbc.queryForObject("SELECT COUNT(*) FROM documents WHERE type = 'FACT'", Integer.class),
                    "RESEARCH", jdbc.queryForObject("SELECT COUNT(*) FROM documents WHERE type = 'RESEARCH'", Integer.class));
            assertThat(byType).containsEntry("FACT", 12).containsEntry("RESEARCH", 6);
            assertThat(jdbc.queryForList("SELECT DISTINCT uploaded_by FROM documents", String.class))
                    .containsExactly("seed");

            assertThat(store).exists();
            Set<String> catalogIds = new HashSet<>(jdbc.queryForList("SELECT doc_id FROM documents", String.class));
            assertThat(storeDocIds(store)).hasSize(18).isEqualTo(catalogIds);
        }
    }

    @Test
    @DisplayName("PLAT-T13 a truncated store file fails startup with a message naming the path, file untouched")
    void corruptStoreFailsStartup(@TempDir Path dir) throws IOException {
        Path store = dir.resolve("vector-store.json");
        Files.writeString(store, "{\"seed-fact-dengue#0\": {\"id\": \"seed-fact-dengue#0\", \"text\": \"trunc");
        byte[] before = Files.readAllBytes(store);

        Throwable failure = catchThrowable(() -> Apps.start(store).close());

        assertThat(failure).as("startup failure").isNotNull();
        StringBuilder messages = new StringBuilder();
        for (Throwable t = failure; t != null; t = t.getCause()) {
            messages.append(t.getMessage()).append('\n');
        }
        assertThat(messages.toString()).contains(store.getFileName().toString());
        assertThat(NestedExceptionUtils.getMostSpecificCause(failure)).isNotNull();
        assertThat(Files.readAllBytes(store)).isEqualTo(before);
    }
}
