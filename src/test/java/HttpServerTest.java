import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class HttpServerTest {
    private HttpServer server;
    private Path webRoot;
    private Path parentDir;
    private HttpClient client;

    @BeforeEach
    void setUp() throws IOException {
        parentDir = Files.createTempDirectory("httpserver-test");
        webRoot = Files.createDirectory(parentDir.resolve("webroot"));
        Files.writeString(webRoot.resolve("index.html"), "<h1>Hello, World!</h1>");
        Files.writeString(webRoot.resolve("style.css"), "body { color: red; }");
        Files.writeString(parentDir.resolve("secret.txt"), "TOP SECRET");

        server = new HttpServer(0, 4, webRoot);
        server.start();
        client = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(5)).build();
    }

    @AfterEach
    void tearDown() {
        server.shutdown();
    }

    private HttpResponse<String> send(String path) throws IOException, InterruptedException {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + server.getPort() + path))
                .timeout(Duration.ofSeconds(5))
                .GET()
                .build();
        return client.send(request, HttpResponse.BodyHandlers.ofString());
    }

    @Test
    void servesIndexHtmlAtRoot() throws Exception {
        HttpResponse<String> response = send("/");
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("Hello, World!"));
        assertEquals("text/html", response.headers().firstValue("Content-Type").orElse(""));
    }

    @Test
    void servesStaticFile() throws Exception {
        HttpResponse<String> response = send("/style.css");
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("color: red"));
        assertEquals("text/css", response.headers().firstValue("Content-Type").orElse(""));
    }

    @Test
    void returns404ForMissingFile() throws Exception {
        HttpResponse<String> response = send("/missing.html");
        assertEquals(404, response.statusCode());
    }

    @Test
    void blocksDotDotPathTraversal() throws Exception {
        HttpResponse<String> response = send("/../secret.txt");
        assertNotEquals(200, response.statusCode());
    }

    @Test
    void blocksUrlEncodedPathTraversal() throws Exception {
        HttpResponse<String> response = send("/%2e%2e/%2e%2e/secret.txt");
        assertNotEquals(200, response.statusCode());
    }

    @Test
    void returns501ForUnsupportedMethod() throws Exception {
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("http://localhost:" + server.getPort() + "/"))
                .timeout(Duration.ofSeconds(5))
                .POST(HttpRequest.BodyPublishers.noBody())
                .build();
        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
        assertEquals(501, response.statusCode());
    }

    @Test
    void apiStatsReturnsJson() throws Exception {
        HttpResponse<String> response = send("/api/stats");
        assertEquals(200, response.statusCode());
        assertTrue(response.body().contains("\"requests\""));
        assertTrue(response.body().contains("\"activeThreads\""));
    }

    @Test
    void apiUnknownEndpointReturns404() throws Exception {
        HttpResponse<String> response = send("/api/nope");
        assertEquals(404, response.statusCode());
        assertTrue(response.body().contains("\"error\""));
    }

    @Test
    void handlesConcurrentRequests() throws Exception {
        int requests = 50;
        ExecutorService pool = Executors.newFixedThreadPool(10);
        try {
            List<Callable<Integer>> tasks = new ArrayList<>();
            for (int i = 0; i < requests; i++) {
                tasks.add(() -> send("/").statusCode());
            }
            List<Future<Integer>> results = pool.invokeAll(tasks);
            for (Future<Integer> result : results) {
                assertEquals(200, result.get());
            }
        } finally {
            pool.shutdown();
        }

        assertEquals(requests, server.getRequestCount());

        HttpResponse<String> stats = send("/api/stats");
        assertTrue(stats.body().contains("\"requests\": " + (requests + 1)));
    }

    @Test
    void mapsFileExtensionsToContentTypes() {
        assertEquals("text/html", HttpServer.getContentType("index.html"));
        assertEquals("text/css", HttpServer.getContentType("style.css"));
        assertEquals("text/javascript", HttpServer.getContentType("app.js"));
        assertEquals("application/json", HttpServer.getContentType("data.json"));
        assertEquals("image/png", HttpServer.getContentType("logo.png"));
        assertEquals("text/plain", HttpServer.getContentType("file.txt"));
    }
}
