package com.itzroma.cayman.domain.response;

public record QueryResponse(String command, boolean requiresConfirmation) {
}
