package com.itzroma.cayman.service;

import com.itzroma.cayman.domain.entity.ClusterEntity;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.dataformat.yaml.YAMLFactory;
import io.kubernetes.client.openapi.ApiClient;
import lombok.RequiredArgsConstructor;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import org.springframework.stereotype.Component;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Component
@RequiredArgsConstructor
public class KubernetesCommandExecutor {

    private static final MediaType JSON_MEDIA_TYPE = MediaType.parse("application/json");
    private static final MediaType MERGE_PATCH_MEDIA_TYPE = MediaType.parse("application/merge-patch+json");

    private static final Map<String, String> VALUE_FLAG_ALIASES = Map.ofEntries(
            Map.entry("--namespace", "namespace"),
            Map.entry("-n", "namespace"),
            Map.entry("--output", "output"),
            Map.entry("-o", "output"),
            Map.entry("--selector", "selector"),
            Map.entry("-l", "selector"),
            Map.entry("--field-selector", "field-selector"),
            Map.entry("--replicas", "replicas"),
            Map.entry("--tail", "tail"),
            Map.entry("--since", "since"),
            Map.entry("--since-time", "since-time"),
            Map.entry("--grace-period", "grace-period"),
            Map.entry("--timeout", "timeout"),
            Map.entry("--container", "container"),
            Map.entry("-c", "container")
    );

    private static final Map<String, String> BOOLEAN_FLAG_ALIASES = Map.ofEntries(
            Map.entry("--all-namespaces", "all-namespaces"),
            Map.entry("-A", "all-namespaces"),
            Map.entry("--force", "force"),
            Map.entry("--ignore-not-found", "ignore-not-found"),
            Map.entry("--previous", "previous"),
            Map.entry("--follow", "follow"),
            Map.entry("-f", "follow"),
            Map.entry("--all", "all")
    );

    private final KubernetesClientFactory clientFactory;
    private final ObjectMapper jsonMapper;
    private final ObjectMapper yamlMapper = new ObjectMapper(new YAMLFactory());

    {
        yamlMapper.findAndRegisterModules();
    }

    public ExecResult execute(ClusterEntity cluster, String commandLine) {
        var trimmed = commandLine.trim();
        if (!trimmed.toLowerCase(Locale.ROOT).startsWith("kubectl")) {
            return new ExecResult(1, "", "Only kubectl commands are supported");
        }

        ApiClient client = clientFactory.buildClient(cluster);
        try {
            ParsedCommand command = parse(trimmed);
            return switch (command.verb()) {
                case "get" -> handleGet(client, command);
                case "describe" -> handleDescribe(client, command);
                case "logs" -> handleLogs(client, command);
                case "delete" -> handleDelete(client, command);
                case "scale" -> handleScale(client, command);
                default -> new ExecResult(1, "", "Unsupported kubectl verb: " + command.verb());
            };
        } catch (IllegalArgumentException e) {
            return new ExecResult(1, "", e.getMessage());
        } catch (IOException e) {
            return new ExecResult(1, "", "Failed to talk to Kubernetes API: " + e.getMessage());
        }
    }

    private ExecResult handleGet(ApiClient client, ParsedCommand command) throws IOException {
        ResourceRef ref = extractResource(command, false);

        Map<String, String> query = new LinkedHashMap<>();
        command.flag("selector").ifPresent(v -> query.put("labelSelector", v));
        command.flag("field-selector").ifPresent(v -> query.put("fieldSelector", v));
        command.flag("timeout").ifPresent(v -> query.put("timeoutSeconds", v));

        String path = ref.type().buildPath(command.namespace(), ref.name(), command.allNamespaces());
        return performJsonRequest(client, path, "GET", query, null, JSON_MEDIA_TYPE, command.outputFormat());
    }

    private ExecResult handleDescribe(ApiClient client, ParsedCommand command) throws IOException {
        ResourceRef ref = extractResource(command, true);
        String path = ref.type().buildPath(command.namespace(), ref.name(), command.allNamespaces());
        return performJsonRequest(client, path, "GET", Map.of(), null, JSON_MEDIA_TYPE, OutputFormat.YAML);
    }

