package com.itzroma.cayman.repository;

import com.itzroma.cayman.domain.entity.ChatSessionEntity;
import com.itzroma.cayman.domain.entity.ClusterEntity;
import com.itzroma.cayman.domain.entity.UserEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ChatSessionRepository extends JpaRepository<ChatSessionEntity, Long> {
    List<ChatSessionEntity> findAllByUserOrderByUpdatedAtDesc(UserEntity user);

    List<ChatSessionEntity> findAllByUserAndClusterOrderByUpdatedAtDesc(UserEntity user, ClusterEntity cluster);

    Optional<ChatSessionEntity> findByIdAndUser(Long id, UserEntity user);
}
