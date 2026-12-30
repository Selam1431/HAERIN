package org.yearup.ai;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.yearup.models.AiFallbackReason;

import java.io.IOException;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

// Talks to a real local HTTP server, so timeouts and bad answers are genuine.
class AiServiceClientTest
{
    private static final PhraseChoice.Request REQUEST = new PhraseChoice.Request(
            List.of(new PhraseChoice.Option("A", "Text")), List.of(),
            List.of(new PhraseChoice.Option("B", "Text")));

    private final AtomicInteger calls = new AtomicInteger();
    private final CountDownLatch received = new CountDownLatch(1);
    private final CountDownLatch release = new CountDownLatch(1);
    private HttpServer server;
    private volatile int status = 200;
    private volatile String body =
            "{\"openingId\":\"A\",\"highlightId\":null,\"closingId\":\"B\"}";
    private volatile boolean hang;
    private volatile String contentLength;
    private volatile String requestBody;

    @BeforeEach
    void startServer() throws IOException
    {
        server = HttpServer.create(new InetSocketAddress(
                InetAddress.getLoopbackAddress(), 0), 0);
        server.setExecutor(Executors.newCachedThreadPool());
        server.createContext("/v1/explanations/choice", exchange ->
        {
            calls.incrementAndGet();
            contentLength = exchange.getRequestHeaders()
                    .getFirst("Content-Length");
            requestBody = new String(exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8);
            received.countDown();

            if (hang)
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

            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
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

    private AiServiceClient client(boolean enabled, Duration readTimeout)
    {
        return new AiServiceClient(new AiProperties(enabled,
                "http://127.0.0.1:" + server.getAddress().getPort(),
                Duration.ofSeconds(1), readTimeout, false, readTimeout,
                readTimeout));
    }

    private AiFallbackReason failure(AiServiceClient client)
    {
        return assertThrows(AiUnavailableException.class,
                () -> client.choose(REQUEST)).getReason();
    }

    @Test
    void choose_shouldReturnTheSelection() throws Exception
    {
        assertEquals(new PhraseChoice.Selection("A", null, "B"),
                client(true, Duration.ofSeconds(5)).choose(REQUEST));
    }

    // ai-service answers 411 without a length and 422 for unknown fields.
    @Test
    void request_shouldMatchWhatThePythonServiceAccepts() throws Exception
    {
        client(true, Duration.ofSeconds(5)).choose(REQUEST);

        String expected = "{\"openings\":[{\"id\":\"A\",\"text\":\"Text\"}],"
                + "\"highlights\":[],"
                + "\"closings\":[{\"id\":\"B\",\"text\":\"Text\"}]}";
        assertEquals(expected, requestBody);
        assertEquals(String.valueOf(expected.length()), contentLength);
    }

    @Test
    void choose_shouldNotCallTheServiceWhenDisabled()
    {
        assertEquals(AiFallbackReason.DISABLED,
                failure(client(false, Duration.ofSeconds(5))));
        assertEquals(0, calls.get());
    }

    @ParameterizedTest
    @CsvSource({"429, BUSY", "502, INVALID_RESPONSE", "503, UNAVAILABLE",
            "500, UNAVAILABLE", "422, UNAVAILABLE"})
    void choose_shouldMapErrorsWithoutRetrying(
            int httpStatus, AiFallbackReason reason)
    {
        status = httpStatus;

        assertEquals(reason, failure(client(true, Duration.ofSeconds(5))));
        assertEquals(1, calls.get());
    }

    @Test
    void choose_shouldRejectMalformedJson()
    {
        body = "Sure! Here is your answer";

        assertEquals(AiFallbackReason.INVALID_RESPONSE,
                failure(client(true, Duration.ofSeconds(5))));
    }

    @Test
    void choose_shouldGiveUpAfterTheReadTimeout()
    {
        hang = true;
        long start = System.nanoTime();

        assertEquals(AiFallbackReason.UNAVAILABLE,
                failure(client(true, Duration.ofMillis(300))));
        assertTrue(System.nanoTime() - start < 3_000_000_000L);
    }

    @Test
    void choose_shouldReportUnavailableWhenNothingIsListening()
    {
        server.stop(0);

        assertEquals(AiFallbackReason.UNAVAILABLE,
                failure(client(true, Duration.ofSeconds(5))));
    }

    @Test
    void secondRequest_shouldBeTurnedAwayImmediatelyAndThenRecover()
            throws Exception
    {
        hang = true;
        AiServiceClient client = client(true, Duration.ofSeconds(8));

        try (var executor = Executors.newSingleThreadExecutor())
        {
            var first = executor.submit(() -> client.choose(REQUEST));
            assertTrue(received.await(5, TimeUnit.SECONDS));

            assertEquals(AiFallbackReason.BUSY, failure(client));
            assertEquals(1, calls.get());

            hang = false;
            release.countDown();
            assertNotNull(first.get(5, TimeUnit.SECONDS));
        }

        assertNotNull(client.choose(REQUEST));
    }
}
