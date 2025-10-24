package com.itzroma.cayman.domain.response;

public record AppendMessageResponse(
        ChatMessageResponse userMessage,
        ChatMessageResponse assistantMessage
) {
}
