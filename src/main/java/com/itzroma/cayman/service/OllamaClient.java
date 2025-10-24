package com.itzroma.cayman.service;

import com.itzroma.cayman.domain.request.OllamaRequest;
import com.itzroma.cayman.domain.response.OllamaResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.client.WebClient;

@Component
public class OllamaClient {
    private final WebClient http;
    private final String model;
    private final double temperature;

    public OllamaClient(
            @Value("${cayman.ollama.base-url}") String baseUrl,
            @Value("${cayman.ollama.model}") String model,
            @Value("${cayman.ollama.temperature:0.1}") double temperature
    ) {
        this.http = WebClient.builder()
                .baseUrl(baseUrl)
                .build();
        this.model = model;
        this.temperature = temperature;
    }

    public String generateKubectlCommand(String prompt) {
        var req = new OllamaRequest(model, prompt, false, temperature);

        var resp = http.post()
                .uri("/api/generate")
                .contentType(MediaType.APPLICATION_JSON)
                .accept(MediaType.APPLICATION_JSON)
                .bodyValue(req)
                .retrieve()
                .bodyToMono(OllamaResponse.class)
                .block();

        if (resp == null || resp.response() == null) {
            throw new IllegalStateException("Empty response from Ollama");
        }

        return resp.response().trim();
    }
}
