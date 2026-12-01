package com.aieng.medhelp.platform.kb;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.UnaryOperator;
import java.util.stream.Collectors;
import java.util.stream.Stream;

import com.aieng.medhelp.platform.api.Chunk;
import com.aieng.medhelp.platform.api.ChunkHit;
import com.aieng.medhelp.platform.api.KbQuery;
import com.aieng.medhelp.platform.api.KnowledgeBase;
import com.aieng.medhelp.platform.support.FakeEmbeddingModel;
import com.aieng.medhelp.platform.support.PlatformTest;
import com.aieng.medhelp.platform.support.TestClock;
import com.aieng.medhelp.platform.support.TestFiles;
import com.aieng.medhelp.platform.support.Upload;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

@PlatformTest
class UploadTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    KnowledgeBase kb;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    FakeEmbeddingModel embedder;

    @Autowired
    TestClock clock;

    @Autowired
    ObjectMapper json;

    @Value("${medhelp.vector-store.path}")
    String storePath;

    private int catalogSize() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM documents", Integer.class);
    }

    private JsonNode storeFile() throws IOException {
        return json.readTree(Path.of(storePath).toFile());
    }

    private String docIdOf(MvcResult r) throws IOException {
        return json.readTree(r.getResponse().getContentAsString()).path("docId").asText();
    }

    private MvcResult upload(Upload u, int expectedStatus) throws Exception {
        return mvc.perform(u.request()).andExpect(status().is(expectedStatus)).andReturn();
    }

    @Test
    @DisplayName("PLAT-T04 uploads need no CSRF token and no response sets a session cookie")
    void statelessNoCsrf() throws Exception {
        MockHttpServletResponse post = upload(Upload.markdown("t04.md", "Stateless check t04."), 201).getResponse();
        MockHttpServletResponse read = mvc.perform(get("/api/documents").with(httpBasic("doctor", "doctor-pass")))
                .andReturn().getResponse();

        for (MockHttpServletResponse r : List.of(post, read)) {
            assertThat(r.getHeaders("Set-Cookie")).isEmpty();
            assertThat(r.getCookie("JSESSIONID")).isNull();
        }
    }

    @Test
    @DisplayName("PLAT-T14 an upload is saved to the store file, with no temp file left behind")
    void uploadPersisted() throws Exception {
        String docId = docIdOf(upload(Upload.markdown("t14.md", "Persistence check t14."), 201));

        Set<String> ids = new java.util.HashSet<>();
        storeFile().forEach(c -> ids.add(c.path("metadata").path("docId").asText()));
        assertThat(ids).contains(docId);
        try (Stream<Path> files = Files.list(Path.of(storePath).getParent())) {
            assertThat(files.map(p -> p.getFileName().toString())).containsExactly("vector-store.json");
        }
    }

    @Test
    @DisplayName("PLAT-T15 two concurrent uploads both succeed and both are persisted")
    void concurrentUploads() throws Exception {
        CountDownLatch start = new CountDownLatch(1);
        ExecutorService pool = Executors.newFixedThreadPool(2);
        try {
            List<Future<MvcResult>> results = new ArrayList<>();
            for (String name : List.of("t15a.md", "t15b.md")) {
                results.add(pool.submit(() -> {
                    start.await();
                    return mvc.perform(Upload.markdown(name, "Concurrent upload " + name).request()).andReturn();
                }));
            }
            start.countDown();
            List<String> docIds = new ArrayList<>();
            for (Future<MvcResult> f : results) {
                MvcResult r = f.get();
                assertThat(r.getResponse().getStatus()).isEqualTo(201);
                docIds.add(docIdOf(r));
            }
            for (String id : docIds) {
                assertThat(kb.document(id)).isPresent();
            }
            Set<String> stored = new java.util.HashSet<>();
            storeFile().forEach(c -> stored.add(c.path("metadata").path("docId").asText()));
            assertThat(stored).containsAll(docIds);
        } finally {
            pool.shutdownNow();
        }
    }

    static Stream<Arguments> invalidMetadata() {
        return Stream.of(
                Arguments.of("blank title", (UnaryOperator<Upload>) u -> u.title("   "), "title"),
                Arguments.of("201-char title", (UnaryOperator<Upload>) u -> u.title("t".repeat(201)), "title"),
                Arguments.of("no diseases", (UnaryOperator<Upload>) u -> u.diseases(), "diseases"),
                Arguments.of("11 diseases", (UnaryOperator<Upload>) u -> u.diseases(
                        "d1", "d2", "d3", "d4", "d5", "d6", "d7", "d8", "d9", "d10", "d11"), "diseases"),
                Arguments.of("101-char disease", (UnaryOperator<Upload>) u -> u.diseases("d".repeat(101)), "diseases"),
                Arguments.of("type CASE", (UnaryOperator<Upload>) u -> u.type("CASE"), "type"),
                Arguments.of("301-char source", (UnaryOperator<Upload>) u -> u.source("s".repeat(301)), "source"),
                Arguments.of("year 1899", (UnaryOperator<Upload>) u -> u.year("1899"), "year"),
                Arguments.of("year 2027", (UnaryOperator<Upload>) u -> u.year("2027"), "year"));
    }

    @ParameterizedTest(name = "PLAT-T18 {0} → 400 naming {2}")
    @MethodSource("invalidMetadata")
    @DisplayName("PLAT-T18 invalid metadata → 400 VALIDATION_ERROR naming the field")
    void invalidMetadataRejected(String label, UnaryOperator<Upload> change, String field) throws Exception {
        mvc.perform(change.apply(Upload.markdown("t18.md", "Validation " + label)).request())
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"))
                .andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString(field)));
    }

    @Test
    @DisplayName("PLAT-T19 diseases are normalised and de-duplicated; year kept; missing source is null")
    void metadataNormalised() throws Exception {
        Upload u = new Upload().file("t19.txt", "text/plain", "Dengue notes for t19.".getBytes())
                .diseases(" Dengue ", "dengue").year("2026");
        MvcResult r = upload(u, 201);

        JsonNode body = json.readTree(r.getResponse().getContentAsString());
        assertThat(body.path("diseases").toString()).isEqualTo("[\"dengue\"]");
        assertThat(body.path("year").asInt()).isEqualTo(2026);
        assertThat(body.path("source").isNull()).isTrue();
    }

    @Test
    @DisplayName("PLAT-T20 wrong extension, content type or PDF magic → 415 UNSUPPORTED_FORMAT")
    void unsupportedFormats() throws Exception {
        List<Upload> bad = List.of(
                new Upload().file("report.docx", "application/octet-stream", "docx bytes t20a".getBytes()),
                new Upload().file("notes.pdf", "application/pdf", "plain text, not a PDF t20b".getBytes()),
                new Upload().file("a.txt", "application/pdf", "text declared as pdf t20c".getBytes()),
                new Upload().file("noext", "text/plain", "no extension t20d".getBytes()));
        for (Upload u : bad) {
            mvc.perform(u.request())
                    .andExpect(status().isUnsupportedMediaType())
                    .andExpect(jsonPath("$.code").value("UNSUPPORTED_FORMAT"));
        }
    }

    @Test
    @DisplayName("PLAT-T21 accepted extension/content-type combinations → 201")
    void acceptedFormats() throws Exception {
        List<Upload> good = List.of(
                new Upload().file("NOTES.MD", "text/markdown", "# Notes\n\nUpper-case extension t21a.".getBytes()),
                new Upload().file("notes.md", "text/plain", "# Notes\n\nMarkdown as text/plain t21b.".getBytes()),
                new Upload().file("notes.txt", "application/octet-stream", "Octet-stream text t21c.".getBytes()),
                new Upload().file("three-page.pdf", "application/pdf", TestFiles.pdf("t21 pdf one", "t21 pdf two")));
        for (Upload u : good) {
            upload(u, 201);
        }
    }

    @Test
    @DisplayName("PLAT-T22 an 11 MB file → 413 FILE_TOO_LARGE, catalog unchanged")
    void tooLarge() throws Exception {
        int before = catalogSize();
        mvc.perform(new Upload().file("big.txt", "text/plain", TestFiles.bytes(11 * 1024 * 1024)).request())
                .andExpect(status().isPayloadTooLarge())
                .andExpect(jsonPath("$.code").value("FILE_TOO_LARGE"));
        assertThat(catalogSize()).isEqualTo(before);
    }

    @Test
    @DisplayName("PLAT-T23 no extractable text (image-only PDF, whitespace TXT) → 422 NO_EXTRACTABLE_TEXT")
    void noText() throws Exception {
        for (Upload u : List.of(new Upload().file("image-only.pdf", "application/pdf", TestFiles.imageOnlyPdf()),
                new Upload().file("blank.txt", "text/plain", "   \n\n  \t \n".getBytes()))) {
            mvc.perform(u.request())
                    .andExpect(status().isUnprocessableEntity())
                    .andExpect(jsonPath("$.code").value("NO_EXTRACTABLE_TEXT"));
        }
    }

    @Test
    @DisplayName("PLAT-T24 CRLF is normalised to LF and UTF-8 text survives")
    void crlfAndUtf8() throws Exception {
        byte[] md = "# Vertigo\r\n\r\n## Notes\r\nMénière disease can mimic t24.\r\n".getBytes(StandardCharsets.UTF_8);
        String docId = docIdOf(upload(new Upload().file("t24.md", "text/markdown", md), 201));

        List<Chunk> chunks = kb.chunksOf(docId);
        assertThat(chunks).isNotEmpty().allSatisfy(c -> assertThat(c.text()).doesNotContain("\r"));
        assertThat(chunks).anySatisfy(c -> assertThat(c.text()).contains("Ménière"));
    }

    @Test
    @DisplayName("PLAT-T25 identical bytes of a seed file → 409 DUPLICATE_DOCUMENT with existingDocId, nothing indexed")
    void duplicate() throws Exception {
        byte[] dengue;
        try (InputStream in = new ClassPathResource("seed/facts/dengue.md").getInputStream()) {
            dengue = in.readAllBytes();
        }
        int before = catalogSize();
        int embedded = embedder.embeddedTexts();

        mvc.perform(new Upload().file("copy.md", "text/markdown", dengue).title("Another title").request())
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("DUPLICATE_DOCUMENT"))
                .andExpect(jsonPath("$.existingDocId").value("seed-fact-dengue"));
        assertThat(catalogSize()).isEqualTo(before);
        assertThat(embedder.embeddedTexts()).isEqualTo(embedded);
    }

    @Test
    @DisplayName("PLAT-T26 upload response metadata, and the document is searchable straight away")
    void uploadThenSearch() throws Exception {
        Upload u = Upload.leptospirosis();
        MvcResult r = upload(u, 201);

        JsonNode body = json.readTree(r.getResponse().getContentAsString());
        String docId = body.path("docId").asText();
        assertThat(UUID.fromString(docId).toString()).isEqualTo(docId);
        assertThat(body.path("uploadedBy").asText()).isEqualTo("doctor");
        assertThat(body.path("uploadedAt").asText()).isEqualTo(clock.instant().toString());
        assertThat(body.path("chunkCount").asInt()).isGreaterThanOrEqualTo(2);
        assertThat(body.path("contentHash").asText())
                .isEqualTo(HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(u.bytes())));

        List<ChunkHit> hits = kb.search(KbQuery.of(TestFiles.LEPTOSPIROSIS_TERM));
        assertThat(hits).isNotEmpty();
        assertThat(hits.get(0).docId()).isEqualTo(docId);
    }

    @Test
    @DisplayName("PLAT-T32 PDF chunks carry their 1-based page and no section")
    void pdfPages() throws Exception {
        String docId = docIdOf(upload(new Upload().file("three-page.pdf", "application/pdf", TestFiles.threePagePdf()), 201));

        List<Chunk> chunks = kb.chunksOf(docId);
        assertThat(chunks).extracting(Chunk::page).containsExactlyInAnyOrder(1, 2, 3);
        assertThat(chunks).allSatisfy(c -> assertThat(c.section()).isNull());
        for (Chunk c : chunks) {
            for (int p = 1; p <= 3; p++) {
                String keyword = TestFiles.PDF_PAGE_KEYWORDS[p - 1];
                assertThat(c.text().contains(keyword)).as("page %d keyword in chunk of page %d", p, c.page())
                        .isEqualTo(c.page() == p);
            }
        }
    }

    @Test
    @DisplayName("PLAT-T33 stored chunks have contiguous ids and the full metadata on every chunk")
    void chunkMetadata() throws Exception {
        String uploadId = docIdOf(upload(Upload.markdown("t33.md",
                "## Mortality\nCase fatality 3.3% in t33.\n\n## Key symptoms\nFever and myalgia t33.").source("T33 source"), 201));

        Map<String, List<JsonNode>> byDoc = new TreeMap<>();
        storeFile().fields().forEachRemaining(e -> byDoc
                .computeIfAbsent(e.getValue().path("metadata").path("docId").asText(), k -> new ArrayList<>())
                .add(e.getValue()));
        for (String docId : List.of("seed-fact-tuberculosis", uploadId)) {
            List<JsonNode> chunks = byDoc.get(docId);
            assertThat(chunks).as(docId).isNotEmpty();
            Set<String> ids = chunks.stream().map(c -> c.path("id").asText()).collect(Collectors.toSet());
            Set<String> expectedIds = new java.util.HashSet<>();
            for (int i = 0; i < chunks.size(); i++) {
                expectedIds.add(docId + "#" + i);
            }
            assertThat(ids).isEqualTo(expectedIds);
            JsonNode first = chunks.get(0).path("metadata");
            for (JsonNode c : chunks) {
                JsonNode m = c.path("metadata");
                for (String key : List.of("docId", "title", "diseases", "type", "year", "source", "chunkIndex",
                        "uploadedBy", "uploadedAt", "contentHash", "section")) {
                    assertThat(m.has(key)).as(docId + " chunk has " + key).isTrue();
                }
                for (String key : List.of("docId", "title", "diseases", "type", "year", "source", "uploadedBy",
                        "uploadedAt", "contentHash")) {
                    assertThat(m.get(key)).as(docId + " same " + key).isEqualTo(first.get(key));
                }
                assertThat(c.path("id").asText()).isEqualTo(docId + "#" + m.path("chunkIndex").asInt());
            }
        }
    }

    @Test
    @DisplayName("PLAT-T55 yearFrom excludes documents without a year")
    void yearFromExcludesNoYear() throws Exception {
        String withYear = docIdOf(upload(Upload.markdown("with-year.md", "quokkafever outbreak report").year("2024"), 201));
        String noYear = docIdOf(upload(Upload.markdown("no-year.md", "quokkafever case notes").year(null), 201));

        List<ChunkHit> filtered = kb.search(new KbQuery("quokkafever", null, null, 2020, null));
        List<String> unfiltered = kb.search(KbQuery.of("quokkafever")).stream()
                .map(ChunkHit::docId).distinct().toList();

        assertThat(filtered).extracting(ChunkHit::docId).contains(withYear).doesNotContain(noYear);
        assertThat(filtered).allSatisfy(h -> assertThat(h.year()).isNotNull().isGreaterThanOrEqualTo(2020));
        assertThat(unfiltered).contains(withYear, noYear);
    }
}
