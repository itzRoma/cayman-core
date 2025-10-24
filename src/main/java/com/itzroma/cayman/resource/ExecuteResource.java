package com.itzroma.cayman.resource;

import com.itzroma.cayman.domain.entity.UserEntity;
import com.itzroma.cayman.domain.request.ExecuteRequest;
import com.itzroma.cayman.domain.response.ExecuteResponse;
import com.itzroma.cayman.service.ClusterService;
import com.itzroma.cayman.service.KubernetesCommandExecutor;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api")
public class ExecuteResource {
    private final KubernetesCommandExecutor executor;
    private final ClusterService clusterService;

    @PostMapping("/execute")
    public ResponseEntity<ExecuteResponse> execute(@RequestBody ExecuteRequest req, Authentication authentication) {
        var user = (UserEntity) authentication.getPrincipal();
        var cluster = clusterService.getCluster(req.clusterId(), user);
        var cmd = req.command().trim();
        var res = executor.execute(cluster, cmd);
        return ResponseEntity.ok(new ExecuteResponse(cmd, res.exitCode(), res.stdout(), res.stderr()));
    }
}
