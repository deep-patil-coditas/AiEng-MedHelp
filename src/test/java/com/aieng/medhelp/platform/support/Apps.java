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

    /**
     * Starts the app with the test profile and {@link PlatformTestConfig}. {@code overrides} are {@code key=value}
     * pairs passed as command-line args, so they win over application(-test).yml.
     */
    public static ConfigurableApplicationContext start(Path storeFile, String... overrides) {
        List<String> args = new ArrayList<>();
        args.add("--medhelp.vector-store.path=" + storeFile.toString().replace('\\', '/'));
        // A unique in-memory DB per started app, so a "restart" really starts with an empty H2.
        args.add("--spring.datasource.url=jdbc:h2:mem:restart-" + System.nanoTime() + ";DB_CLOSE_DELAY=-1");
        args.add("--server.port=0");
        for (String o : overrides) {
            args.add("--" + o);
        }
        return new SpringApplicationBuilder(MedHelpApplication.class, PlatformTestConfig.class)
                .profiles("test")
                .web(WebApplicationType.SERVLET)
                .run(args.toArray(String[]::new));
    }

    public static FakeEmbeddingModel embedder(ConfigurableApplicationContext ctx) {
        return ctx.getBean(FakeEmbeddingModel.class);
    }
}
