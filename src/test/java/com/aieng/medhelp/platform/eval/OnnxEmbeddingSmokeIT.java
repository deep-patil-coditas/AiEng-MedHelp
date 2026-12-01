package com.aieng.medhelp.platform.eval;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Path;
import java.util.List;

import com.aieng.medhelp.MedHelpApplication;
import com.aieng.medhelp.platform.api.ChunkHit;
import com.aieng.medhelp.platform.api.KbQuery;
import com.aieng.medhelp.platform.api.KnowledgeBase;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/**
 * Wiring smoke test with the real local ONNX all-MiniLM-L6-v2 model (D-session05-Q1). Runs only under
 * {@code ./mvnw verify -Peval}; the first run may download the model.
 */
@Tag("eval")
class OnnxEmbeddingSmokeIT {

    @Test
    @DisplayName("PLAT-T60 real ONNX embeddings are 384-dim and a TB-like query finds a TB document in the top 5")
    void realEmbeddings(@TempDir Path dir) {
        try (ConfigurableApplicationContext ctx = new SpringApplicationBuilder(MedHelpApplication.class)
                .profiles("test")
                .web(WebApplicationType.SERVLET)
                .run("--spring.ai.model.embedding=transformers", "--server.port=0",
                        "--medhelp.vector-store.path=" + dir.resolve("vector-store.json").toString().replace('\\', '/'),
                        "--spring.datasource.url=jdbc:h2:mem:onnx-smoke;DB_CLOSE_DELAY=-1")) {
            EmbeddingModel model = ctx.getBean(EmbeddingModel.class);
            assertThat(model.embed("fever")).hasSize(384);

            List<ChunkHit> hits = ctx.getBean(KnowledgeBase.class)
                    .search(KbQuery.of("fever night sweats weight loss chronic cough"));
            assertThat(hits).extracting(ChunkHit::docId)
                    .containsAnyOf("seed-fact-tuberculosis", "seed-case-tb-01");
        }
    }
}
