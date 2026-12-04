package com.tchaikop.sbb.entity;

import java.time.LocalDateTime;
import jakarta.persistence.*;
import lombok.*;

@Entity
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@Table(name = "oauth2_auth_request")
public class OAuth2AuthRequest {

    @Id
    @Column(length = 255)
    private String state;

    @Lob
    @Column(columnDefinition = "TEXT", nullable = false)
    private String serializedRequest;

    private LocalDateTime createdAt;

    @PrePersist
    public void prePersist() {
        this.createdAt = LocalDateTime.now();
    }
}