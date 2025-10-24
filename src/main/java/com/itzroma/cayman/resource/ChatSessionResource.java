package com.itzroma.cayman.resource;

import com.itzroma.cayman.domain.entity.UserEntity;
import com.itzroma.cayman.domain.request.AppendMessageRequest;
import com.itzroma.cayman.domain.request.CreateChatSessionRequest;
import com.itzroma.cayman.domain.request.ExecuteCommandRequest;
import com.itzroma.cayman.domain.request.UpdateChatSessionRequest;
import com.itzroma.cayman.domain.response.AppendMessageResponse;
import com.itzroma.cayman.domain.response.ChatMessageResponse;
import com.itzroma.cayman.domain.response.ChatSessionResponse;
import com.itzroma.cayman.service.ChatSessionService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Optional;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/chat/sessions")
public class ChatSessionResource {
    private final ChatSessionService chatSessionService;

    @GetMapping
    public ResponseEntity<List<ChatSessionResponse>> listSessions(
            @RequestParam(name = "clusterId", required = false) Long clusterId,
            Authentication authentication
    ) {
        var user = (UserEntity) authentication.getPrincipal();
        var sessions = chatSessionService.listSessions(user, Optional.ofNullable(clusterId));
        return ResponseEntity.ok(sessions);
    }

    @PostMapping
    public ResponseEntity<ChatSessionResponse> createSession(
            @Valid @RequestBody CreateChatSessionRequest request,
            Authentication authentication
    ) {
        var user = (UserEntity) authentication.getPrincipal();
        var session = chatSessionService.createSession(request, user);
        return ResponseEntity.ok(session);
    }

    @PatchMapping("/{sessionId}")
    public ResponseEntity<ChatSessionResponse> updateSession(
            @PathVariable Long sessionId,
            @RequestBody UpdateChatSessionRequest request,
            Authentication authentication
    ) {
        var user = (UserEntity) authentication.getPrincipal();
        var session = chatSessionService.updateSession(sessionId, user, request);
        return ResponseEntity.ok(session);
    }

    @GetMapping("/{sessionId}/messages")
    public ResponseEntity<List<ChatMessageResponse>> getMessages(
            @PathVariable Long sessionId,
            Authentication authentication
    ) {
        var user = (UserEntity) authentication.getPrincipal();
        var messages = chatSessionService.getMessages(sessionId, user);
        return ResponseEntity.ok(messages);
    }

    @PostMapping("/{sessionId}/messages")
    public ResponseEntity<AppendMessageResponse> appendMessage(
            @PathVariable Long sessionId,
            @Valid @RequestBody AppendMessageRequest request,
            Authentication authentication
    ) {
        var user = (UserEntity) authentication.getPrincipal();
        var response = chatSessionService.appendMessage(sessionId, user, request);
        return ResponseEntity.ok(response);
    }

    @PostMapping("/{sessionId}/command")
    public ResponseEntity<ChatMessageResponse> executeCommand(
            @PathVariable Long sessionId,
            @Valid @RequestBody ExecuteCommandRequest request,
            Authentication authentication
    ) {
        var user = (UserEntity) authentication.getPrincipal();
        var response = chatSessionService.executeCommand(sessionId, user, request);
        return ResponseEntity.ok(response);
    }

    @DeleteMapping("/{sessionId}")
    public ResponseEntity<Void> deleteSession(
            @PathVariable Long sessionId,
            Authentication authentication
    ) {
        var user = (UserEntity) authentication.getPrincipal();
        chatSessionService.deleteSession(sessionId, user);
        return ResponseEntity.noContent().build();
    }
}
