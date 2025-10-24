package com.itzroma.cayman.repository;

import com.itzroma.cayman.domain.entity.ChatMessageEntity;
import com.itzroma.cayman.domain.entity.ChatSessionEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ChatMessageRepository extends JpaRepository<ChatMessageEntity, Long> {
    List<ChatMessageEntity> findAllBySessionOrderByCreatedAtAsc(ChatSessionEntity session);

    Optional<ChatMessageEntity> findByIdAndSession(Long id, ChatSessionEntity session);

    void deleteAllBySession(ChatSessionEntity session);
}
