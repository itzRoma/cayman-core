package com.itzroma.cayman.domain.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record QueryRequest(@NotBlank String question, @NotNull Long clusterId) {
}
