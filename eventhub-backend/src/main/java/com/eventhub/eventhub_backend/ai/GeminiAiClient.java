//
//package com.eventhub.eventhub_backend.ai;
//
//import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
//import com.fasterxml.jackson.annotation.JsonProperty;
//import lombok.extern.slf4j.Slf4j;
//import org.springframework.http.HttpStatus;
//import org.springframework.http.MediaType;
//import org.springframework.http.client.JdkClientHttpRequestFactory;
//import org.springframework.web.client.ResourceAccessException;
//import org.springframework.web.client.RestClient;
//import org.springframework.web.client.RestClientResponseException;
//import org.springframework.web.server.ResponseStatusException;
//
//import java.net.http.HttpClient;
//import java.time.Duration;
//import java.util.LinkedHashMap;
//import java.util.List;
//import java.util.Map;
//import java.util.stream.Collectors;
//
//@Slf4j
//public class GeminiAiClient implements AiClient {
//
//    private final String apiKey;
//    private final String model;
//    private final RestClient restClient;
//
//    public GeminiAiClient(String apiKey, String model,
//                          String baseUrl, int timeoutSeconds) {
//        this.apiKey = apiKey == null ? "" : apiKey.trim();
//        this.model = model;
//
//        HttpClient httpClient = HttpClient.newBuilder()
//                .connectTimeout(Duration.ofSeconds(5))
//                .build();
//
//        JdkClientHttpRequestFactory factory =
//                new JdkClientHttpRequestFactory(httpClient);
//        factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));
//
//        this.restClient = RestClient.builder()
//                .baseUrl(baseUrl)
//                .requestFactory(factory)
//                .build();
//    }
//
//    public static Object toGeminiSchema(Map<String, Object> schema) {
//        if (schema == null) {
//            return null;
//        }
//
//        Map<String, Object> converted = new java.util.LinkedHashMap<>();
//
//        for (Map.Entry<String, Object> entry : schema.entrySet()) {
//            String key = entry.getKey();
//            Object value = entry.getValue();
//
//            if ("type".equals(key) && value instanceof String) {
//                converted.put(key, ((String) value).toUpperCase());
//            } else if (value instanceof Map) {
//                converted.put(key, toGeminiSchema((Map<String, Object>) value));
//            } else if (value instanceof List) {
//                converted.put(key, ((List<?>) value).stream()
//                        .map(item -> item instanceof Map
//                                ? toGeminiSchema((Map<String, Object>) item)
//                                : item)
//                        .toList());
//            } else {
//                converted.put(key, value);
//            }
//        }
//
//        return converted;
//    }
//
//    @Override
//    public boolean isConfigured() {
//        return !apiKey.isEmpty();
//    }
//
//    @Override
//    public Map<String, Object> callTool(
//            String systemPrompt,
//            String userMessage,
//            String toolName,
//            String toolDescription,
//            Map<String, Object> inputSchema,
//            int maxTokens) {
//
//        Map<String, Object> function = new LinkedHashMap<>();
//        function.put("name", toolName);
//        function.put("description", toolDescription);
//        function.put("parameters", inputSchema);
//
//        Map<String, Object> tool = Map.of(
//                "functionDeclarations", List.of(function));
//
//        Map<String, Object> body = baseBody(
//                systemPrompt, userMessage, maxTokens);
//
//        body.put("tools", List.of(tool));
//        body.put("toolConfig", Map.of(
//                "functionCallingConfig", Map.of(
//                        "mode", "ANY",
//                        "allowedFunctionNames", List.of(toolName)
//                )
//        ));
//
//        GeminiResponse response = send(body);
//
//        return response.candidates().stream()
//                .filter(candidate -> candidate.content() != null)
//                .flatMap(candidate -> candidate.content().parts().stream())
//                .filter(part -> part.functionCall() != null)
//                .filter(part -> toolName.equals(part.functionCall().name()))
//                .map(part -> part.functionCall().args())
//                .filter(args -> args != null)
//                .findFirst()
//                .orElseThrow(() -> new ResponseStatusException(
//                        HttpStatus.BAD_GATEWAY,
//                        "The AI returned an unusable answer. Please try again"));
//    }
//
//    @Override
//    public String complete(
//            String systemPrompt,
//            String userMessage,
//            int maxTokens) {
//
//        GeminiResponse response = send(
//                baseBody(systemPrompt, userMessage, maxTokens));
//
//        String result = response.candidates().stream()
//                .filter(candidate -> candidate.content() != null)
//                .flatMap(candidate -> candidate.content().parts().stream())
//                .map(Part::text)
//                .filter(text -> text != null)
//                .collect(Collectors.joining("\n"))
//                .trim();
//
//        if (result.isEmpty()) {
//            throw new ResponseStatusException(
//                    HttpStatus.BAD_GATEWAY,
//                    "The AI returned an empty answer. Please try again");
//        }
//
//        return result;
//    }
//
//    private Map<String, Object> baseBody(
//            String systemPrompt,
//            String userMessage,
//            int maxTokens) {
//
//        Map<String, Object> body = new LinkedHashMap<>();
//
//        String prompt = systemPrompt + "\n\n" + userMessage;
//
//        body.put("contents", List.of(
//                Map.of(
//                        "role", "user",
//                        "parts", List.of(Map.of("text", prompt))
//                )
//        ));
//
//        body.put("generationConfig", Map.of(
//                "maxOutputTokens", maxTokens
//        ));
//
//        return body;
//    }
//
//    private GeminiResponse send(Map<String, Object> body) {
//
//        if (!isConfigured()) {
//            throw new ResponseStatusException(
//                    HttpStatus.SERVICE_UNAVAILABLE,
//                    "AI features are not configured on this server");
//        }
//
//        try {
//            GeminiResponse response = restClient.post()
//                    .uri("/v1beta/models/{model}:generateContent", model)
//                    .header("x-goog-api-key", apiKey)
//                    .contentType(MediaType.APPLICATION_JSON)
//                    .body(body)
//                    .retrieve()
//                    .body(GeminiResponse.class);
//
//            if (response == null || response.candidates() == null) {
//                throw new ResponseStatusException(
//                        HttpStatus.BAD_GATEWAY,
//                        "The AI service returned an empty answer");
//            }
//
//            if (response.usage() != null) {
//                log.info("Gemini AI call: model={} inputTokens={} outputTokens={}",
//                        model,
//                        response.usage().inputTokens(),
//                        response.usage().outputTokens());
//            }
//
//            return response;
//
////        } catch (RestClientResponseException e) {
////            log.warn("Gemini API answered with HTTP {}",
////                    e.getStatusCode().value());
////            throw mapFailure(e.getStatusCode().value());
////
////        } catch (ResourceAccessException e) {
////            log.warn("Gemini service not reachable or too slow: {}",
////                    e.getMessage());
////
////            throw new ResponseStatusException(
////                    HttpStatus.GATEWAY_TIMEOUT,
////                    "The AI service took too long to answer. Please try again");
////        }
//        } catch (RestClientResponseException e) {
//            String errorBody = e.getResponseBodyAsString();
//
//            log.warn("Gemini API answered with HTTP {}. Error: {}",
//                    e.getStatusCode().value(),
//                    errorBody.length() > 1000
//                            ? errorBody.substring(0, 1000)
//                            : errorBody);
//
//            throw mapFailure(e.getStatusCode().value());
//
//        } catch (ResourceAccessException e) {
//            log.warn("Gemini service not reachable or too slow: {}",
//                    e.getMessage());
//
//            throw new ResponseStatusException(
//                    HttpStatus.GATEWAY_TIMEOUT,
//                    "The AI service took too long to answer. Please try again");
//        }
//    }
//
//    private ResponseStatusException mapFailure(int status) {
//        return switch (status) {
//            case 401, 403 -> new ResponseStatusException(
//                    HttpStatus.SERVICE_UNAVAILABLE,
//                    "The Gemini service rejected this API key");
//
//            case 404 -> new ResponseStatusException(
//                    HttpStatus.SERVICE_UNAVAILABLE,
//                    "The configured Gemini model was not found");
//
//            case 429 -> new ResponseStatusException(
//                    HttpStatus.TOO_MANY_REQUESTS,
//                    "Gemini usage limit reached. Please try again later");
//
//            default -> new ResponseStatusException(
//                    HttpStatus.BAD_GATEWAY,
//                    "The Gemini service had a problem. Please try again");
//        };
//    }
//
//    @JsonIgnoreProperties(ignoreUnknown = true)
//    record GeminiResponse(
//            List<Candidate> candidates,
//            @JsonProperty("usageMetadata") Usage usage) {}
//
//    @JsonIgnoreProperties(ignoreUnknown = true)
//    record Candidate(Content content) {}
//
//    @JsonIgnoreProperties(ignoreUnknown = true)
//    record Content(List<Part> parts) {}
//
//    @JsonIgnoreProperties(ignoreUnknown = true)
//    record Part(
//            String text,
//            @JsonProperty("functionCall") FunctionCall functionCall) {}
//
//    @JsonIgnoreProperties(ignoreUnknown = true)
//    record FunctionCall(
//            String name,
//            Map<String, Object> args) {}
//
//    @JsonIgnoreProperties(ignoreUnknown = true)
//    record Usage(
//            @JsonProperty("promptTokenCount") Integer inputTokens,
//            @JsonProperty("candidatesTokenCount") Integer outputTokens) {}
//}
package com.eventhub.eventhub_backend.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.web.server.ResponseStatusException;
import tools.jackson.databind.json.JsonMapper;

