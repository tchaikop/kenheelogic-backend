package com.tchaikop.sbb.repository;

import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;
import com.tchaikop.sbb.entity.SiteUser;

public interface SiteUserRepository extends JpaRepository<SiteUser, Long> {
    Optional<SiteUser> findByUsername(String username);
    Optional<SiteUser> findByEmail(String email);
    boolean existsByUsername(String username);
    boolean existsByEmail(String email);
}