package org.yearup.ai;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.yearup.ai.RecipeSearchClient.Document;
import org.yearup.models.AiFallbackReason;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.concurrent.*;

import static org.junit.jupiter.api.Assertions.*;

// Talks to a real local HTTP server that behaves like the Python service.
class RecipeSearchClientTest
{
    private static final String VERSION = "a".repeat(64);
    private static final List<Document> DOCUMENTS =
            List.of(new Document(1, "One"), new Document(2, "Two"));

    private final BlockingQueue<String> requests = new LinkedBlockingQueue<>();
    private final CountDownLatch release = new CountDownLatch(1);
    private HttpServer server;
    private volatile int status = 200;
    private volatile String body = "{\"matches\":[{\"recipeId\":2,"
            + "\"score\":0.7},{\"recipeId\":1,\"score\":0.5}]}";
    private volatile boolean hang;

    @BeforeEach
    void startServer() throws IOException
    {
        server = HttpServer.create(new InetSocketAddress(
                InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(Executors.newCachedThreadPool());
        server.createContext("/", exchange ->
        {
            requests.add(exchange.getRequestMethod() + " "
                    + exchange.getRequestURI() + " "
                    + exchange.getRequestHeaders().getFirst("Content-Length")
                    + " " + new String(exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8));
            boolean index = exchange.getRequestMethod().equals("PUT");

            if (hang && !index)
            {
                try
                {
                    release.await(10, TimeUnit.SECONDS);
                }
                catch (InterruptedException e)
                {
                    Thread.currentThread().interrupt();
                }
            }

            byte[] bytes = (index ? "{\"recipes\":2,\"embedded\":2}" : body)
                    .getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(index ? 200 : status, bytes.length);
            exchange.getResponseBody().write(bytes);
            exchange.close();
        });
        server.start();
    }

    @AfterEach
    void stopServer()
    {
        release.countDown();
        server.stop(0);
    }

    private RecipeSearchClient client(boolean enabled, Duration timeout)
    {
        return new RecipeSearchClient(new AiProperties(false,
                "http://127.0.0.1:" + server.getAddress().getPort(),
                Duration.ofSeconds(1), timeout, enabled, timeout, timeout));
    }

    private static Map<Integer, Double> search(RecipeSearchClient client)
            throws AiUnavailableException
    {
        return client.search("soup", VERSION, DOCUMENTS);
    }

    private static AiFallbackReason failure(RecipeSearchClient client)
    {
        return assertThrows(AiUnavailableException.class,
                () -> search(client)).getReason();
    }

    @Test
    void search_shouldSendExactlyWhatThePythonServiceAccepts() throws Exception
    {
        assertEquals(Map.of(1, 0.5, 2, 0.7),
                search(client(true, Duration.ofSeconds(5))));

        String json = "{\"version\":\"" + VERSION + "\",\"query\":\"soup\"}";
        assertEquals("POST /v1/recipes/search " + json.length() + " " + json,
                requests.take());
    }

    @Test
    void search_shouldNotCallTheServiceWhenDisabled()
    {
        assertEquals(AiFallbackReason.DISABLED,
                failure(client(false, Duration.ofSeconds(5))));
        assertTrue(requests.isEmpty());
    }

    @Test
    void outdatedIndex_shouldBeReplacedInTheBackground() throws Exception
    {
        status = 409;
        assertEquals(AiFallbackReason.INDEXING,
                failure(client(true, Duration.ofSeconds(5))));

        assertTrue(requests.poll(5, TimeUnit.SECONDS).startsWith("POST"));
        String json = "{\"version\":\"" + VERSION + "\",\"documents\":["
                + "{\"recipeId\":1,\"text\":\"One\"},"
                + "{\"recipeId\":2,\"text\":\"Two\"}]}";
        assertEquals("PUT /v1/recipes/index " + json.length() + " " + json,
                requests.poll(5, TimeUnit.SECONDS));
    }

    @ParameterizedTest
    @CsvSource({"429, BUSY", "502, INVALID_RESPONSE", "503, UNAVAILABLE",
            "422, UNAVAILABLE"})
    void errors_shouldBecomeReasons(int httpStatus, AiFallbackReason reason)
    {
        status = httpStatus;
        assertEquals(reason, failure(client(true, Duration.ofSeconds(5))));
        assertEquals(1, requests.size());
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "not json", "{}", "{\"matches\":null}", "{\"matches\":[null]}",
            // Too few, invented, repeated and impossible
            "{\"matches\":[{\"recipeId\":1,\"score\":0.5}]}",
            "{\"matches\":[{\"recipeId\":1,\"score\":0.5},{\"recipeId\":99,\"score\":0.9}]}",
            "{\"matches\":[{\"recipeId\":1,\"score\":0.5},{\"recipeId\":2,\"score\":0.5},{\"recipeId\":2,\"score\":0.9}]}",
            "{\"matches\":[{\"recipeId\":1,\"score\":0.5},{\"recipeId\":2,\"score\":7}]}"})
    void unusableAnswers_shouldBeRejected(String answer)
    {
        body = answer;
        assertEquals(AiFallbackReason.INVALID_RESPONSE,
                failure(client(true, Duration.ofSeconds(5))));
    }

    @Test
    void slowOrMissingService_shouldBeUnavailable()
    {
        hang = true;
        assertEquals(AiFallbackReason.UNAVAILABLE,
                failure(client(true, Duration.ofMillis(300))));
        server.stop(0);
        assertEquals(AiFallbackReason.UNAVAILABLE,
                failure(client(true, Duration.ofSeconds(5))));
    }

    @Test
    void tooManySearches_shouldFallBackAtOnce() throws Exception
    {
        hang = true;
        RecipeSearchClient client = client(true, Duration.ofSeconds(8));

        try (var executor = Executors.newFixedThreadPool(4))
        {
            List<Future<Map<Integer, Double>>> running = new java.util.ArrayList<>();

            for (int i = 0; i < 4; i++)
            {
                running.add(executor.submit(() -> search(client)));
            }

            for (int i = 0; i < 4; i++)
            {
                assertNotNull(requests.poll(5, TimeUnit.SECONDS));
            }

            assertEquals(AiFallbackReason.BUSY, failure(client));
            release.countDown();

            for (var search : running)
            {
                assertEquals(2, search.get(5, TimeUnit.SECONDS).size());
            }
        }

        assertEquals(2, search(client).size());
    }
}
