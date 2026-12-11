package me.dl.GravityGun;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetSocketAddress;
import java.net.http.HttpClient;
import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class GitHubVersionClientTest {
    private HttpServer server;
    private String baseUrl;

    @BeforeEach
    void startServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.start();
        baseUrl = "http://127.0.0.1:" + server.getAddress().getPort() + "/repos/";
    }

    @AfterEach
    void stopServer() {
        if (server != null) server.stop(0);
    }

    @Test
    void usesLatestPublishedReleaseWhenAvailable() throws Exception {
        respond("/repos/test/repo/releases/latest", 200, "{\"tag_name\":\"v0.5.1\"}");

        GitHubVersionClient.LatestVersion result = client().fetchLatestVersion();

        assertEquals("0.5.1", result.version());
        assertEquals(GitHubVersionClient.Source.RELEASE, result.source());
    }

    @Test
    void fallsBackToTheHighestTagWhenNoReleaseExists() throws Exception {
        respond("/repos/test/repo/releases/latest", 404, "{\"message\":\"Not Found\"}");
        respond("/repos/test/repo/tags", 200, """
                [
                  {"name": "0.4.1_BETA"},
                  {"name": "0.10.0"},
                  {"name": "0.9.9"}
                ]
                """);

        GitHubVersionClient.LatestVersion result = client().fetchLatestVersion();

        assertEquals("0.10.0", result.version());
        assertEquals(GitHubVersionClient.Source.TAG, result.source());
    }

    @Test
    void reportsHttpFailureWhenReleaseAndTagsCannotBeRead() {
        respond("/repos/test/repo/releases/latest", 404, "{\"message\":\"Not Found\"}");
        respond("/repos/test/repo/tags", 500, "{\"message\":\"Server Error\"}");

        GitHubVersionClient.VersionLookupException exception = assertThrows(
                GitHubVersionClient.VersionLookupException.class,
                () -> client().fetchLatestVersion());

        assertEquals(404, exception.statusCode());
        assertFalse(exception.tagMissing());
    }

    @Test
    void reportsMissingTagsWhenRepositoryHasNoTags() {
        respond("/repos/test/repo/releases/latest", 404, "{\"message\":\"Not Found\"}");
        respond("/repos/test/repo/tags", 200, "[]");

        GitHubVersionClient.VersionLookupException exception = assertThrows(
                GitHubVersionClient.VersionLookupException.class,
                () -> client().fetchLatestVersion());

        assertEquals(200, exception.statusCode());
        assertTrue(exception.tagMissing());
    }

    private GitHubVersionClient client() {
        return new GitHubVersionClient("test/repo", baseUrl, HttpClient.newHttpClient());
    }

    private void respond(String path, int status, String body) {
        server.createContext(path, exchange -> {
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream output = exchange.getResponseBody()) {
                output.write(bytes);
            }
        });
    }
}
