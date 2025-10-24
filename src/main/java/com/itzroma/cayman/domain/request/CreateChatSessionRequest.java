package com.itzroma.cayman.domain.request;

import jakarta.validation.constraints.NotNull;

public record CreateChatSessionRequest(
        String name,
        @NotNull Long clusterId
) {
}
