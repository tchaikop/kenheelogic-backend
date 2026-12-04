package com.tchaikop.sbb.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import com.tchaikop.sbb.entity.OAuth2AuthRequest;

public interface OAuth2AuthRequestRepository extends JpaRepository<OAuth2AuthRequest, String> {
}