import java.net.http.HttpClient;
import java.time.Duration;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

@Slf4j
public class GeminiAiClient implements AiClient {

    private final String apiKey;
    private final String model;
    private final String thinkingLevel;
    private final RestClient restClient;
    private final JsonMapper jsonMapper = JsonMapper.builder().build();

    public GeminiAiClient(String apiKey, String model, String baseUrl, int timeoutSeconds,
                          String thinkingLevel) {
        this.apiKey = apiKey == null ? "" : apiKey.trim();
        this.model = model;
        this.thinkingLevel = thinkingLevel == null ? "" : thinkingLevel.trim();

        HttpClient httpClient = HttpClient.newBuilder()
                .version(HttpClient.Version.HTTP_1_1)
                .connectTimeout(Duration.ofSeconds(5))
                .build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofSeconds(timeoutSeconds));

        this.restClient = RestClient.builder().baseUrl(baseUrl).requestFactory(factory).build();
    }

    @Override
    public boolean isConfigured() {
        return !apiKey.isEmpty();
    }

    /**
     * Asks Gemini for JSON that matches the schema. Gemini enforces the schema itself
     * ("structured output"), and we still validate the result afterwards.
     */
    @Override
    @SuppressWarnings("unchecked")
    public Map<String, Object> callTool(String systemPrompt, String userMessage, String toolName,
                                        String toolDescription, Map<String, Object> inputSchema, int maxTokens) {
        Map<String, Object> generation = generationConfig(maxTokens);
        generation.put("responseMimeType", "application/json");
        generation.put("responseSchema", toGeminiSchema(inputSchema));

        String text = send(body(systemPrompt + "\n\nTask: " + toolDescription, userMessage, generation));

        try {
            Map<String, Object> parsed = jsonMapper.readValue(text, Map.class);
            if (parsed == null || parsed.isEmpty()) {
                throw new IllegalStateException("empty JSON");
            }
            return parsed;
        } catch (RuntimeException e) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "The AI returned an unusable answer. Please try again");
        }
    }

    @Override
    public String complete(String systemPrompt, String userMessage, int maxTokens) {
        return send(body(systemPrompt, userMessage, generationConfig(maxTokens)));
    }

    // ---------- request building ----------

    private Map<String, Object> generationConfig(int maxTokens) {
        Map<String, Object> generation = new LinkedHashMap<>();
        generation.put("maxOutputTokens", maxTokens);
        if (!thinkingLevel.isEmpty()) {
            generation.put("thinkingConfig", Map.of("thinkingLevel", thinkingLevel));
        }
        return generation;
    }

    private Map<String, Object> body(String systemPrompt, String userMessage, Map<String, Object> generation) {
        Map<String, Object> body = new LinkedHashMap<>();
        body.put("systemInstruction", Map.of("parts", List.of(Map.of("text", systemPrompt))));
        body.put("contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", userMessage)))));
        body.put("generationConfig", generation);
        return body;
    }

    /** Gemini wants schema types in capitals (STRING, OBJECT...). We write them in lower case. */
    @SuppressWarnings("unchecked")
    static Map<String, Object> toGeminiSchema(Map<String, Object> schema) {
        return (Map<String, Object>) convert(schema);
    }

    private static Object convert(Object node) {
        if (node instanceof Map<?, ?> map) {
            Map<String, Object> out = new LinkedHashMap<>();
            for (Map.Entry<?, ?> entry : map.entrySet()) {
                String key = String.valueOf(entry.getKey());
                if ("type".equals(key) && entry.getValue() instanceof String type) {
                    out.put(key, type.toUpperCase(Locale.ROOT));
                } else {
                    out.put(key, convert(entry.getValue()));
                }
            }
            return out;
        }
        if (node instanceof List<?> list) {
            return list.stream().map(GeminiAiClient::convert).toList();
        }
        return node;
    }

    // ---------- sending and reading ----------

    private String send(Map<String, Object> body) {
        if (!isConfigured()) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "AI features are not configured on this server");
        }

        try {
            GenerateResponse response = restClient.post()
                    .uri("/v1beta/models/{model}:generateContent", model)
                    .header("x-goog-api-key", apiKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .body(GenerateResponse.class);
            return extractText(response);
        } catch (RestClientResponseException e) {
            throw mapFailure(e);
        } catch (ResourceAccessException e) {
            log.warn("AI service not reachable or too slow: {}", e.getMessage());
            throw new ResponseStatusException(HttpStatus.GATEWAY_TIMEOUT,
                    "The AI service took too long to answer. Please try again");
        }
    }

    private String extractText(GenerateResponse response) {
        if (response == null) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "The AI service returned an empty answer");
        }
        if (response.promptFeedback() != null && response.promptFeedback().blockReason() != null) {
            throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                    "The AI could not answer that request. Try rephrasing it");
        }
        if (response.candidates() == null || response.candidates().isEmpty()) {
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY, "The AI service returned an empty answer");
        }

        Candidate candidate = response.candidates().get(0);
        String text = candidate.content() == null || candidate.content().parts() == null
                ? ""
                : candidate.content().parts().stream()
                .filter(part -> part.text() != null && !Boolean.TRUE.equals(part.thought()))
                .map(Part::text)
                .collect(Collectors.joining())
                .trim();

        if (response.usageMetadata() != null) {
            log.info("AI call: model={} promptTokens={} answerTokens={} finish={}", model,
                    response.usageMetadata().promptTokenCount(),
                    response.usageMetadata().candidatesTokenCount(), candidate.finishReason());
        }

        if (text.isEmpty()) {
            String reason = candidate.finishReason();
            if ("SAFETY".equals(reason) || "PROHIBITED_CONTENT".equals(reason) || "BLOCKLIST".equals(reason)) {
                throw new ResponseStatusException(HttpStatus.UNPROCESSABLE_ENTITY,
                        "The AI could not answer that request. Try rephrasing it");
            }
            throw new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                    "The AI returned an empty answer. Please try again");
        }
        return text;
    }

    // Only the status code is logged: never the key, the prompt or the answer
    private ResponseStatusException mapFailure(RestClientResponseException e) {
        int status = e.getStatusCode().value();
        String errorBody = e.getResponseBodyAsString();
        boolean badKey = errorBody.contains("API_KEY_INVALID") || errorBody.contains("API key not valid")
                || errorBody.contains("API key expired");
        log.warn("AI service answered with HTTP {}", status);

        if (status == 401 || status == 403 || (status == 400 && badKey)) {
            return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "The AI service rejected this server's API key");
        }
        if (status == 404) {
            return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE,
                    "The configured AI model was not found. Check app.ai.model");
        }
        if (status == 429) {
            return new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS,
                    "The AI service is busy or its free allowance is used up. Please try again later");
        }
        if (status == 400) {
            log.warn("Gemini rejected the request. Check app.ai.model and app.ai.thinking-level");
        }
        return new ResponseStatusException(HttpStatus.BAD_GATEWAY,
                "The AI service had a problem. Please try again");
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record GenerateResponse(List<Candidate> candidates, PromptFeedback promptFeedback,
                            UsageMetadata usageMetadata) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Candidate(Content content, String finishReason) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Content(List<Part> parts) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record Part(String text, Boolean thought) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record PromptFeedback(String blockReason) {}

    @JsonIgnoreProperties(ignoreUnknown = true)
    record UsageMetadata(Integer promptTokenCount, Integer candidatesTokenCount, Integer totalTokenCount) {}
}