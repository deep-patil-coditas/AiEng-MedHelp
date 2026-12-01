package com.aieng.medhelp.platform.disease;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.aieng.medhelp.platform.support.PlatformTest;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;

/** Disease endpoint with only the platform fallback provider (PLAT-S32). */
@PlatformTest
class DiseaseFallbackTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    ObjectMapper json;

    @BeforeEach
    void emptyRegistry() {
        jdbc.update("DELETE FROM registry_cited_docs");
        jdbc.update("DELETE FROM registry_entries");
    }

    private JsonNode kalaAzar() throws Exception {
        return json.readTree(mvc.perform(get("/api/diseases/kala-azar").with(httpBasic("doctor", "doctor-pass")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString());
    }

    @Test
    @DisplayName("PLAT-T41 without an agent provider the fallback answers 200 found:false with empty lists")
    void fallbackNotFound() throws Exception {
        assertThat(kalaAzar()).isEqualTo(json.readTree("""
                {"disease": "kala-azar", "found": false, "mortality": [], "keySymptoms": [], "riskFactors": [],
                 "diagnosticCriteria": [], "citations": []}"""));
    }

    @Test
    @DisplayName("PLAT-T45 an unknown disease still writes a registry entry, with empty citedDocIds")
    void fallbackRegistryEntry() throws Exception {
        kalaAzar();

        JsonNode entries = json.readTree(mvc.perform(get("/api/registry").with(httpBasic("doctor", "doctor-pass")))
                .andExpect(status().isOk()).andReturn().getResponse().getContentAsString()).path("content");
        assertThat(entries).hasSize(1);
        assertThat(entries.get(0).path("disease").asText()).isEqualTo("kala-azar");
        assertThat(entries.get(0).path("citedDocIds")).isEmpty();
    }
}
