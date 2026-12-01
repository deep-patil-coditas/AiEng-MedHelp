package com.aieng.medhelp.platform.support;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;

import org.springframework.context.ApplicationContextInitializer;
import org.springframework.context.ConfigurableApplicationContext;
import org.springframework.test.context.support.TestPropertySourceUtils;

/**
 * Points {@code medhelp.vector-store.path} at a fresh temp directory for every new test context
 * (test.md "Store path"). Used by {@link PlatformTest} because a meta-annotation can't carry a
 * {@code @DynamicPropertySource} method.
 */
public class TempStoreInitializer implements ApplicationContextInitializer<ConfigurableApplicationContext> {

    @Override
    public void initialize(ConfigurableApplicationContext context) {
        try {
            Path dir = Files.createTempDirectory("medhelp-store-");
            dir.toFile().deleteOnExit();
            TestPropertySourceUtils.addInlinedPropertiesToEnvironment(context,
                    "medhelp.vector-store.path=" + dir.resolve("vector-store.json").toString().replace('\\', '/'),
                    "spring.datasource.url=jdbc:h2:mem:" + dir.getFileName() + ";DB_CLOSE_DELAY=-1");
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }
}
