package com.aieng.medhelp.platform.registry;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.aieng.medhelp.platform.api.DiagnosisStatus;
import com.aieng.medhelp.platform.api.RegistryService;
import com.aieng.medhelp.platform.support.PlatformTest;
import com.aieng.medhelp.platform.support.TestClock;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

@PlatformTest
class RegistryTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    RegistryService registry;

    @Autowired
    TestClock clock;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ObjectMapper json;

    @BeforeEach
    void emptyRegistry() {
        try {
            jdbc.update("DELETE FROM registry_cited_docs");
            jdbc.update("DELETE FROM registry_entries");
        } catch (DataAccessException tablesNotThereYet) {
            // test-first: the tables don't exist before the registry is implemented
        }
    }

    @AfterEach
    void resetClock() {
        clock.reset();
    }

    private JsonNode get200(String url, String user) throws Exception {
        String body = mvc.perform(get(url).with(httpBasic(user, user + "-pass")))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();
        return json.readTree(body);
    }

    private static List<Instant> timestamps(JsonNode page) {
        List<Instant> out = new ArrayList<>();
        page.path("content").forEach(e -> out.add(Instant.parse(e.path("timestamp").asText())));
        return out;
    }

    @Test
    @DisplayName("PLAT-T48 recordDiagnosis writes one DIAGNOSIS entry with id, clock timestamp, status and cited docs")
    void recordDiagnosis() throws Exception {
        registry.recordDiagnosis("doctor", DiagnosisStatus.NEEDS_CLARIFICATION, List.of("seed-case-tb-01"));

        JsonNode page = get200("/api/registry", "doctor");
        assertThat(page.path("content")).hasSize(1);
        JsonNode e = page.path("content").get(0);
        assertThat(UUID.fromString(e.path("id").asText())).isNotNull();
        assertThat(e.path("username").asText()).isEqualTo("doctor");
        assertThat(Instant.parse(e.path("timestamp").asText())).isEqualTo(clock.instant());
        assertThat(e.path("queryType").asText()).isEqualTo("DIAGNOSIS");
        assertThat(e.path("disease").isNull()).isTrue();
        assertThat(e.path("status").asText()).isEqualTo("NEEDS_CLARIFICATION");
        assertThat(e.path("citedDocIds").toString()).isEqualTo("[\"seed-case-tb-01\"]");
    }

    @Test
    @DisplayName("PLAT-T49 registry tables have exactly the PLAT-S40 columns (no place for symptom text)")
    void registryColumns() {
        String sql = "SELECT COLUMN_NAME FROM INFORMATION_SCHEMA.COLUMNS WHERE TABLE_SCHEMA = 'PUBLIC' AND TABLE_NAME = ?";
        assertThat(jdbc.queryForList(sql, String.class, "REGISTRY_ENTRIES"))
                .containsExactlyInAnyOrder("ID", "USERNAME", "CREATED_AT", "QUERY_TYPE", "DISEASE", "STATUS");
        assertThat(jdbc.queryForList(sql, String.class, "REGISTRY_CITED_DOCS"))
                .containsExactlyInAnyOrder("ENTRY_ID", "DOC_ID");
    }

    @Test
    @DisplayName("PLAT-T50 a DOCTOR sees only own entries, an ADMIN sees all; both newest first")
    void roleScope() throws Exception {
        registry.recordDiseaseSearch("doctor", "dengue", List.of("seed-fact-dengue"));
        clock.advance(Duration.ofMinutes(1));
        registry.recordDiseaseSearch("admin", "sepsis", List.of());
        clock.advance(Duration.ofMinutes(1));
        registry.recordDiagnosis("doctor", DiagnosisStatus.COMPLETE, List.of());

        JsonNode doctor = get200("/api/registry", "doctor");
        JsonNode admin = get200("/api/registry", "admin");

        assertThat(doctor.path("content")).hasSize(2)
                .allSatisfy(e -> assertThat(e.path("username").asText()).isEqualTo("doctor"));
        assertThat(admin.path("content")).hasSize(3);
        assertThat(timestamps(doctor)).isSortedAccordingTo((a, b) -> b.compareTo(a));
        assertThat(timestamps(admin)).isSortedAccordingTo((a, b) -> b.compareTo(a));
    }

    @Test
    @DisplayName("PLAT-T51 from/to are inclusive UTC dates; queryType filters")
    void dateAndTypeFilters() throws Exception {
        String[] times = {"2026-11-30T23:59:59Z", "2026-12-01T00:00:00Z", "2026-12-01T23:59:59Z", "2026-12-02T00:00:00Z"};
        for (int i = 0; i < times.length; i++) {
            clock.set(Instant.parse(times[i]));
            if (i % 2 == 0) {
                registry.recordDiagnosis("doctor", DiagnosisStatus.COMPLETE, List.of());
            } else {
                registry.recordDiseaseSearch("doctor", "dengue", List.of());
            }
        }

        JsonNode day = get200("/api/registry?from=2026-12-01&to=2026-12-01", "admin");
        assertThat(timestamps(day)).containsExactlyInAnyOrder(Instant.parse(times[1]), Instant.parse(times[2]));

        JsonNode diagnoses = get200("/api/registry?queryType=DIAGNOSIS", "admin");
        assertThat(diagnoses.path("content")).hasSize(2)
                .allSatisfy(e -> assertThat(e.path("queryType").asText()).isEqualTo("DIAGNOSIS"));
    }

    @Test
    @DisplayName("PLAT-T52 from > to, a non-ISO date or an unknown queryType → 400 VALIDATION_ERROR")
    void invalidFilters() throws Exception {
        for (String q : List.of("?from=2026-12-02&to=2026-12-01", "?from=01-12-2026", "?queryType=OTHER")) {
            mvc.perform(get("/api/registry" + q).with(httpBasic("admin", "admin-pass")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }
    }

    @Test
    @DisplayName("PLAT-T53 paging defaults 0/20, max size 100, out-of-range values → 400")
    void paging() throws Exception {
        for (int i = 0; i < 25; i++) {
            clock.advance(Duration.ofSeconds(1));
            registry.recordDiseaseSearch("doctor", "dengue", Set.of());
        }

        JsonNode first = get200("/api/registry", "doctor");
        assertThat(first.path("content")).hasSize(20);
        assertThat(first.path("page").asInt()).isZero();
        assertThat(first.path("size").asInt()).isEqualTo(20);
        assertThat(first.path("totalElements").asInt()).isEqualTo(25);
        assertThat(first.path("totalPages").asInt()).isEqualTo(2);

        assertThat(get200("/api/registry?page=1", "doctor").path("content")).hasSize(5);

        for (String q : List.of("?size=0", "?size=101", "?page=-1")) {
            mvc.perform(get("/api/registry" + q).with(httpBasic("doctor", "doctor-pass")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }
    }
}
