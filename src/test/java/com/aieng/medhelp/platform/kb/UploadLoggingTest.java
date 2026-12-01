package com.aieng.medhelp.platform.kb;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Arrays;
import java.util.List;

import com.aieng.medhelp.platform.support.PlatformTest;
import com.aieng.medhelp.platform.support.Upload;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.system.CapturedOutput;
import org.springframework.boot.test.system.OutputCaptureExtension;
import org.springframework.test.web.servlet.MockMvc;

@PlatformTest
@ExtendWith(OutputCaptureExtension.class)
class UploadLoggingTest {

    static final String MARKER = "ZEBRAMARKER7731";

    @Autowired
    MockMvc mvc;

    @Autowired
    ObjectMapper json;

    @Test
    @DisplayName("PLAT-T59 an upload logs docId, title, chunkCount and username at INFO, never the document text")
    void uploadLogLine(CapturedOutput output) throws Exception {
        String response = mvc.perform(Upload.markdown("t59.md", "Body text with " + MARKER + " inside.")
                        .title("T59 logging check").request())
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        String docId = json.readTree(response).path("docId").asText();
        int chunkCount = json.readTree(response).path("chunkCount").asInt();

        assertThat(output.getAll()).doesNotContain(MARKER);
        List<String> lines = Arrays.stream(output.getAll().split("\\R")).filter(l -> l.contains(docId)).toList();
        assertThat(lines).hasSize(1);
        assertThat(lines.get(0)).contains("INFO", "T59 logging check", "chunkCount=" + chunkCount, "doctor");
    }
}
