package com.tchaikop.sbb.config;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.ObjectInputStream;
import java.io.ObjectOutputStream;
import java.util.Base64;
import org.springframework.security.oauth2.client.web.AuthorizationRequestRepository;
import org.springframework.security.oauth2.core.endpoint.OAuth2AuthorizationRequest;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import com.tchaikop.sbb.entity.OAuth2AuthRequest;
import com.tchaikop.sbb.repository.OAuth2AuthRequestRepository;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;

@Component
@RequiredArgsConstructor
public class HttpCookieOAuth2AuthorizationRequestRepository
        implements AuthorizationRequestRepository<OAuth2AuthorizationRequest> {

    private final OAuth2AuthRequestRepository repository;

    @Override
    public OAuth2AuthorizationRequest loadAuthorizationRequest(HttpServletRequest request) {
        String state = request.getParameter("state");
        if (state == null || state.isBlank()) {
            return null;
        }
        return repository.findById(state)
                .map(entity -> deserialize(entity.getSerializedRequest()))
                .orElse(null);
    }

    @Override
    @Transactional
    public void saveAuthorizationRequest(OAuth2AuthorizationRequest authorizationRequest,
            HttpServletRequest request, HttpServletResponse response) {
        if (authorizationRequest == null) {
            String state = request.getParameter("state");
            if (state != null && !state.isBlank()) {
                repository.deleteById(state);
            }
            return;
        }
        String state = authorizationRequest.getState();
        String serialized = serialize(authorizationRequest);
        repository.save(OAuth2AuthRequest.builder()
                .state(state)
                .serializedRequest(serialized)
                .build());
    }

    @Override
    @Transactional
    public OAuth2AuthorizationRequest removeAuthorizationRequest(HttpServletRequest request,
            HttpServletResponse response) {
        String state = request.getParameter("state");
        if (state == null || state.isBlank()) {
            return null;
        }
        OAuth2AuthorizationRequest authRequest = repository.findById(state)
                .map(entity -> deserialize(entity.getSerializedRequest()))
                .orElse(null);
        if (authRequest != null) {
            repository.deleteById(state);
        }
        return authRequest;
    }

    private String serialize(OAuth2AuthorizationRequest obj) {
        try (ByteArrayOutputStream baos = new ByteArrayOutputStream();
             ObjectOutputStream oos = new ObjectOutputStream(baos)) {
            oos.writeObject(obj);
            return Base64.getEncoder().encodeToString(baos.toByteArray());
        } catch (Exception e) {
            throw new IllegalStateException("Failed to serialize OAuth2AuthorizationRequest", e);
        }
    }

    private OAuth2AuthorizationRequest deserialize(String str) {
        try {
            byte[] bytes = Base64.getDecoder().decode(str);
            try (ByteArrayInputStream bais = new ByteArrayInputStream(bytes);
                 ObjectInputStream ois = new ObjectInputStream(bais)) {
                return (OAuth2AuthorizationRequest) ois.readObject();
            }
        } catch (Exception e) {
            return null;
        }
    }
}