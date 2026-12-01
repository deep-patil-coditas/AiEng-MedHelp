package com.aieng.medhelp.platform.kb;

import com.aieng.medhelp.platform.config.MedHelpProperties;
import com.aieng.medhelp.platform.kb.ingest.MarkdownChunker;
import com.aieng.medhelp.platform.kb.ingest.TokenCounter;
import com.aieng.medhelp.platform.kb.ingest.WindowChunker;
import com.aieng.medhelp.platform.kb.store.ChunkVectorStore;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
class KbConfig {

    @Bean
    ChunkVectorStore chunkVectorStore(EmbeddingModel embeddingModel) {
        return new ChunkVectorStore(embeddingModel);
    }

    @Bean
    TokenCounter tokenCounter() {
        return new TokenCounter();
    }

    @Bean
    MarkdownChunker markdownChunker(TokenCounter tokens, MedHelpProperties props) {
        return new MarkdownChunker(tokens, props.chunking().chunkSize(), props.chunking().overlap());
    }

    @Bean
    WindowChunker windowChunker(TokenCounter tokens, MedHelpProperties props) {
        return new WindowChunker(tokens, props.chunking().chunkSize(), props.chunking().overlap());
    }
}
