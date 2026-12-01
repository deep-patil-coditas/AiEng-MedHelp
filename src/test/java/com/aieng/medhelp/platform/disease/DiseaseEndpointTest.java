package com.aieng.medhelp.platform.disease;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;
import java.util.List;

import com.aieng.medhelp.platform.support.PlatformTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** Disease endpoint with a {@link StubDiseaseProfileProvider} (PLAT-S30, PLAT-S31). */
@PlatformTest
@Import(StubDiseaseProfileProvider.Config.class)
class DiseaseEndpointTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    StubDiseaseProfileProvider stub;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ObjectMapper json;

    @BeforeEach
    void reset() {
        stub.received.clear();
        jdbc.update("DELETE FROM registry_cited_docs");
        jdbc.update("DELETE FROM registry_entries");
    }

    private JsonNode registry() throws Exception {
        return json.readTree(mvc.perform(get("/api/registry").with(httpBasic("admin", "admin-pass")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("content");
    }

    @Test
    @DisplayName("PLAT-T42 the name is normalised before the provider is called; its profile is returned unchanged")
    void normalisedAndPassedThrough() throws Exception {
        String body = mvc.perform(get(URI.create("/api/diseases/%20%20Tuberculosis%20")).with(httpBasic("doctor", "doctor-pass")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString();

        assertThat(stub.received).containsExactly("tuberculosis");
        assertThat(json.readTree(body)).isEqualTo(json.valueToTree(StubDiseaseProfileProvider.TUBERCULOSIS));
    }

    @Test
    @DisplayName("PLAT-T43 a blank or 101-char name → 400 VALIDATION_ERROR; provider not called; no registry entry")
    void invalidName() throws Exception {
        for (String path : List.of("/api/diseases/%20", "/api/diseases/" + "x".repeat(101))) {
            mvc.perform(get(URI.create(path)).with(httpBasic("doctor", "doctor-pass")))
                    .andExpect(status().isBadRequest())
                    .andExpect(jsonPath("$.code").value("VALIDATION_ERROR"));
        }
        assertThat(stub.received).isEmpty();
        assertThat(registry()).isEmpty();
    }

    @Test
    @DisplayName("PLAT-T44 a search writes one DISEASE_SEARCH entry with the distinct cited docIds")
    void registryEntryWritten() throws Exception {
        mvc.perform(get("/api/diseases/tuberculosis").with(httpBasic("doctor", "doctor-pass")))
                .andExpect(status().isOk());

        JsonNode entries = registry();
        assertThat(entries).hasSize(1);
        JsonNode e = entries.get(0);
        assertThat(e.path("username").asText()).isEqualTo("doctor");
        assertThat(e.path("queryType").asText()).isEqualTo("DISEASE_SEARCH");
        assertThat(e.path("disease").asText()).isEqualTo("tuberculosis");
        assertThat(e.path("status").isNull()).isTrue();
        List<String> cited = json.convertValue(e.path("citedDocIds"), json.getTypeFactory()
                .constructCollectionType(List.class, String.class));
        assertThat(cited).containsExactlyInAnyOrder("seed-fact-tuberculosis", "seed-case-tb-01");
    }

    @Test
    @DisplayName("PLAT-T46 a provider failure → 500 INTERNAL_ERROR and no registry entry")
    void providerFailure() throws Exception {
        mvc.perform(get("/api/diseases/boom").with(httpBasic("doctor", "doctor-pass")))
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));
        assertThat(registry()).isEmpty();
    }
}
