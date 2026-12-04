package com.tchaikop.sbb.config;

import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import com.tchaikop.sbb.entity.SiteUser;
import com.tchaikop.sbb.repository.SiteUserRepository;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class DataInitializer implements CommandLineRunner {

    private final SiteUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Override
    public void run(String... args) {
        if (!userRepository.existsByUsername("tchaikop")) {
            userRepository.save(SiteUser.builder()
                .username("tchaikop")
                .password(passwordEncoder.encode("12345"))
                .email("tchaikovsky9440@gmail.com")
                .nickname("차이콥(CTO)")
                .role("ADMIN")
                .provider("LOCAL")
                .build());
        }

        if (!userRepository.existsByUsername("kenhee")) {
            userRepository.save(SiteUser.builder()
                .username("kenhee")
                .password(passwordEncoder.encode("12345"))
                .email("0037rose7471@gmail.com")
                .nickname("김근희(대표)")
                .role("ADMIN")
                .provider("LOCAL")
                .build());
        }
    }
}