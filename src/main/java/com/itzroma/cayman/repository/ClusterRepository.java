package com.itzroma.cayman.repository;

import com.itzroma.cayman.domain.entity.ClusterEntity;
import com.itzroma.cayman.domain.entity.UserEntity;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;

@Repository
public interface ClusterRepository extends JpaRepository<ClusterEntity, Long> {
    List<ClusterEntity> getAllByUser(UserEntity user);

    Optional<ClusterEntity> findByIdAndUser(Long id, UserEntity user);
}