    private ExecResult handleLogs(ApiClient client, ParsedCommand command) throws IOException {
        if (command.args().isEmpty()) {
            throw new IllegalArgumentException("kubectl logs requires a target pod");
        }
        if (command.allNamespaces()) {
            throw new IllegalArgumentException("kubectl logs does not support --all-namespaces");
        }
        if (command.boolFlag("follow")) {
            throw new IllegalArgumentException("Streaming logs (--follow/-f) are not supported via the API adapter");
        }

        var podTarget = command.args().get(0);
        String podName = podTarget;
        if (podTarget.contains("/")) {
            String[] parts = podTarget.split("/", 2);
            if (!ResourceType.PODS.aliasMatches(parts[0])) {
                throw new IllegalArgumentException("Unsupported logs target: " + podTarget);
            }
            podName = parts[1];
        }

        String namespace = command.namespace();
        String path = "/api/v1/namespaces/" + encodeSegment(namespace) + "/pods/" + encodeSegment(podName) + "/log";

        Map<String, String> query = new LinkedHashMap<>();
        command.flag("container").ifPresent(v -> query.put("container", v));
        command.flag("tail").ifPresent(v -> query.put("tailLines", v));
        command.flag("since").ifPresent(v -> query.put("sinceSeconds", v));
        command.flag("since-time").ifPresent(v -> query.put("sinceTime", v));
        if (command.boolFlag("previous")) {
            query.put("previous", "true");
        }

        try (Response response = executeRequest(client, path, "GET", query, null, null, "text/plain")) {
            String body = response.body() != null ? response.body().string() : "";
            if (!response.isSuccessful()) {
                return new ExecResult(response.code(), "", body.isEmpty() ? response.message() : body);
            }
            return new ExecResult(0, body, "");
        }
    }

    private ExecResult handleDelete(ApiClient client, ParsedCommand command) throws IOException {
        ResourceRef ref = extractResource(command, false);

        boolean deleteAll = command.boolFlag("all");
        if (ref.name() == null && !deleteAll) {
            throw new IllegalArgumentException("kubectl delete requires a resource name or --all selector");
        }
        if (deleteAll && ref.name() != null) {
            throw new IllegalArgumentException("Cannot specify a resource name together with --all");
        }
        if (deleteAll && command.allNamespaces() && ref.type().namespaced) {
            throw new IllegalArgumentException("Deleting all resources across namespaces is not supported");
        }

        Map<String, String> query = new LinkedHashMap<>();
        command.flag("selector").ifPresent(v -> query.put("labelSelector", v));
        command.flag("field-selector").ifPresent(v -> query.put("fieldSelector", v));
        command.flag("grace-period").ifPresent(v -> query.put("gracePeriodSeconds", v));

        String path = ref.type().buildPath(command.namespace(), deleteAll ? null : ref.name(), command.allNamespaces());

        try (Response response = executeRequest(client, path, "DELETE", query, null, JSON_MEDIA_TYPE, "application/json")) {
            String body = response.body() != null ? response.body().string() : "";
            if (!response.isSuccessful()) {
                if (response.code() == 404 && command.boolFlag("ignore-not-found")) {
                    return new ExecResult(0, "Resource not found; ignoring as requested", "");
                }
                return new ExecResult(response.code(), "", body.isEmpty() ? response.message() : body);
            }
            if (body.isEmpty()) {
                return new ExecResult(0, "Delete request accepted by API server", "");
            }
            return formatJsonBody(body, command.outputFormat());
        }
    }

    private ExecResult handleScale(ApiClient client, ParsedCommand command) throws IOException {
        ResourceRef ref = extractResource(command, true);
        if (!ref.type().supportsScale()) {
            throw new IllegalArgumentException("kubectl scale is not supported for resource type " + ref.type().plural());
        }
        if (command.allNamespaces()) {
            throw new IllegalArgumentException("kubectl scale does not support --all-namespaces");
        }
        String replicas = command.flag("replicas")
                .orElseThrow(() -> new IllegalArgumentException("--replicas is required for kubectl scale"));

        String path = ref.type().buildPath(command.namespace(), ref.name(), false) + "/scale";
        String payload = "{\"spec\":{\"replicas\":" + replicas + "}}";

        return performJsonRequest(client, path, "PATCH", Map.of(), payload, MERGE_PATCH_MEDIA_TYPE, OutputFormat.JSON);
    }

