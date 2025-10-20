package com.itzroma.cayman.resource;

import com.itzroma.cayman.service.OllamaClient;
import com.itzroma.cayman.util.PromptTemplates;
import com.itzroma.cayman.util.Safety;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

record QueryRequest(@NotBlank String question) {
}

record QueryResponse(String command, boolean requiresConfirmation) {
}

@RestController
@RequiredArgsConstructor
@RequestMapping("/api")
public class OllamaResource {
    private final OllamaClient ollama;

    @PostMapping("/query")
    public ResponseEntity<QueryResponse> query(@RequestBody QueryRequest req) {
        var prompt = PromptTemplates.kubectlOnly(req.question());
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
