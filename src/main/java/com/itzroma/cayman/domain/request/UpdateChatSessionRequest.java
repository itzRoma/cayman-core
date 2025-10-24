package com.itzroma.cayman.domain.request;

import com.itzroma.cayman.domain.entity.ChatSessionStatus;

public record UpdateChatSessionRequest(
        String name,
        ChatSessionStatus status
) {
}
