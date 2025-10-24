package com.itzroma.cayman.domain.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.OffsetDateTime;

@Getter
@Setter
@Entity
@NoArgsConstructor
@Table(name = "chat_messages")
public class ChatMessageEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(optional = false)
    @JoinColumn(name = "session_id")
    private ChatSessionEntity session;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ChatMessageSender sender;

    @Column(length = Integer.MAX_VALUE)
    private String content;

    @Column(length = Integer.MAX_VALUE)
    private String command;

    private Boolean requiresConfirmation;

    private Integer exitCode;

    @Column(length = Integer.MAX_VALUE)
    private String stdout;

    @Column(length = Integer.MAX_VALUE)
    private String stderr;

    @Column(nullable = false)
    private OffsetDateTime createdAt;

    @Column(nullable = false)
    private OffsetDateTime updatedAt;

    @PrePersist
    private void onCreate() {
        var now = OffsetDateTime.now();
        this.createdAt = now;
        this.updatedAt = now;
    }

    @PreUpdate
    private void onUpdate() {
        this.updatedAt = OffsetDateTime.now();
    }
}
