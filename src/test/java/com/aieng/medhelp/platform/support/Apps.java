package com.aieng.medhelp.platform.support;

import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;

import com.aieng.medhelp.MedHelpApplication;

import org.springframework.boot.WebApplicationType;
import org.springframework.boot.builder.SpringApplicationBuilder;
import org.springframework.context.ConfigurableApplicationContext;

/** Starts the app on a given store path, for restart-style tests (D-session05-A4). */
public final class Apps {

    private Apps() {
    }

    public static ConfigurableApplicationContext start(Path storeFile, String... extraProperties) {
        List<String> props = new ArrayList<>();
        props.add("medhelp.vector-store.path=" + storeFile.toString().replace('\\', '/'));
        // A unique in-memory DB per started app, so a "restart" really starts with empty H2.
        props.add("spring.datasource.url=jdbc:h2:mem:restart-" + System.nanoTime() + ";DB_CLOSE_DELAY=-1");
        props.addAll(List.of(extraProperties));
        return new SpringApplicationBuilder(MedHelpApplication.class, PlatformTestConfig.class)
                .profiles("test")
                .web(WebApplicationType.SERVLET)
                .properties("server.port=0")
                .properties(props.toArray(String[]::new))
                .run();
    }

    public static FakeEmbeddingModel embedder(ConfigurableApplicationContext ctx) {
        return ctx.getBean(FakeEmbeddingModel.class);
    }
}
