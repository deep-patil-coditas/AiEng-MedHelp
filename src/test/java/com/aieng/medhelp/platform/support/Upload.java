package com.aieng.medhelp.platform.support;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.httpBasic;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;

import java.util.ArrayList;
import java.util.List;

import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.request.MockMultipartHttpServletRequestBuilder;

/**
 * Fluent builder for {@code POST /api/documents}. Defaults: the sample {@code leptospirosis.md} upload by
 * {@code doctor} (title "Leptospirosis fact sheet", diseases [Leptospirosis], FACT, year 2024).
 */
public final class Upload {

    private String filename = "leptospirosis.md";
    private String contentType = "text/markdown";
    private byte[] bytes = TestFiles.leptospirosisMd();
    private String title = TestFiles.LEPTOSPIROSIS_TITLE;
    private List<String> diseases = new ArrayList<>(List.of("Leptospirosis"));
    private String type = "FACT";
    private String source;
    private String year = "2024";
    private String user = "doctor";
    private String password = "doctor-pass";

    public static Upload leptospirosis() {
        return new Upload();
    }

    /** A small MD with the given body, so each upload has distinct bytes. */
    public static Upload markdown(String filename, String body) {
        return new Upload().file(filename, "text/markdown", ("# " + filename + "\n\n" + body + "\n").getBytes());
    }

    public Upload file(String filename, String contentType, byte[] bytes) {
        this.filename = filename;
        this.contentType = contentType;
        this.bytes = bytes;
        return this;
    }

    public Upload title(String title) {
        this.title = title;
        return this;
    }

    public Upload diseases(String... diseases) {
        this.diseases = new ArrayList<>(List.of(diseases));
        return this;
    }

    public Upload type(String type) {
        this.type = type;
        return this;
    }

    public Upload source(String source) {
        this.source = source;
        return this;
    }

    public Upload year(String year) {
        this.year = year;
        return this;
    }

    public Upload asAdmin() {
        this.user = "admin";
        this.password = "admin-pass";
        return this;
    }

    public byte[] bytes() {
        return bytes;
    }

    public MockMultipartHttpServletRequestBuilder request() {
        MockMultipartHttpServletRequestBuilder b = multipart("/api/documents")
                .file(new MockMultipartFile("file", filename, contentType, bytes));
        if (title != null) {
            b.param("title", title);
        }
        for (String d : diseases) {
            b.param("diseases", d);
        }
        if (type != null) {
            b.param("type", type);
        }
        if (source != null) {
            b.param("source", source);
        }
        if (year != null) {
            b.param("year", year);
        }
        b.with(httpBasic(user, password));
        return b;
    }
}
