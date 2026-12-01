package com.aieng.medhelp.platform.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;
import org.springframework.util.unit.DataSize;

/** {@code medhelp.*} configuration (spec §4). */
@ConfigurationProperties("medhelp")
public record MedHelpProperties(
        @DefaultValue VectorStore vectorStore,
        @DefaultValue Chunking chunking,
        @DefaultValue Search search,
        @DefaultValue Upload upload,
        @DefaultValue Seed seed,
        @DefaultValue Security security) {

    public record VectorStore(@DefaultValue("./data/vector-store.json") String path) {
    }

    public record Chunking(@DefaultValue("200") int chunkSize, @DefaultValue("30") int overlap) {
    }

    public record Search(@DefaultValue("5") int topK) {
    }

    public record Upload(@DefaultValue("10MB") DataSize maxSize) {
    }

    public record Seed(@DefaultValue("true") boolean enabled) {
    }

    /** Passwords bound from MEDHELP_DOCTOR_PASSWORD / MEDHELP_ADMIN_PASSWORD (PLAT-S01). */
    public record Security(String doctorPassword, String adminPassword) {
    }
}
