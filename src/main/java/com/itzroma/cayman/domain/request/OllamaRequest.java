package com.itzroma.cayman.domain.request;

public record OllamaRequest(
        String model,
        String prompt,
        Boolean stream,
        Double temperature
) {
}
