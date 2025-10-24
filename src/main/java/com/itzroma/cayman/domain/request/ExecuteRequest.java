package com.itzroma.cayman.domain.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;

public record ExecuteRequest(@NotBlank String command, @NotNull Long clusterId) {
}
