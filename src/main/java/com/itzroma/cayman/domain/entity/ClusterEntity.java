package com.itzroma.cayman.domain.entity;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

@Setter
@Getter
@Entity
@NoArgsConstructor
@Table(name = "clusters")
public class ClusterEntity {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String name;

    @Column(length = Integer.MAX_VALUE)
    private String config;

    @ManyToOne
    @JoinColumn(name = "user_id")
    private UserEntity user;

    public ClusterEntity(String name, String config) {
        this.name = name;
        this.config = config;
    }
}
