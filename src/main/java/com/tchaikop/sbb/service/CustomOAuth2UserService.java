package com.tchaikop.sbb.service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.client.userinfo.DefaultOAuth2UserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserRequest;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.user.DefaultOAuth2User;
import org.springframework.security.oauth2.core.user.OAuth2User;
import org.springframework.stereotype.Service;
import com.tchaikop.sbb.entity.SiteUser;
import com.tchaikop.sbb.repository.SiteUserRepository;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class CustomOAuth2UserService extends DefaultOAuth2UserService {

    private final SiteUserRepository userRepository;
    private final PasswordEncoder passwordEncoder = new BCryptPasswordEncoder();

    @Override
    @SuppressWarnings("unchecked")
    public OAuth2User loadUser(OAuth2UserRequest userRequest) throws OAuth2AuthenticationException {
        OAuth2User oAuth2User = super.loadUser(userRequest);
        String provider = userRequest.getClientRegistration().getRegistrationId().toLowerCase();
        Map<String, Object> attributes = oAuth2User.getAttributes();

        String providerId = "";
        String email = "";
        String nickname = "";

        if ("kakao".equals(provider)) {
            providerId = String.valueOf(attributes.get("id"));
            var kakaoAccount = (Map<String, Object>) attributes.get("kakao_account");
            if (kakaoAccount != null) {
                email = (String) kakaoAccount.getOrDefault("email", "");
                var profile = (Map<String, Object>) kakaoAccount.get("profile");
                if (profile != null) {
                    nickname = (String) profile.getOrDefault("nickname", "카카오회원");
                }
            }
        } else if ("naver".equals(provider)) {
            var response = (Map<String, Object>) attributes.get("response");
            if (response != null) {
                providerId = String.valueOf(response.get("id"));
                email = (String) response.getOrDefault("email", "");
                nickname = (String) response.getOrDefault("name", "네이버회원");
            }
        } else if ("google".equals(provider)) {
            providerId = String.valueOf(attributes.get("sub"));
            email = (String) attributes.getOrDefault("email", "");
            nickname = (String) attributes.getOrDefault("name", "구글회원");
        }

        String username = provider + "_" + providerId;
        if (email == null || email.isBlank()) {
            email = username + "@social.kenheelogic.com";
        }
        if (nickname == null || nickname.isBlank()) {
            nickname = provider.toUpperCase() + "_사용자";
        }

        final String finalEmail = email.trim();
        final String finalNickname = nickname.trim();
        final String assignedRole = ("tchaikovsky9440@gmail.com".equalsIgnoreCase(finalEmail)
                || "0037rose7471@gmail.com".equalsIgnoreCase(finalEmail)) ? "ADMIN" : "USER";

        SiteUser siteUser = userRepository.findByUsername(username)
            .or(() -> userRepository.findByEmail(finalEmail))
            .orElseGet(() -> userRepository.save(SiteUser.builder()
                .username(username)
                .password(passwordEncoder.encode(UUID.randomUUID().toString()))
                .email(finalEmail)
                .nickname(finalNickname)
                .role(assignedRole)
                .provider(provider.toUpperCase())
                .build()));

        if ("ADMIN".equals(assignedRole) && !"ADMIN".equals(siteUser.getRole())) {
            siteUser.setRole("ADMIN");
            siteUser = userRepository.save(siteUser);
        }

        Map<String, Object> customAttributes = Map.of(
            "username", siteUser.getUsername(),
            "nickname", siteUser.getNickname(),
            "role", siteUser.getRole()
        );

        return new DefaultOAuth2User(
            List.of(new SimpleGrantedAuthority("ROLE_" + siteUser.getRole())),
            customAttributes,
            "username"
        );
    }
}