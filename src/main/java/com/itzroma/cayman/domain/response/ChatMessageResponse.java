package com.itzroma.cayman.domain.response;

import com.itzroma.cayman.domain.entity.ChatMessageSender;

import java.time.OffsetDateTime;

public record ChatMessageResponse(
        Long id,
        Long sessionId,
        ChatMessageSender sender,
        String content,
        String command,
        Boolean requiresConfirmation,
        Integer exitCode,
        String stdout,
        String stderr,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {
}