    private ExecResult performJsonRequest(
            ApiClient client,
            String path,
            String method,
            Map<String, String> queryParams,
            String payload,
            MediaType contentType,
            OutputFormat format
    ) throws IOException {
        RequestBody body = null;
        if (payload != null) {
            body = RequestBody.create(payload, contentType != null ? contentType : JSON_MEDIA_TYPE);
        }
        try (Response response = executeRequest(client, path, method, queryParams, body, contentType, "application/json")) {
            String responseBody = response.body() != null ? response.body().string() : "";
            if (!response.isSuccessful()) {
                return new ExecResult(response.code(), "", responseBody.isEmpty() ? response.message() : responseBody);
            }
            if (responseBody.isEmpty()) {
                return new ExecResult(0, "", "");
            }
            return formatJsonBody(responseBody, format);
        }
    }

    private ExecResult formatJsonBody(String body, OutputFormat format) {
        try {
            JsonNode node = jsonMapper.readTree(body);
            String stdout = switch (format) {
                case YAML -> yamlMapper.writeValueAsString(node);
                case JSON -> jsonMapper.writerWithDefaultPrettyPrinter().writeValueAsString(node);
            };
            return new ExecResult(0, stdout, "");
        } catch (Exception e) {
            return new ExecResult(0, body, "");
        }
    }

    private Response executeRequest(
            ApiClient client,
            String path,
            String method,
            Map<String, String> queryParams,
            RequestBody body,
            MediaType contentType,
            String accept
    ) throws IOException {
        String base = client.getBasePath();
        if (base.endsWith("/") && path.startsWith("/")) {
            base = base.substring(0, base.length() - 1);
        }
        HttpUrl.Builder urlBuilder = Objects.requireNonNull(HttpUrl.parse(base + path)).newBuilder();
        if (queryParams != null) {
            queryParams.forEach(urlBuilder::addQueryParameter);
        }
        HttpUrl url = urlBuilder.build();

        RequestBody requestBody = body;
        if (requestBody == null && requiresBody(method)) {
            requestBody = RequestBody.create(new byte[0], contentType != null ? contentType : JSON_MEDIA_TYPE);
        }

        Request.Builder builder = new Request.Builder()
                .url(url)
                .method(method, requiresBody(method) ? requestBody : null);

        if (accept != null) {
            builder.header("Accept", accept);
        }
        if (requiresBody(method) && contentType != null) {
            builder.header("Content-Type", contentType.toString());
        } else if (body != null && contentType != null) {
            builder.header("Content-Type", contentType.toString());
        }

        return client.getHttpClient().newCall(builder.build()).execute();
    }

    private static boolean requiresBody(String method) {
        return "POST".equalsIgnoreCase(method) || "PUT".equalsIgnoreCase(method) || "PATCH".equalsIgnoreCase(method);
    }

