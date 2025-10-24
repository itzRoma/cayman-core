package com.itzroma.cayman.domain.response;

public record OllamaResponse(
        String model,
        String created_at,
        String response,
        boolean done
) {
}
