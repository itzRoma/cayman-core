package com.itzroma.cayman.domain.request;

import jakarta.validation.constraints.NotNull;

public record ExecuteCommandRequest(@NotNull Long messageId) {
}
