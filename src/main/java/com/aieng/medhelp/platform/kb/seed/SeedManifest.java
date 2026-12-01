package com.aieng.medhelp.platform.kb.seed;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.util.List;

import com.aieng.medhelp.platform.api.DocumentType;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.core.io.ClassPathResource;
import org.springframework.stereotype.Component;

/** Reads {@code classpath:seed/manifest.json} (PLAT-S04). */
@Component
class SeedManifest {

    static final String LOCATION = "seed/manifest.json";

    record SeedEntry(String docId, String path, String title, List<String> diseases, DocumentType type, String source,
                     Integer year) {
    }

    private final ObjectMapper json;

    SeedManifest(ObjectMapper json) {
        this.json = json;
    }

    List<SeedEntry> entries() {
        try (InputStream in = new ClassPathResource(LOCATION).getInputStream()) {
            return json.readValue(in, new TypeReference<List<SeedEntry>>() {
            });
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read " + LOCATION, e);
        }
    }

    static byte[] bytes(String path) {
        try (InputStream in = new ClassPathResource(path).getInputStream()) {
            return in.readAllBytes();
        } catch (IOException e) {
            throw new UncheckedIOException("Cannot read seed file " + path, e);
        }
    }
}
