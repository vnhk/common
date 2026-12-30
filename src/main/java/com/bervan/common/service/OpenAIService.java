package com.bervan.common.service;

import com.bervan.logging.JsonLogger;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializationFeature;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

public class OpenAIService implements AIService {
    private static final String MODEL = "gpt-6-luna";
    private static final String RESPONSES_URL = "https://api.openai.com/v1/responses";
    private static final HttpClient CLIENT = HttpClient.newHttpClient();
    private static JsonLogger log = JsonLogger.getLogger(OpenAIService.class, "common");
    private final String messageInitialPrompt;
    private final ObjectMapper objectMapper = new ObjectMapper()
            .registerModule(new JavaTimeModule())
            .disable(SerializationFeature.WRITE_DATES_AS_TIMESTAMPS);

    public OpenAIService(String messageInitialPrompt) {
        this.messageInitialPrompt = messageInitialPrompt;
    }

    @Override
    public String askAI(String prompt, String apiKey) {
        return request(prompt, apiKey, null);
    }

    @Override
    public String askAIWithImage(String prompt, String base64Image, String mimeType, String apiKey) {
        var content = List.of(
                Map.of("type", "input_text", "text", prompt),
                Map.of("type", "input_image", "image_url", "data:" + mimeType + ";base64," + base64Image));
        return request(List.of(Map.of("role", "user", "content", content)), apiKey, null);
    }

    public record WebSearch(String id, Map<String, Object> format, int maxToolCalls) {
        public WebSearch(String id, Map<String, Object> format) {
            this(id, format, 1);
        }

        public WebSearch {
            if (maxToolCalls < 1) throw new IllegalArgumentException("A web search needs at least one tool call");
        }
    }

    public String askAIWithWebSearch(String prompt, String apiKey, WebSearch search) {
        return request(prompt, apiKey, search);
    }

    private void logPayload(WebSearch search, String stage, String payload, String apiKey) {
        String safe = payload.replace(apiKey, "[redacted]")
                .replaceAll("(?i)Bearer\\s+[^\\s\"]+", "Bearer [redacted]")
                .replaceAll("sk-[a-zA-Z0-9_*-]{8,}", "[redacted]")
                .replaceAll("(?i)(https?://[^\\s\"?#]+)[?#][^\\s\"]*", "$1")
                .replace("\n", " ").replace("\r", " ");
        int size = 2000;
        for (int i = 0; i < safe.length(); i += size) {
            log.info("OpenAI search={} {} part={}/{} {}", search.id(), stage, i / size + 1,
                    (safe.length() + size - 1) / size, safe.substring(i, Math.min(i + size, safe.length())));
        }
    }

    Map<String, Object> requestBody(Object input, WebSearch search) {
        boolean webSearch = search != null;
        Map<String, Object> requestBody = new HashMap<>();
        requestBody.put("model", MODEL);
        requestBody.put("instructions", messageInitialPrompt);
        requestBody.put("input", input);
        requestBody.put("store", false);
        requestBody.put("reasoning", Map.of("effort", webSearch ? "low" : "none"));
        if (webSearch) {
            requestBody.put("tools", List.of(Map.of("type", "web_search")));
            requestBody.put("tool_choice", "required");
            requestBody.put("max_tool_calls", search.maxToolCalls());
            requestBody.put("text", Map.of("format", search.format()));
            requestBody.put("include", List.of("web_search_call.action.sources"));
        }

        return requestBody;
    }

    private String request(Object input, String apiKey, WebSearch search) {
        if (apiKey == null || apiKey.isBlank()) return null;
        boolean webSearch = search != null;
        try {
            String requestBodyJson = objectMapper.writeValueAsString(requestBody(input, search));
            if (webSearch) logPayload(search, "request", requestBodyJson, apiKey);
            long start = System.nanoTime();
            HttpRequest request = HttpRequest.newBuilder()
                    .uri(URI.create(RESPONSES_URL))
                    .timeout(java.time.Duration.ofSeconds(90))
                    .header("Authorization", "Bearer " + apiKey)
                    .header("Content-Type", "application/json")
                    .POST(HttpRequest.BodyPublishers.ofString(requestBodyJson))
                    .build();
            HttpResponse<String> response = CLIENT.send(request, HttpResponse.BodyHandlers.ofString());

            if (webSearch) {
                log.info("OpenAI search={} HTTP={} requestId={} elapsedMs={}", search.id(), response.statusCode(),
                        response.headers().firstValue("x-request-id").orElse("-"), (System.nanoTime() - start) / 1_000_000);
                logPayload(search, "response", response.body(), apiKey);
                if (response.statusCode() != 200) {
                    throw new IllegalStateException("OpenAI HTTP " + response.statusCode());
                }
            }
            if (response.statusCode() != 200) {
                throw new RuntimeException("OpenAI Responses API error: HTTP " + response.statusCode() + " " + response.body());
            }

            JsonNode result = objectMapper.readTree(response.body());
            if (!"completed".equals(result.path("status").asText())) {
                throw new IllegalStateException("OpenAI response status: " + result.path("status").asText());
            }
            boolean searched = false;
            StringBuilder text = new StringBuilder();
            for (JsonNode item : result.path("output")) {
                if (webSearch && "web_search_call".equals(item.path("type").asText())) {
                    searched |= "completed".equals(item.path("status").asText());
                    log.info("OpenAI search={} model={}, responseId={}, action={}, status={}", search.id(),
                            result.path("model").asText(), result.path("id").asText(),
                            item.path("action").path("type").asText(), item.path("status").asText());
                }
                if (!"message".equals(item.path("type").asText())) continue;
                for (JsonNode part : item.path("content")) {
                    if ("output_text".equals(part.path("type").asText())) {
                        text.append(part.path("text").asText()).append('\n');
                    }
                }
            }
            if (webSearch && (!searched || text.isEmpty())) {
                throw new IllegalStateException("Missing completed web search or output text");
            }
            return text.isEmpty() ? null : text.toString().strip();
        } catch (Exception e) {
            if (e instanceof InterruptedException) Thread.currentThread().interrupt();
            if (webSearch) {
                logPayload(search, "failure", e.toString(), apiKey);
                throw new IllegalStateException("OpenAI web search failed, search=" + search.id());
            }
            log.error("Failed to process OpenAI response: " + e.getMessage(), e);
            return null;
        }
    }
}
