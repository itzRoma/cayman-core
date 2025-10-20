package com.itzroma.cayman.resource;

import com.itzroma.cayman.service.KubectlExecutor;
import jakarta.validation.constraints.NotBlank;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

record ExecuteRequest(@NotBlank String command) {
}

record ExecuteResponse(String command, int exitCode, String stdout, String stderr) {
}

@RestController
@RequiredArgsConstructor
@RequestMapping("/api")
public class ExecuteResource {

    private final KubectlExecutor executor;

    @PostMapping("/execute")
    public ResponseEntity<ExecuteResponse> execute(@RequestBody ExecuteRequest req) throws Exception {
        var cmd = req.command().trim();
        var res = executor.runKubectl(cmd);
        return ResponseEntity.ok(new ExecuteResponse(cmd, res.exitCode(), res.stdout(), res.stderr()));
    }
}
