package com.aieng.medhelp.platform.web;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;

import java.io.InputStream;
import java.util.LinkedHashMap;
import java.util.Map;

import com.aieng.medhelp.platform.api.DiseaseProfile;
import com.aieng.medhelp.platform.api.DiseaseProfileProvider;
import com.aieng.medhelp.platform.support.PlatformTest;
import com.aieng.medhelp.platform.support.TestFiles;
import com.aieng.medhelp.platform.support.Upload;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.RequestBuilder;

@PlatformTest
@Import(ErrorBodyTest.BoomProvider.class)
@ExtendWith(OutputCaptureExtension.class)
class ErrorBodyTest {

    static final String BOOM = "provider exploded for the T58 sweep";

    @TestConfiguration(proxyBeanMethods = false)
    static class BoomProvider {

        @Bean
        DiseaseProfileProvider boomProvider() {
            return disease -> {
                if (disease.equals("boom")) {
                    throw new IllegalStateException(BOOM);
                }
                return DiseaseProfile.notFound(disease);
            };
        }
    }

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    @Test
    @DisplayName("PLAT-T58 every error path returns JSON {code, message} with no stack trace or class names")
    void errorBodies(CapturedOutput output) throws Exception {
        byte[] dengue;
        try (InputStream in = new ClassPathResource("seed/facts/dengue.md").getInputStream()) {
            dengue = in.readAllBytes();
        }
        Map<String, RequestBuilder> requests = new LinkedHashMap<>();
        requests.put("401 (T03)", get("/api/documents"));
        requests.put("403 (T05)", delete("/api/documents/seed-fact-dengue").with(httpBasic("doctor", "doctor-pass")));
        requests.put("400 (T18)", Upload.markdown("t58.md", "t58 body").title(" ").request());
        requests.put("415 (T20)", new Upload().file("report.docx", "application/octet-stream", "x".getBytes()).request());
        requests.put("413 (T22)", new Upload().file("big.txt", "text/plain", TestFiles.bytes(11 * 1024 * 1024)).request());
        requests.put("422 (T23)", new Upload().file("image-only.pdf", "application/pdf", TestFiles.imageOnlyPdf()).request());
        requests.put("409 (T25)", new Upload().file("copy.md", "text/markdown", dengue).request());
        requests.put("404 (T38)", get("/api/documents/nope").with(httpBasic("doctor", "doctor-pass")));
        requests.put("404 route", get("/api/metrics/usage").with(httpBasic("admin", "admin-pass")));
        requests.put("405", put("/api/documents/seed-fact-dengue").with(httpBasic("admin", "admin-pass")));
        requests.put("500 (T46)", get("/api/diseases/boom").with(httpBasic("doctor", "doctor-pass")));

        Map<String, Integer> expected = Map.ofEntries(Map.entry("401 (T03)", 401), Map.entry("403 (T05)", 403),
                Map.entry("400 (T18)", 400), Map.entry("415 (T20)", 415), Map.entry("413 (T22)", 413),
                Map.entry("422 (T23)", 422), Map.entry("409 (T25)", 409), Map.entry("404 (T38)", 404),
                Map.entry("404 route", 404), Map.entry("405", 405), Map.entry("500 (T46)", 500));

        for (var e : requests.entrySet()) {
            MockHttpServletResponse r = mvc.perform(e.getValue()).andReturn().getResponse();
            String body = r.getContentAsString();
            assertThat(r.getStatus()).as(e.getKey() + " status").isEqualTo(expected.get(e.getKey()));
            JsonNode node = json.readTree(body);
            assertThat(node.path("code").asText()).as(e.getKey() + " code").isNotBlank();
            assertThat(node.path("message").asText()).as(e.getKey() + " message").isNotBlank();
            assertThat(body).as(e.getKey() + " body").doesNotContain("Exception", "\tat ", "com.", "org.");
            if (r.getStatus() == 500) {
                assertThat(node.path("code").asText()).isEqualTo("INTERNAL_ERROR");
                assertThat(body).doesNotContain(BOOM);
            }
        }
        assertThat(output.getAll()).contains(BOOM, "IllegalStateException");
    }
}