    private static ParsedCommand parse(String commandLine) {
        List<String> tokens = tokenize(commandLine);
        if (tokens.size() < 2) {
            throw new IllegalArgumentException("kubectl command is missing action");
        }
        String verb = tokens.get(1).toLowerCase(Locale.ROOT);

        List<String> args = new ArrayList<>();
        Map<String, String> flags = new LinkedHashMap<>();
        Set<String> booleans = new java.util.HashSet<>();

        for (int i = 2; i < tokens.size(); i++) {
            String token = tokens.get(i);
            if (token.isBlank()) {
                continue;
            }
            if (token.startsWith("-")) {
                String rawFlag = token;
                String value = null;

                if (token.contains("=")) {
                    int idx = token.indexOf('=');
                    rawFlag = token.substring(0, idx);
                    value = token.substring(idx + 1);
                } else if (!token.startsWith("--") && token.length() > 2) {
                    rawFlag = token.substring(0, 2);
                    value = token.substring(2);
                }

                String boolKey = BOOLEAN_FLAG_ALIASES.get(rawFlag);
                if (boolKey != null) {
                    if (value != null && !value.isEmpty()) {
                        throw new IllegalArgumentException("Flag " + rawFlag + " does not take a value");
                    }
                    booleans.add(boolKey);
                    continue;
                }

                String valueKey = VALUE_FLAG_ALIASES.get(rawFlag);
                if (valueKey != null) {
                    if (value == null || value.isEmpty()) {
                        if (i + 1 >= tokens.size()) {
                            throw new IllegalArgumentException("Flag " + rawFlag + " requires a value");
                        }
                        value = tokens.get(++i);
                    }
                    flags.put(valueKey, value);
                    continue;
                }

                throw new IllegalArgumentException("Unsupported flag: " + rawFlag);
            }

            args.add(token);
        }

        return new ParsedCommand(verb, List.copyOf(args), Map.copyOf(flags), Set.copyOf(booleans));
    }

    private static List<String> tokenize(String commandLine) {
        List<String> tokens = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        boolean inSingle = false;
        boolean inDouble = false;

        for (char c : commandLine.toCharArray()) {
            if (c == '"' && !inSingle) {
                inDouble = !inDouble;
                continue;
            }
            if (c == '\'' && !inDouble) {
                inSingle = !inSingle;
                continue;
            }
            if (!inSingle && !inDouble && Character.isWhitespace(c)) {
                if (current.length() > 0) {
                    tokens.add(current.toString());
                    current.setLength(0);
                }
            } else {
                current.append(c);
            }
        }
        if (current.length() > 0) {
            tokens.add(current.toString());
        }
        return tokens;
    }

    private ResourceRef extractResource(ParsedCommand command, boolean nameRequired) {
        if (command.args().isEmpty()) {
            throw new IllegalArgumentException("kubectl " + command.verb() + " requires a resource type");
        }
        ResourceRef ref = parseResource(command.args());
        if (nameRequired && ref.name() == null) {
            throw new IllegalArgumentException("kubectl " + command.verb() + " requires a resource name");
        }
        if (command.allNamespaces() && ref.name() != null) {
            throw new IllegalArgumentException("Cannot use --all-namespaces when targeting a specific resource");
        }
        return ref;
    }

    private static ResourceRef parseResource(List<String> args) {
        String first = args.get(0);
        String resourceToken;
        String name = null;

        if (first.contains("/")) {
            String[] parts = first.split("/", 2);
            resourceToken = parts[0];
            name = parts[1];
        } else {
            resourceToken = first;
            if (args.size() > 1) {
                String second = args.get(1);
                if (!second.startsWith("-")) {
                    name = second;
                }
            }
        }

        ResourceType type = ResourceType.fromAlias(resourceToken)
                .orElseThrow(() -> new IllegalArgumentException("Unknown resource type: " + resourceToken));
        return new ResourceRef(type, name);
    }

