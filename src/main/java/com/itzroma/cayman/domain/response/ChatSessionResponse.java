package com.itzroma.cayman.domain.response;

import com.itzroma.cayman.domain.entity.ChatSessionStatus;

import java.time.OffsetDateTime;

public record ChatSessionResponse(
        Long id,
        String name,
        Long clusterId,
        String clusterName,
        ChatSessionStatus status,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
