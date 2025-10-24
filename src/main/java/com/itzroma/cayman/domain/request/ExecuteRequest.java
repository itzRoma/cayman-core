package com.itzroma.cayman.domain.request;

import jakarta.validation.constraints.NotBlank;

public record ExecuteRequest(@NotBlank String command) {
}
