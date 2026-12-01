package com.aieng.medhelp.platform.support;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.UUID;

import org.springframework.context.ConfigurableApplicationContext;

/** Minimal real-HTTP client for restart-style tests that run a real server on a random port. */
public final class Http {

    private final HttpClient client = HttpClient.newHttpClient();
    private final String base;

    public Http(ConfigurableApplicationContext ctx) {
        this.base = "http://localhost:" + ctx.getEnvironment().getProperty("local.server.port");
    }

    public HttpResponse<String> get(String path, String user) {
        return send(HttpRequest.newBuilder(URI.create(base + path)).GET(), user);
    }

    public HttpResponse<String> delete(String path, String user) {
        return send(HttpRequest.newBuilder(URI.create(base + path)).DELETE(), user);
    }

    /** Multipart upload of an MD file with the given metadata. */
    public HttpResponse<String> uploadMd(String filename, byte[] bytes, String title, String disease, String type,
                                         String year, String user) {
        String boundary = "----medhelp" + UUID.randomUUID();
        StringBuilder head = new StringBuilder();
        field(head, boundary, "title", title);
        field(head, boundary, "diseases", disease);
        field(head, boundary, "type", type);
        field(head, boundary, "year", year);
        head.append("--").append(boundary).append("\r\n")
                .append("Content-Disposition: form-data; name=\"file\"; filename=\"").append(filename).append("\"\r\n")
                .append("Content-Type: text/markdown\r\n\r\n");
        byte[] start = head.toString().getBytes(StandardCharsets.UTF_8);
        byte[] end = ("\r\n--" + boundary + "--\r\n").getBytes(StandardCharsets.UTF_8);
        byte[] body = new byte[start.length + bytes.length + end.length];
        System.arraycopy(start, 0, body, 0, start.length);
        System.arraycopy(bytes, 0, body, start.length, bytes.length);
        System.arraycopy(end, 0, body, start.length + bytes.length, end.length);
        return send(HttpRequest.newBuilder(URI.create(base + "/api/documents"))
                .header("Content-Type", "multipart/form-data; boundary=" + boundary)
                .POST(HttpRequest.BodyPublishers.ofByteArray(body)), user);
    }

    private static void field(StringBuilder b, String boundary, String name, String value) {
        b.append("--").append(boundary).append("\r\n")
                .append("Content-Disposition: form-data; name=\"").append(name).append("\"\r\n\r\n")
                .append(value).append("\r\n");
    }

    private HttpResponse<String> send(HttpRequest.Builder req, String user) {
        String auth = Base64.getEncoder().encodeToString((user + ":" + user + "-pass").getBytes(StandardCharsets.UTF_8));
        try {
            return client.send(req.header("Authorization", "Basic " + auth).build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }
}
