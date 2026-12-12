package com.example.demo;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.io.IOException;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class GeminiServiceTest {

    @Test
    void sendsOfficialGenerateContentRequestAndReadsCandidateText() throws IOException {
        AtomicReference<String> apiKey = new AtomicReference<>();
        AtomicReference<String> requestBody = new AtomicReference<>();
        HttpServer server = server(200,
                "{\"candidates\":[{\"content\":{\"parts\":[{\"text\":\"Grounded answer\"}]}}]}",
                apiKey,
                requestBody);
        try {
            GeminiService service = service(server, "test-key");

            assertEquals("Grounded answer", service.generate("How many students?", "{\"total\":4}"));
            assertEquals("test-key", apiKey.get());
            JsonNode sent = new ObjectMapper().readTree(requestBody.get());
            assertEquals("user", sent.path("contents").path(0).path("role").asText());
            assertEquals(true, sent.path("systemInstruction").path("parts").isArray());
            assertEquals(true, sent.path("generationConfig").has("maxOutputTokens"));
        } finally {
            server.stop(0);
        }
    }

    @Test
    void reportsGeminiRateLimitingWithoutLeakingProviderResponse() throws IOException {
        HttpServer server = server(429, "{\"error\":\"provider detail\"}", new AtomicReference<>(),
                new AtomicReference<>());
        try {
            ChatbotException exception = assertThrows(
                    ChatbotException.class,
                    () -> service(server, "test-key").generate("Question", "{}")
            );
            assertEquals(HttpStatus.TOO_MANY_REQUESTS, exception.status());
            assertEquals(
                    "The AI service is rate-limited. Please try again shortly.",
                    exception.getMessage()
            );
        } finally {
            server.stop(0);
        }
    }

    @Test
    void reportsMissingBackendKeyAsServiceUnavailable() {
        GeminiService service = new GeminiService(
                "http://127.0.0.1:1/v1beta",
                "",
                "gemini-test",
                1000,
                1000
        );

        ChatbotException exception = assertThrows(
                ChatbotException.class,
                () -> service.generate("Question", "{}")
        );
        assertEquals(HttpStatus.SERVICE_UNAVAILABLE, exception.status());
    }

    private HttpServer server(
            int status,
            String response,
            AtomicReference<String> apiKey,
            AtomicReference<String> requestBody) throws IOException {
        HttpServer server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/v1beta/models/gemini-test:generateContent", exchange -> {
            apiKey.set(exchange.getRequestHeaders().getFirst("x-goog-api-key"));
            requestBody.set(new String(
                    exchange.getRequestBody().readAllBytes(),
                    StandardCharsets.UTF_8
            ));
            byte[] body = response.getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(status, body.length);
            exchange.getResponseBody().write(body);
            exchange.close();
        });
        server.start();
        return server;
    }

    private GeminiService service(HttpServer server, String apiKey) {
        return new GeminiService(
                "http://127.0.0.1:" + server.getAddress().getPort() + "/v1beta",
                apiKey,
                "gemini-test",
                1000,
                2000
        );
    }
}
