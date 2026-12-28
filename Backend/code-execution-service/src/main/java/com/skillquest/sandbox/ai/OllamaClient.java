package com.skillquest.sandbox.ai;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;
import java.util.Optional;

/**
 * Appel du modele IA local (Ollama, API REST) :
 *   POST {ollama-url}/api/generate  {"model": "...", "prompt": "...", "stream": false}
 * Lancer Ollama : docker compose --profile ai up -d, puis
 *   docker exec skillquest-ollama ollama pull qwen2.5-coder:1.5b
 * Si Ollama est arrete, on renvoie Optional.empty() et l'indice vient des regles.
 */
@Component
public class OllamaClient {

    private final RestClient http;
    private final String model;

    public OllamaClient(@Value("${skillquest.ai.ollama-url:http://localhost:11434}") String url,
                        @Value("${skillquest.ai.model:qwen2.5-coder:1.5b}") String model,
                        @Value("${skillquest.ai.timeout-seconds:30}") int timeoutSeconds) {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2000);
        factory.setReadTimeout(timeoutSeconds * 1000);
        this.http = RestClient.builder().baseUrl(url).requestFactory(factory).build();
        this.model = model;
    }

    public String model() {
        return model;
    }

    public Optional<String> generate(String prompt) {
        try {
            OllamaResponse res = http.post()
                    .uri("/api/generate")
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of(
                            "model", model,
                            "prompt", prompt,
                            "stream", false,
                            "options", Map.of("temperature", 0.2, "num_predict", 300)))
                    .retrieve()
                    .body(OllamaResponse.class);
            if (res == null || res.response() == null || res.response().isBlank()) {
                return Optional.empty();
            }
            return Optional.of(res.response().strip());
        } catch (RuntimeException e) {
            return Optional.empty();   // Ollama arrete, modele absent, delai depasse...
        }
    }

    @JsonIgnoreProperties(ignoreUnknown = true)
    record OllamaResponse(String response) {
    }
}
