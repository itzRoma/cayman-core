package com.itzroma.cayman.service;

import com.itzroma.cayman.domain.entity.ClusterEntity;
import com.itzroma.cayman.domain.entity.UserEntity;
import com.itzroma.cayman.domain.request.ClusterRequest;
import com.itzroma.cayman.domain.response.ClusterResponse;
import com.itzroma.cayman.repository.ClusterRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

@Service
@RequiredArgsConstructor
public class ClusterService {
    private final ClusterRepository clusterRepository;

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

    public ClusterEntity getCluster(Long id, UserEntity user) {
        return clusterRepository.findByIdAndUser(id, user)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Cluster not found"));
    }
}
