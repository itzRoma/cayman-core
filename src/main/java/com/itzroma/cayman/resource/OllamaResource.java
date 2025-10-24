package com.itzroma.cayman.resource;

import com.itzroma.cayman.domain.entity.UserEntity;
import com.itzroma.cayman.domain.request.QueryRequest;
import com.itzroma.cayman.domain.response.QueryResponse;
import com.itzroma.cayman.service.ClusterService;
import com.itzroma.cayman.service.OllamaClient;
import com.itzroma.cayman.util.PromptTemplates;
import com.itzroma.cayman.util.Safety;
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
public class OllamaResource {
    private final OllamaClient ollama;
    private final ClusterService clusterService;

    @PostMapping("/query")
    public ResponseEntity<QueryResponse> query(@RequestBody QueryRequest req, Authentication authentication) {
        var user = (UserEntity) authentication.getPrincipal();
        var cluster = clusterService.getCluster(req.clusterId(), user);

        var prompt = PromptTemplates.kubectlOnly(req.question(), cluster.getName());
        var command = ollama.generateKubectlCommand(prompt)
                // guard: ensure it starts with kubectl
                .replaceAll("^[\\s`]*", "")
                .replaceAll("[\\s`]*$", "");
        if (!command.toLowerCase().startsWith("kubectl")) {
            // fallback: safest default for read
            command = "kubectl get pods -n default";
        }
        var confirm = Safety.requiresConfirmation(command);
        return ResponseEntity.ok(new QueryResponse(command, confirm));
    }
}
