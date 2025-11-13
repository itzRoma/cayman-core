package com.itzroma.cayman.service;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.itzroma.cayman.domain.entity.*;
import com.itzroma.cayman.domain.request.*;
import com.itzroma.cayman.domain.response.AppendMessageResponse;
import com.itzroma.cayman.domain.response.ChatMessageResponse;
import com.itzroma.cayman.domain.response.ChatSessionResponse;
import com.itzroma.cayman.repository.ChatMessageRepository;
import com.itzroma.cayman.repository.ChatSessionRepository;
import com.itzroma.cayman.util.PromptTemplates;
import com.itzroma.cayman.util.Safety;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class ChatSessionService {
    private static final Logger log = LoggerFactory.getLogger(ChatSessionService.class);
    private static final DateTimeFormatter DEFAULT_NAME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");
    private static final int PROMPT_HISTORY_LIMIT = 20;
    private static final String DEFAULT_COMMAND = "kubectl get pods -n default";
    private static final String DEFAULT_DESCRIPTION = "list pods in default namespace";

    private final ChatSessionRepository chatSessionRepository;
    private final ChatMessageRepository chatMessageRepository;
    private final ClusterService clusterService;
    private final OllamaClient ollamaClient;
    private final KubernetesCommandExecutor commandExecutor;
    private final ObjectMapper objectMapper;

    @Transactional
    public ChatSessionResponse createSession(CreateChatSessionRequest request, UserEntity user) {
        ClusterEntity cluster = clusterService.getCluster(request.clusterId(), user);

        ChatSessionEntity session = new ChatSessionEntity();
        session.setUser(user);
        session.setCluster(cluster);
        session.setStatus(ChatSessionStatus.ACTIVE);
        session.setName(resolveSessionName(request.name(), cluster));

        ChatSessionEntity saved = chatSessionRepository.save(session);
        return toSessionResponse(saved);
    }

    @Transactional(readOnly = true)
    public List<ChatSessionResponse> listSessions(UserEntity user, Optional<Long> clusterId) {
        List<ChatSessionEntity> sessions = clusterId
                .map(id -> {
                    ClusterEntity cluster = clusterService.getCluster(id, user);
                    return chatSessionRepository.findAllByUserAndClusterOrderByUpdatedAtDesc(user, cluster);
                })
                .orElseGet(() -> chatSessionRepository.findAllByUserOrderByUpdatedAtDesc(user));
        return sessions.stream().map(this::toSessionResponse).toList();
    }

    @Transactional(readOnly = true)
    public List<ChatMessageResponse> getMessages(Long sessionId, UserEntity user) {
        ChatSessionEntity session = getSessionOrThrow(sessionId, user);
        return chatMessageRepository.findAllBySessionOrderByCreatedAtAsc(session)
                .stream()
                .map(this::toMessageResponse)
                .toList();
    }

    @Transactional
    public AppendMessageResponse appendMessage(Long sessionId, UserEntity user, AppendMessageRequest request) {
        ChatSessionEntity session = getSessionOrThrow(sessionId, user);
        ensureActive(session);

        String question = request.content().trim();

        ChatMessageEntity userMessage = new ChatMessageEntity();
        userMessage.setSession(session);
        userMessage.setSender(ChatMessageSender.USER);
        userMessage.setContent(question);
        chatMessageRepository.save(userMessage);

        List<ChatMessageEntity> history = chatMessageRepository.findAllBySessionOrderByCreatedAtAsc(session);
        String prompt = PromptTemplates.kubectlOnly(
                question,
                session.getCluster().getName(),
                buildConversationHistory(history)
        );
        String rawSuggestion = ollamaClient.generateKubectlCommand(prompt);
        KubectlSuggestion suggestion = parseSuggestion(rawSuggestion);
        String command = sanitizeCommand(suggestion.command());
        String description = sanitizeDescription(suggestion.description(), command);
        boolean requiresConfirmation = Safety.requiresConfirmation(command);

        ChatMessageEntity assistantMessage = new ChatMessageEntity();
        assistantMessage.setSession(session);
        assistantMessage.setSender(ChatMessageSender.ASSISTANT);
        assistantMessage.setContent(description);
        assistantMessage.setCommand(command);
        assistantMessage.setRequiresConfirmation(requiresConfirmation);
        chatMessageRepository.save(assistantMessage);

        touchSession(session);

        return new AppendMessageResponse(toMessageResponse(userMessage), toMessageResponse(assistantMessage));
    }

    @Transactional
    public ChatMessageResponse executeCommand(Long sessionId, UserEntity user, ExecuteCommandRequest request) {
        ChatSessionEntity session = getSessionOrThrow(sessionId, user);
        ChatMessageEntity message = chatMessageRepository.findByIdAndSession(request.messageId(), session)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Message not found"));

        if (message.getSender() != ChatMessageSender.ASSISTANT || message.getCommand() == null) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Selected message does not contain a command");
        }

        var result = commandExecutor.execute(session.getCluster(), message.getCommand());
        message.setExitCode(result.exitCode());
        message.setStdout(result.stdout());
        message.setStderr(result.stderr());
        chatMessageRepository.save(message);

        touchSession(session);

        return toMessageResponse(message);
    }

    @Transactional
    public ChatSessionResponse updateSession(Long sessionId, UserEntity user, UpdateChatSessionRequest request) {
        ChatSessionEntity session = getSessionOrThrow(sessionId, user);

        if (request.name() != null) {
            session.setName(resolveSessionName(request.name(), session.getCluster()));
        }
        if (request.status() != null) {
            session.setStatus(request.status());
        }

        ChatSessionEntity saved = chatSessionRepository.save(session);
        return toSessionResponse(saved);
    }

    @Transactional
    public void deleteSession(Long sessionId, UserEntity user) {
        ChatSessionEntity session = getSessionOrThrow(sessionId, user);
        chatMessageRepository.deleteAllBySession(session);
        chatSessionRepository.delete(session);
    }

    private ChatSessionEntity getSessionOrThrow(Long sessionId, UserEntity user) {
        return chatSessionRepository.findByIdAndUser(sessionId, user)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND, "Chat session not found"));
    }

    private void ensureActive(ChatSessionEntity session) {
        if (session.getStatus() == ChatSessionStatus.ARCHIVED) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Chat session is archived");
        }
    }

    private void touchSession(ChatSessionEntity session) {
        session.setUpdatedAt(OffsetDateTime.now());
        chatSessionRepository.save(session);
    }

    private ChatSessionResponse toSessionResponse(ChatSessionEntity session) {
        return new ChatSessionResponse(
                session.getId(),
                session.getName(),
                session.getCluster().getId(),
                session.getCluster().getName(),
                session.getStatus(),
                session.getCreatedAt(),
                session.getUpdatedAt()
        );
    }

    private ChatMessageResponse toMessageResponse(ChatMessageEntity message) {
        return new ChatMessageResponse(
                message.getId(),
                message.getSession().getId(),
                message.getSender(),
                message.getContent(),
                message.getCommand(),
                message.getRequiresConfirmation(),
                message.getExitCode(),
                message.getStdout(),
                message.getStderr(),
                message.getCreatedAt(),
                message.getUpdatedAt()
        );
    }

    private String resolveSessionName(String requestedName, ClusterEntity cluster) {
        if (requestedName != null && !requestedName.isBlank()) {
            return requestedName.trim();
        }
        return "%s - %s".formatted(cluster.getName(), OffsetDateTime.now().format(DEFAULT_NAME_FORMAT));
    }

    private String buildConversationHistory(List<ChatMessageEntity> messages) {
        if (messages.isEmpty()) {
            return "";
        }
        int startIndex = Math.max(0, messages.size() - PROMPT_HISTORY_LIMIT);
        return messages.subList(startIndex, messages.size()).stream()
                .map(this::formatHistoryLine)
                .collect(Collectors.joining("\n"));
    }

    private String formatHistoryLine(ChatMessageEntity message) {
        String role = message.getSender() == ChatMessageSender.USER ? "User" : "Assistant";
        String content = Optional.ofNullable(message.getContent()).map(String::trim).orElse("");
        if (message.getSender() == ChatMessageSender.ASSISTANT && message.getCommand() != null) {
            String trimmedCommand = message.getCommand().trim();
            if (!trimmedCommand.isEmpty()) {
                content = content.isEmpty()
                        ? "Command suggested: %s".formatted(trimmedCommand)
                        : "%s | Command: %s".formatted(content, trimmedCommand);
            }
        }
        if (content.isEmpty()) {
            content = "(no content)";
        }
        return "%s: %s".formatted(role, content);
    }

    private KubectlSuggestion parseSuggestion(String raw) {
        if (raw == null || raw.isBlank()) {
            return new KubectlSuggestion("", DEFAULT_COMMAND);
        }
        try {
            JsonNode node = objectMapper.readTree(raw);
            String description = Optional.ofNullable(node.get("description")).map(JsonNode::asText).orElse("");
            String command = Optional.ofNullable(node.get("command")).map(JsonNode::asText).orElse("");
            return new KubectlSuggestion(description, command);
        } catch (Exception ex) {
            log.warn("Failed to parse Ollama response as JSON, falling back to heuristic parsing: {}", ex.getMessage());
            String trimmed = raw.trim();
            int newlineIdx = trimmed.indexOf('\n');
            if (newlineIdx > -1) {
                String desc = trimmed.substring(0, newlineIdx).trim();
                String cmd = trimmed.substring(newlineIdx + 1).trim();
                return new KubectlSuggestion(desc, cmd);
            }
            return new KubectlSuggestion("", trimmed);
        }
    }

    private String sanitizeCommand(String rawCommand) {
        if (rawCommand == null) {
            return DEFAULT_COMMAND;
        }
        String cleaned = rawCommand
                .replaceAll("^[\\s`]*", "")
                .replaceAll("[\\s`]*$", "");
        if (!cleaned.toLowerCase().startsWith("kubectl")) {
            return DEFAULT_COMMAND;
        }
        return cleaned;
    }

    private String sanitizeDescription(String description, String command) {
        if (description != null && !description.isBlank()) {
            return description.trim();
        }
        return command.equals(DEFAULT_COMMAND) ? DEFAULT_DESCRIPTION : "suggested kubectl command";
    }

    private record KubectlSuggestion(String description, String command) {
    }
}
