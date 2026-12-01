package com.aieng.medhelp.platform.kb;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.reset;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.nio.file.Files;
import java.nio.file.Path;

import com.aieng.medhelp.platform.api.KbQuery;
import com.aieng.medhelp.platform.api.KnowledgeBase;
import com.aieng.medhelp.platform.kb.store.VectorStorePersister;
import com.aieng.medhelp.platform.support.FakeEmbeddingModel;
import com.aieng.medhelp.platform.support.PlatformTest;
import com.aieng.medhelp.platform.support.TestFiles;
import com.aieng.medhelp.platform.support.Upload;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.bean.override.mockito.MockitoSpyBean;
import org.springframework.test.web.servlet.MockMvc;

/** Never-crash guarantees (spec §6): a failed save or embedding leaves no trace of the upload. */
@PlatformTest
class UploadFailureTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    KnowledgeBase kb;

    @Autowired
    JdbcTemplate jdbc;

    @Autowired
    FakeEmbeddingModel embedder;

    @MockitoSpyBean
    VectorStorePersister persister;

    @Value("${medhelp.vector-store.path}")
    String storePath;

    @AfterEach
    void restore() {
        reset(persister);
        embedder.setFailOnMarker(false);
    }

    private int catalogSize() {
        return jdbc.queryForObject("SELECT COUNT(*) FROM documents", Integer.class);
    }

    @Test
    @DisplayName("PLAT-T16 a failing store save → 500 INTERNAL_ERROR and the upload is rolled back")
    void saveFailureRollsBack() throws Exception {
        int before = catalogSize();
        doThrow(new IllegalStateException("disk full")).when(persister).save();

        mvc.perform(Upload.leptospirosis().request())
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));

        assertThat(catalogSize()).isEqualTo(before);
        assertThat(jdbc.queryForObject("SELECT COUNT(*) FROM documents WHERE title = ?", Integer.class,
                TestFiles.LEPTOSPIROSIS_TITLE)).isZero();
        assertThat(kb.search(KbQuery.of(TestFiles.LEPTOSPIROSIS_TERM)))
                .noneSatisfy(h -> assertThat(h.title()).isEqualTo(TestFiles.LEPTOSPIROSIS_TITLE));
    }

    @Test
    @DisplayName("PLAT-T17 an embedding failure on a later chunk → 500, catalog and store file unchanged")
    void embeddingFailureIndexesNothing() throws Exception {
        int before = catalogSize();
        byte[] fileBefore = Files.readAllBytes(Path.of(storePath));
        embedder.setFailOnMarker(true);

        mvc.perform(Upload.markdown("t17.md",
                        "## First\nAll good in the first section t17.\n\n## Second\nThis one has failembed in it.").request())
                .andExpect(status().isInternalServerError())
                .andExpect(jsonPath("$.code").value("INTERNAL_ERROR"));

        assertThat(catalogSize()).isEqualTo(before);
        assertThat(Files.readAllBytes(Path.of(storePath))).isEqualTo(fileBefore);
    }
}
