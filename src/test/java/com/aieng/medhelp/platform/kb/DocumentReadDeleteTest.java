package com.aieng.medhelp.platform.kb;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import com.aieng.medhelp.platform.api.KbQuery;
import com.aieng.medhelp.platform.api.KnowledgeBase;
import com.aieng.medhelp.platform.api.RegistryService;
import com.aieng.medhelp.platform.support.PlatformTest;
import com.aieng.medhelp.platform.support.TestClock;
import com.aieng.medhelp.platform.support.Upload;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.MethodOrderer;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.TestMethodOrder;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.test.web.servlet.MockMvc;

/** Read-only tests run first (fresh seed state); the upload and the deletes run last. */
@PlatformTest
@TestMethodOrder(MethodOrderer.OrderAnnotation.class)
class DocumentReadDeleteTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    KnowledgeBase kb;

    @Autowired
    RegistryService registry;

    @Autowired
    TestClock clock;

    @Autowired
    ObjectMapper json;

    @Value("${medhelp.vector-store.path}")
    String storePath;

    private JsonNode getJson(String url, String user) throws Exception {
        return json.readTree(mvc.perform(get(url).with(httpBasic(user, user + "-pass")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    private static List<String> field(JsonNode array, String name) {
        List<String> out = new ArrayList<>();
        array.forEach(n -> out.add(n.path(name).asText()));
        return out;
    }

    @Test
    @Order(1)
    @DisplayName("PLAT-T35 the list has the 18 seeds sorted by title (equal uploadedAt), metadata only")
    void listAll() throws Exception {
        JsonNode list = getJson("/api/documents", "doctor");

        assertThat(list).hasSize(18);
        List<String> titles = field(list, "title");
        assertThat(titles).isSorted();
        list.forEach(d -> {
            assertThat(d.has("text")).isFalse();
            assertThat(d.has("chunks")).isFalse();
            assertThat(d.has("chunkCount")).isTrue();
        });
    }

    @Test
    @Order(2)
    @DisplayName("PLAT-T36 list filters by normalised disease and type")
    void listFiltered() throws Exception {
        JsonNode list = getJson("/api/documents?disease=Tuberculosis&type=RESEARCH", "doctor");
        assertThat(field(list, "docId")).containsExactly("seed-case-tb-01");
    }

    @Test
    @Order(3)
    @DisplayName("PLAT-T38 get one document with its chunkCount; unknown → 404 DOCUMENT_NOT_FOUND")
    void getOne() throws Exception {
        JsonNode tb = getJson("/api/documents/seed-fact-tuberculosis", "doctor");
        assertThat(tb.path("chunkCount").asInt()).isEqualTo(kb.chunksOf("seed-fact-tuberculosis").size());

        mvc.perform(get("/api/documents/nope").with(httpBasic("doctor", "doctor-pass")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("DOCUMENT_NOT_FOUND"));
    }

    @Test
    @Order(4)
    @DisplayName("PLAT-T05 a DOCTOR can't delete documents or read metrics (403 FORBIDDEN)")
    void doctorForbidden() throws Exception {
        mvc.perform(delete("/api/documents/seed-fact-dengue").with(httpBasic("doctor", "doctor-pass")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));
        mvc.perform(get("/api/metrics/usage").with(httpBasic("doctor", "doctor-pass")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.code").value("FORBIDDEN"));

        assertThat(field(getJson("/api/documents", "doctor"), "docId")).contains("seed-fact-dengue");
    }

    @Test
    @Order(5)
    @DisplayName("PLAT-T37 the newest upload is listed first")
    void newestFirst() throws Exception {
        clock.advance(Duration.ofMinutes(1));
        String docId = json.readTree(mvc.perform(Upload.leptospirosis().request())
                .andExpect(status().isCreated()).andReturn().getResponse().getContentAsString()).path("docId").asText();

        assertThat(getJson("/api/documents", "doctor").get(0).path("docId").asText()).isEqualTo(docId);
    }

    @Test
    @Order(6)
    @DisplayName("PLAT-T39 ADMIN delete removes chunks, catalog row and stored ids; registry entries keep the id")
    void adminDelete() throws Exception {
        registry.recordDiseaseSearch("doctor", "dengue", List.of("seed-fact-dengue"));

        mvc.perform(delete("/api/documents/seed-fact-dengue").with(httpBasic("admin", "admin-pass")))
                .andExpect(status().isNoContent());

        mvc.perform(get("/api/documents/seed-fact-dengue").with(httpBasic("admin", "admin-pass")))
                .andExpect(status().isNotFound());
        assertThat(kb.chunksOf("seed-fact-dengue")).isEmpty();
        assertThat(kb.search(new KbQuery("dengue", "dengue", null, null, null)))
                .noneSatisfy(h -> assertThat(h.docId()).isEqualTo("seed-fact-dengue"));
        assertThat(Files.readString(Path.of(storePath))).doesNotContain("seed-fact-dengue#");
        JsonNode entries = getJson("/api/registry", "admin").path("content");
        assertThat(entries).anySatisfy(e -> assertThat(e.path("citedDocIds").toString()).contains("seed-fact-dengue"));
    }

    @Test
    @Order(7)
    @DisplayName("PLAT-T40 deleting an unknown document → 404 DOCUMENT_NOT_FOUND")
    void deleteUnknown() throws Exception {
        mvc.perform(delete("/api/documents/nope").with(httpBasic("admin", "admin-pass")))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("DOCUMENT_NOT_FOUND"));
    }
}
