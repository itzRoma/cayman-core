package com.itzroma.cayman.domain.response;

public record ExecuteResponse(String command, int exitCode, String stdout, String stderr) {
}
