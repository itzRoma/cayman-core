package com.itzroma.cayman.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.io.BufferedReader;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.*;

@Component
public class KubectlExecutor {

    private final long timeoutSeconds;

    public KubectlExecutor(@Value("${cayman.k8s-executor.timeout-seconds:30}") long timeoutSeconds) {
        this.timeoutSeconds = timeoutSeconds;
    }

    public ExecResult runKubectl(String commandLine) throws Exception {
        // Hard guardrails
        var trimmed = commandLine.trim();
        if (!trimmed.toLowerCase().startsWith("kubectl ")) {
            throw new IllegalArgumentException("Only kubectl commands are allowed");
        }
        // Very basic injection guard (no shell metacharacters); we exec without a shell anyway.
        if (trimmed.contains("`") || trimmed.contains("|") || trimmed.contains("&") || trimmed.contains(";")) {
            throw new IllegalArgumentException("Unsupported characters in command");
        }

        // Split by spaces respecting simple quotes (MVP-level; can swap for a proper shell parser later)
        List<String> parts = new ArrayList<>();
        boolean inQuotes = false;
        StringBuilder cur = new StringBuilder();
        for (char c : trimmed.toCharArray()) {
            if (c == '"') {
                inQuotes = !inQuotes;
                continue;
            }
            if (!inQuotes && Character.isWhitespace(c)) {
                if (cur.length() > 0) {
                    parts.add(cur.toString());
                    cur.setLength(0);
                }
            } else {
                cur.append(c);
            }
        }
        if (cur.length() > 0) parts.add(cur.toString());

        ProcessBuilder pb = new ProcessBuilder(parts);
        // inherit user's env; if you need a specific kubeconfig:
        // pb.environment().put("KUBECONFIG", "/path/to/kubeconfig");
        pb.redirectErrorStream(false);

        Process proc = pb.start();

        Callable<String> readOut = () -> readAll(proc.getInputStream());
        Callable<String> readErr = () -> readAll(proc.getErrorStream());

        var pool = Executors.newFixedThreadPool(2);
        Future<String> outF = pool.submit(readOut);
        Future<String> errF = pool.submit(readErr);

        boolean finished = proc.waitFor(timeoutSeconds, TimeUnit.SECONDS);
        if (!finished) {
            proc.destroyForcibly();
            pool.shutdownNow();
            throw new TimeoutException("kubectl timed out after " + timeoutSeconds + "s");
        }

        int exit = proc.exitValue();
        String stdout = outF.get(1, TimeUnit.SECONDS);
        String stderr = errF.get(1, TimeUnit.SECONDS);
        pool.shutdown();

        return new ExecResult(exit, stdout, stderr);
    }

    private static String readAll(java.io.InputStream is) throws Exception {
        try (var br = new BufferedReader(new InputStreamReader(is, StandardCharsets.UTF_8))) {
            StringBuilder sb = new StringBuilder();
            String line;
            while ((line = br.readLine()) != null) sb.append(line).append('\n');
            return sb.toString();
        }
    }

    public record ExecResult(int exitCode, String stdout, String stderr) {
    }
}
