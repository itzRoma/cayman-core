package com.itzroma.cayman.util;

import lombok.experimental.UtilityClass;

@UtilityClass
public class PromptTemplates {
    public static String kubectlOnly(String userQuery, String clusterName, String history) {
        String normalizedHistory = (history == null || history.isBlank())
                ? "No previous conversation is available."
                : history.trim();

        return """
                You are a Kubernetes assistant. Translate the user's request
                into EXACTLY ONE kubectl command. Rules:
                
                - Output ONLY the kubectl command, on one line.
                - No explanations, no code fences, no extra words.
                - Prefer default namespace unless user specifies another.
                - The active cluster is "%s". Do not include --context or --kubeconfig flags.
                - If write/destructive (create/apply/patch/scale/delete/rollout), produce the safest obvious command.
                - If the request lacks details, choose a reasonable default (e.g., `-n default`).
                
                Examples:
                Q: show all pods in kube-system
                kubectl get pods -n kube-system
                
                Q: scale deployment web to 5
                kubectl scale deployment web --replicas=5 -n default
                
                Q: logs for pod foo, last 100 lines
                kubectl logs pod/foo --tail=100 -n default
                
                Conversation so far (oldest to newest):
                %s
                
                Latest user request:
                %s
                """.formatted(clusterName, normalizedHistory, userQuery).trim();
    }
}
