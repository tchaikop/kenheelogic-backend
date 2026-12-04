package com.tchaikop.sbb.controller;

import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.web.bind.annotation.*;
import com.tchaikop.sbb.entity.SiteUser;
import com.tchaikop.sbb.repository.SiteUserRepository;
import com.tchaikop.sbb.service.EmailService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpSession;
import lombok.RequiredArgsConstructor;

@RestController
@RequestMapping("/api/auth")
@RequiredArgsConstructor
public class AuthController {

    private final SiteUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuthenticationManager authenticationManager;
    private final EmailService emailService;

    // 1. 이메일 인증코드 발송 (회원가입 또는 비밀번호 재설정)
    @PostMapping("/send-code")
    public ResponseEntity<?> sendCode(@RequestBody Map<String, String> req) {
        String email = req.get("email");
        String type = req.getOrDefault("type", "SIGNUP"); // SIGNUP 또는 RESET

        if (email == null || email.isBlank()) {
            return ResponseEntity.badRequest().body(Map.of("message", "이메일을 입력해 주세요."));
        }
        if ("SIGNUP".equals(type) && userRepository.existsByEmail(email.trim())) {
            return ResponseEntity.badRequest().body(Map.of("message", "이미 가입된 이메일입니다."));
        }
        if ("RESET".equals(type) && !userRepository.existsByEmail(email.trim())) {
            return ResponseEntity.badRequest().body(Map.of("message", "해당 이메일로 가입된 계정이 없습니다."));
        }

        String purpose = "RESET".equals(type) ? "비밀번호 재설정" : "회원가입 이메일 인증";
        emailService.sendVerificationCode(email, purpose);
        return ResponseEntity.ok(Map.of("message", "인증번호가 이메일로 발송되었습니다."));
    }

    // 2. 회원가입
    @PostMapping("/signup")
    public ResponseEntity<?> signup(@RequestBody Map<String, String> req) {
        String username = req.getOrDefault("username", "").trim();
        String password = req.getOrDefault("password", "").trim();
        String email = req.getOrDefault("email", "").trim();
        String nickname = req.getOrDefault("nickname", "").trim();
        String code = req.getOrDefault("code", "").trim();

        if (username.isEmpty() || password.isEmpty() || email.isEmpty() || nickname.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("message", "모든 항목을 입력해 주세요."));
        }
        // SNS 계정 접두사 충돌 방지
        if (username.startsWith("kakao_") || username.startsWith("naver_") || username.startsWith("google_")) {
            return ResponseEntity.badRequest().body(Map.of("message", "사용할 수 없는 아이디 접두사입니다."));
        }
        if (userRepository.existsByUsername(username)) {
            return ResponseEntity.badRequest().body(Map.of("message", "이미 사용 중인 아이디입니다."));
        }
        if (userRepository.existsByEmail(email)) {
            return ResponseEntity.badRequest().body(Map.of("message", "이미 가입된 이메일입니다."));
        }
        if (!emailService.verifyCode(email, code)) {
            return ResponseEntity.badRequest().body(Map.of("message", "이메일 인증번호가 일치하지 않거나 만료되었습니다."));
        }

        String role = ("tchaikop".equalsIgnoreCase(username) || "kenhee".equalsIgnoreCase(username)) ? "ADMIN" : "USER";

        SiteUser user = SiteUser.builder()
            .username(username)
            .password(passwordEncoder.encode(password))
            .email(email)
            .nickname(nickname)
            .role(role)
            .provider("LOCAL")
            .build();

        userRepository.save(user);
        return ResponseEntity.ok(Map.of("message", "회원가입이 완료되었습니다."));
    }

    // 3. 로그인 (세션 생성)
    @PostMapping("/login")
    public ResponseEntity<?> login(@RequestBody Map<String, String> req, HttpServletRequest request) {
        String username = req.getOrDefault("username", "").trim();
        String password = req.getOrDefault("password", "").trim();

        try {
            Authentication authentication = authenticationManager.authenticate(
                new UsernamePasswordAuthenticationToken(username, password)
            );
            SecurityContext context = SecurityContextHolder.createEmptyContext();
            context.setAuthentication(authentication);
            SecurityContextHolder.setContext(context);

            HttpSession session = request.getSession(true);
            session.setAttribute(HttpSessionSecurityContextRepository.SPRING_SECURITY_CONTEXT_KEY, context);

            SiteUser user = userRepository.findByUsername(username).orElseThrow();
            return ResponseEntity.ok(Map.of(
                "message", "로그인 성공",
                "username", user.getUsername(),
                "nickname", user.getNickname(),
                "role", user.getRole()
            ));
        } catch (Exception e) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED)
                .body(Map.of("message", "아이디 또는 비밀번호가 올바르지 않습니다."));
        }
    }

    // 4. 현재 로그인 상태 확인
    @GetMapping("/me")
    public ResponseEntity<?> me(Authentication authentication) {
        if (authentication == null || !authentication.isAuthenticated()
                || "anonymousUser".equals(authentication.getPrincipal())) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("authenticated", false));
        }
        SiteUser user = userRepository.findByUsername(authentication.getName()).orElse(null);
        if (user == null) {
            return ResponseEntity.status(HttpStatus.UNAUTHORIZED).body(Map.of("authenticated", false));
        }
        return ResponseEntity.ok(Map.of(
            "authenticated", true,
            "id", user.getId(),
            "username", user.getUsername(),
            "nickname", user.getNickname(),
            "email", user.getEmail(),
            "role", user.getRole()
        ));
    }

    // 5. 로그아웃
    @PostMapping("/logout")
    public ResponseEntity<?> logout(HttpServletRequest request) {
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        SecurityContextHolder.clearContext();
        return ResponseEntity.ok(Map.of("message", "로그아웃 되었습니다."));
    }

    // 6. 비밀번호 재설정
    @PostMapping("/reset-password")
    public ResponseEntity<?> resetPassword(@RequestBody Map<String, String> req) {
        String email = req.getOrDefault("email", "").trim();
        String code = req.getOrDefault("code", "").trim();
        String newPassword = req.getOrDefault("newPassword", "").trim();

        if (email.isEmpty() || code.isEmpty() || newPassword.isEmpty()) {
            return ResponseEntity.badRequest().body(Map.of("message", "모든 항목을 입력해 주세요."));
        }
        if (!emailService.verifyCode(email, code)) {
            return ResponseEntity.badRequest().body(Map.of("message", "인증번호가 일치하지 않거나 만료되었습니다."));
        }

        SiteUser user = userRepository.findByEmail(email)
            .orElseThrow(() -> new IllegalArgumentException("가입된 이메일이 아닙니다."));
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);

        return ResponseEntity.ok(Map.of("message", "비밀번호가 성공적으로 변경되었습니다."));
    }
}