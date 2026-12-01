package com.aieng.medhelp.platform.support;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

/** Test beans shared by every platform context: the fake embedder and the mutable clock. */
@TestConfiguration(proxyBeanMethods = false)
public class PlatformTestConfig {

    @Bean
    @Primary
    public FakeEmbeddingModel fakeEmbeddingModel() {
        return new FakeEmbeddingModel();
    }

    @Bean
    @Primary
    public TestClock testClock() {
        return new TestClock();
    }
}
