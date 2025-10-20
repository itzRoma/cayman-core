package com.itzroma.cayman.dto;

public record OllamaRequest(
        String model,
        String prompt,
        Boolean stream,
        Double temperature
) {
}
