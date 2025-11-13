package com.itzroma.cayman.resource;

import com.itzroma.cayman.domain.entity.UserEntity;
import com.itzroma.cayman.domain.request.ClusterRequest;
import com.itzroma.cayman.domain.response.ClusterResponse;
import com.itzroma.cayman.domain.response.ClusterHealthResponse;
import com.itzroma.cayman.service.ClusterService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;

import static org.springframework.http.HttpStatus.CREATED;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/clusters")
public class ClusterResource {
    private final ClusterService clusterService;

    @PostMapping
    public ResponseEntity<ClusterResponse> addCluster(@RequestBody ClusterRequest clusterRequest, Authentication authentication) {
        return new ResponseEntity<>(clusterService.addCluster(clusterRequest, (UserEntity) authentication.getPrincipal()), CREATED);
    }

    @GetMapping
    public ResponseEntity<List<ClusterResponse>> getClusters(Authentication authentication) {
        return ResponseEntity.ok(clusterService.getClusters((UserEntity) authentication.getPrincipal()));
    }

    @GetMapping("/{clusterId}/health")
    public ResponseEntity<ClusterHealthResponse> checkClusterHealth(
            @PathVariable Long clusterId,
            Authentication authentication
    ) {
        var response = clusterService.checkClusterHealth(clusterId, (UserEntity) authentication.getPrincipal());
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{clusterId}")
    public ResponseEntity<Void> deleteCluster(@PathVariable Long clusterId) {
        clusterService.deleteCluster(clusterId);
        return ResponseEntity.noContent().build();
    }
}
