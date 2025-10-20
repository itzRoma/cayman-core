package com.itzroma.cayman.dto;

public record OllamaResponse(
        String model,
        String created_at,
        String response,
        boolean done
) {
}
