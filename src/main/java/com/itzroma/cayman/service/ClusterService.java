package com.itzroma.cayman.service;

import com.itzroma.cayman.domain.entity.ClusterEntity;
import com.itzroma.cayman.domain.entity.UserEntity;
import com.itzroma.cayman.domain.request.ClusterRequest;
import com.itzroma.cayman.domain.response.ClusterResponse;
import com.itzroma.cayman.domain.response.ClusterHealthResponse;
import com.itzroma.cayman.repository.ClusterRepository;
import io.kubernetes.client.openapi.ApiClient;
import lombok.RequiredArgsConstructor;
import okhttp3.Request;
import okhttp3.Response;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.io.IOException;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ClusterService {
    private final ClusterRepository clusterRepository;
    private final KubernetesClientFactory clientFactory;

    public ClusterResponse addCluster(ClusterRequest clusterRequest, UserEntity user) {
        ClusterEntity clusterEntity = new ClusterEntity(clusterRequest.name(), clusterRequest.config());
        clusterEntity.setUser(user);
        ClusterEntity savedCluster = clusterRepository.save(clusterEntity);
        return new ClusterResponse(savedCluster.getId(), savedCluster.getName());
    }

    public List<ClusterResponse> getClusters(UserEntity user) {
        return clusterRepository.getAllByUser(user).stream()
                .map(c -> new ClusterResponse(c.getId(), c.getName()))
                .toList();
    }

    public void deleteCluster(Long id) {
        clusterRepository.deleteById(id);
    }

    public ClusterHealthResponse checkClusterHealth(Long clusterId, UserEntity user) {
        ClusterEntity cluster = getCluster(clusterId, user);
        try {
            ApiClient client = clientFactory.buildClient(cluster);
            return probeCluster(cluster, client);
        } catch (Exception e) {
            return new ClusterHealthResponse(cluster.getId(), false, e.getMessage());
        }
    }

    public ClusterEntity getCluster(Long id, UserEntity user) {
        return clusterRepository.findByIdAndUser(id, user)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cluster not found"));
    }

    private ClusterHealthResponse probeCluster(ClusterEntity cluster, ApiClient client) {
        String[] paths = {"/readyz", "/healthz", "/version"};
        String lastMessage = "Cluster is unreachable";

        for (String path : paths) {
            try (Response response = client.getHttpClient().newCall(new Request.Builder()
                    .url(join(client.getBasePath(), path))
                    .get()
                    .build()).execute()) {
                if (response.isSuccessful()) {
                    return new ClusterHealthResponse(cluster.getId(), true, "OK");
                }
                String body = response.body() != null ? response.body().string() : "";
                lastMessage = body.isBlank()
                        ? "HTTP %d: %s".formatted(response.code(), response.message())
                        : body;
            } catch (IOException ioException) {
                lastMessage = ioException.getMessage();
            }
        }
        return new ClusterHealthResponse(cluster.getId(), false, lastMessage);
    }

    private String join(String base, String path) {
        if (base.endsWith("/") && path.startsWith("/")) {
            return base.substring(0, base.length() - 1) + path;
        }
        if (!base.endsWith("/") && !path.startsWith("/")) {
            return base + "/" + path;
        }
        return base + path;
    }
}