    private static String encodeSegment(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private record ParsedCommand(String verb, List<String> args, Map<String, String> flags, Set<String> boolFlags) {
        String namespace() {
            return flags.getOrDefault("namespace", "default");
        }

        boolean allNamespaces() {
            return boolFlags.contains("all-namespaces");
        }

        OutputFormat outputFormat() {
            String output = flags.get("output");
            if (output == null) {
                return OutputFormat.JSON;
            }
            return switch (output.toLowerCase(Locale.ROOT)) {
                case "yaml", "yml" -> OutputFormat.YAML;
                case "json" -> OutputFormat.JSON;
                default -> throw new IllegalArgumentException("Unsupported output format: " + output);
            };
        }

        java.util.Optional<String> flag(String name) {
            return java.util.Optional.ofNullable(flags.get(name));
        }

        boolean boolFlag(String name) {
            return boolFlags.contains(name);
        }
    }

    private enum OutputFormat {
        JSON,
        YAML
    }

    private record ResourceRef(ResourceType type, String name) {
    }

    private enum ResourceType {
        PODS(true, "", "v1", "pods", false, Set.of("pods", "pod", "po")),
        SERVICES(true, "", "v1", "services", false, Set.of("services", "service", "svc")),
        DEPLOYMENTS(true, "apps", "v1", "deployments", true, Set.of("deployments", "deployment", "deploy", "deploys")),
        STATEFULSETS(true, "apps", "v1", "statefulsets", true, Set.of("statefulsets", "statefulset", "sts")),
        DAEMONSETS(true, "apps", "v1", "daemonsets", true, Set.of("daemonsets", "daemonset", "ds")),
        REPLICASETS(true, "apps", "v1", "replicasets", true, Set.of("replicasets", "replicaset", "rs")),
        JOBS(true, "batch", "v1", "jobs", false, Set.of("jobs", "job")),
        CRONJOBS(true, "batch", "v1", "cronjobs", false, Set.of("cronjobs", "cronjob", "cj")),
        NODES(false, "", "v1", "nodes", false, Set.of("nodes", "node", "no")),
        NAMESPACES(false, "", "v1", "namespaces", false, Set.of("namespaces", "namespace", "ns")),
        CONFIGMAPS(true, "", "v1", "configmaps", false, Set.of("configmaps", "configmap", "cm")),
        SECRETS(true, "", "v1", "secrets", false, Set.of("secrets", "secret")),
        PVC(true, "", "v1", "persistentvolumeclaims", false, Set.of("persistentvolumeclaims", "persistentvolumeclaim", "pvc")),
        PV(false, "", "v1", "persistentvolumes", false, Set.of("persistentvolumes", "persistentvolume", "pv")),
        EVENTS(true, "", "v1", "events", false, Set.of("events", "event")),
        INGRESSES(true, "networking.k8s.io", "v1", "ingresses", false, Set.of("ingresses", "ingress", "ing")),
        HPA(true, "autoscaling", "v2", "horizontalpodautoscalers", false, Set.of("horizontalpodautoscalers", "hpa"))
        ;

        private final boolean namespaced;
        private final String group;
        private final String version;
        private final String plural;
        private final boolean supportsScale;
        private final Set<String> aliases;

        ResourceType(boolean namespaced, String group, String version, String plural, boolean supportsScale, Set<String> aliases) {
            this.namespaced = namespaced;
            this.group = group;
            this.version = version;
            this.plural = plural;
            this.supportsScale = supportsScale;
            this.aliases = aliases;
        }

        static java.util.Optional<ResourceType> fromAlias(String alias) {
            String normalized = alias.toLowerCase(Locale.ROOT);
            for (ResourceType type : values()) {
                if (type.plural.equals(normalized) || type.aliases.contains(normalized)) {
                    return java.util.Optional.of(type);
                }
            }
            return java.util.Optional.empty();
        }

        boolean aliasMatches(String token) {
            return aliases.contains(token.toLowerCase(Locale.ROOT)) || plural.equalsIgnoreCase(token);
        }

        String buildPath(String namespace, String name, boolean allNamespaces) {
            String prefix = group.isEmpty() ? "/api/" + version : "/apis/" + group + "/" + version;

            if (!namespaced) {
                String base = prefix + "/" + plural;
                if (allNamespaces) {
                    throw new IllegalArgumentException("--all-namespaces is not applicable for cluster-scoped resources");
                }
                if (name != null) {
                    return base + "/" + encodeSegment(name);
                }
                return base;
            }

            if (allNamespaces) {
                if (name != null) {
                    throw new IllegalArgumentException("Cannot target a named resource across all namespaces");
                }
                return prefix + "/" + plural;
            }

            String ns = namespace != null ? namespace : "default";
            String base = prefix + "/namespaces/" + encodeSegment(ns) + "/" + plural;
            if (name != null) {
                return base + "/" + encodeSegment(name);
            }
            return base;
        }

        boolean supportsScale() {
            return supportsScale;
        }

        String plural() {
            return plural;
        }
    }

    public record ExecResult(int exitCode, String stdout, String stderr) {
    }
}
