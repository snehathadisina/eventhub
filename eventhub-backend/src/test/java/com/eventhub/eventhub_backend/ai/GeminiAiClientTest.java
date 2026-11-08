package com.eventhub.eventhub_backend.ai;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class GeminiAiClientTest {

    private HttpServer server;
    private final AtomicReference<String> lastBody = new AtomicReference<>();
    private final AtomicReference<String> lastApiKey = new AtomicReference<>();
    private final AtomicReference<String> lastPath = new AtomicReference<>();
    private volatile int status = 200;
    private volatile String responseBody = "{}";
    private volatile long delayMillis = 0;

    @BeforeEach
    void startFakeServer() throws IOException {
        server = HttpServer.create(new InetSocketAddress(InetAddress.getLoopbackAddress(), 0), 0);
        server.createContext("/v1beta/models/", exchange -> {
            lastBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
            lastApiKey.set(exchange.getRequestHeaders().getFirst("x-goog-api-key"));
            lastPath.set(exchange.getRequestURI().getPath());
            if (delayMillis > 0) {
                try {
                    Thread.sleep(delayMillis);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                }
            }
            byte[] bytes = responseBody.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().add("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, bytes.length);
            try (OutputStream out = exchange.getResponseBody()) {
                out.write(bytes);
            }
        });
        server.start();
    }

    @AfterEach
    void stopFakeServer() {
        server.stop(0);
    }

    @Test
    void sendsTheSchemaInCapitals_andParsesTheJsonAnswer() {
        responseBody = answerWith("{\"title\":\"Hack Night\",\"free\":true}");
        Map<String, Object> schema = Map.of(
                "type", "object",
                "properties", Map.of("title", Map.of("type", "string")),
                "required", List.of("title"));

        Map<String, Object> result = client("secret-key", "")
                .callTool("system text", "user text", "tool", "describe", schema, 512);

        assertThat(result).containsEntry("title", "Hack Night").containsEntry("free", true);
        assertThat(lastApiKey.get()).isEqualTo("secret-key");
        assertThat(lastPath.get()).isEqualTo("/v1beta/models/test-model:generateContent");
        assertThat(lastBody.get())
                .contains("\"responseMimeType\":\"application/json\"")
                .contains("\"type\":\"OBJECT\"")
                .contains("\"type\":\"STRING\"")
                .doesNotContain("\"type\":\"object\"")
                .contains("\"systemInstruction\"")
                .contains("\"maxOutputTokens\":512")
                .contains("user text")
                .contains("Task: describe")
                .doesNotContain("thinkingConfig");
    }

    @Test
    void thinkingLevelIsSentOnlyWhenConfigured() {
        responseBody = answerWith("hello");

        client("k", "minimal").complete("s", "u", 100);

        assertThat(lastBody.get()).contains("\"thinkingConfig\":{\"thinkingLevel\":\"minimal\"}");
    }

    @Test
    void completeJoinsTheTextParts_andSkipsThoughts() {
        responseBody = "{\"candidates\":[{\"content\":{\"role\":\"model\",\"parts\":["
                + "{\"text\":\"Hello\"},{\"text\":\" there\"},{\"text\":\"secret thinking\",\"thought\":true}]},"
                + "\"finishReason\":\"STOP\"}],\"usageMetadata\":{\"promptTokenCount\":3}}";

        assertThat(client("k", "").complete("s", "u", 100)).isEqualTo("Hello there");
    }

    @Test
    void withoutAKey_nothingIsSent() {
        assertThat(client("", "").isConfigured()).isFalse();

        assertFailure(503, () -> client("", "").complete("s", "u", 10));
        assertThat(lastBody.get()).isNull();
    }

    @Test
    void failuresFromTheServiceAreTranslated() {
        status = 400;
        responseBody = "{\"error\":{\"status\":\"INVALID_ARGUMENT\",\"message\":\"API key not valid. "
                + "Please pass a valid API key.\",\"details\":[{\"reason\":\"API_KEY_INVALID\"}]}}";
        assertFailure(503, () -> client("k", "").complete("s", "u", 10));

        responseBody = "{\"error\":{\"status\":\"INVALID_ARGUMENT\",\"message\":\"Bad request\"}}";
        assertFailure(502, () -> client("k", "").complete("s", "u", 10));

        status = 403;
        assertFailure(503, () -> client("k", "").complete("s", "u", 10));
        status = 404;
        assertFailure(503, () -> client("k", "").complete("s", "u", 10));
        status = 429;
        assertFailure(429, () -> client("k", "").complete("s", "u", 10));
        status = 500;
        assertFailure(502, () -> client("k", "").complete("s", "u", 10));
    }

    @Test
    void aBlockedPrompt_isReportedPolitely() {
        responseBody = "{\"promptFeedback\":{\"blockReason\":\"SAFETY\"}}";

        assertFailure(422, () -> client("k", "").complete("s", "u", 10));
    }

    @Test
    void noCandidates_isRejected() {
        responseBody = "{\"candidates\":[]}";

        assertFailure(502, () -> client("k", "").complete("s", "u", 10));
    }

    @Test
    void jsonModeAnswerThatIsNotJson_isRejected() {
        responseBody = answerWith("this is not json");

        assertFailure(502, () -> client("k", "").callTool("s", "u", "tool", "d", Map.of("type", "object"), 10));
    }

    @Test
    void aSlowService_timesOut() {
        responseBody = answerWith("late");
        delayMillis = 2500;
        GeminiAiClient impatient = new GeminiAiClient("k", "test-model", baseUrl(), 1, "");

        assertFailure(504, () -> impatient.complete("s", "u", 10));
    }

    @Test
    void schemaTypesAreCapitalisedEverywhere() {
        Map<String, Object> schema = Map.of(
                "type", "object",
                "properties", Map.of(
                        "tags", Map.of("type", "array", "items", Map.of("type", "string")),
                        "price", Map.of("type", "number")));

        String converted = GeminiAiClient.toGeminiSchema(schema).toString();

        assertThat(converted).contains("ARRAY", "STRING", "NUMBER", "OBJECT")
                .doesNotContain("array").doesNotContain("number");
    }

    private String answerWith(String text) {
        String escaped = text.replace("\\", "\\\\").replace("\"", "\\\"");
        return "{\"candidates\":[{\"content\":{\"role\":\"model\",\"parts\":[{\"text\":\"" + escaped
                + "\"}]},\"finishReason\":\"STOP\"}],\"usageMetadata\":{\"promptTokenCount\":10,"
                + "\"candidatesTokenCount\":5,\"totalTokenCount\":15}}";
    }

    private GeminiAiClient client(String key, String thinkingLevel) {
        return new GeminiAiClient(key, "test-model", baseUrl(), 5, thinkingLevel);
    }

    private String baseUrl() {
        return "http://" + server.getAddress().getAddress().getHostAddress() + ":" + server.getAddress().getPort();
    }

    private void assertFailure(int expectedStatus, org.assertj.core.api.ThrowableAssert.ThrowingCallable call) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ResponseStatusException.class,
                e -> assertThat(e.getStatusCode().value()).isEqualTo(expectedStatus));
    }
}