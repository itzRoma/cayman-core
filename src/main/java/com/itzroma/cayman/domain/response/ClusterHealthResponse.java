package com.itzroma.cayman.domain.response;

public record ClusterHealthResponse(
        Long clusterId,
        boolean reachable,
        String message
) {
}
