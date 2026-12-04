package com.tchaikop.sbb.service;

import java.util.Map;
import java.util.Random;
import java.util.concurrent.ConcurrentHashMap;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import lombok.RequiredArgsConstructor;

@Service
@RequiredArgsConstructor
public class EmailService {

    private final JavaMailSender mailSender;
    private final Map<String, CodeEntry> codeStore = new ConcurrentHashMap<>();

    private record CodeEntry(String code, long expiresAt) {}

    public void sendVerificationCode(String toEmail, String purpose) {
        String code = String.format("%06d", new Random().nextInt(1000000));
        long expiresAt = System.currentTimeMillis() + (5 * 60 * 1000L); // 5분 유효
        codeStore.put(toEmail.trim().toLowerCase(), new CodeEntry(code, expiresAt));

        SimpleMailMessage message = new SimpleMailMessage();
        message.setTo(toEmail.trim());
        message.setSubject("[캔히로직 KenheeLogic] " + purpose + " 인증번호 안내");
        message.setText(
            "안녕하세요, 캔히로직(KenheeLogic)입니다.\n\n" +
            purpose + "을(를) 위한 6자리 인증번호는 아래와 같습니다.\n\n" +
            "인증번호: " + code + "\n\n" +
            "본 인증번호는 5분간 유효합니다."
        );
        mailSender.send(message);
    }

    public boolean verifyCode(String email, String inputCode) {
        if (email == null || inputCode == null) return false;
        String key = email.trim().toLowerCase();
        CodeEntry entry = codeStore.get(key);
        if (entry == null) return false;
        if (System.currentTimeMillis() > entry.expiresAt()) {
            codeStore.remove(key);
            return false;
        }
        boolean matched = entry.code().equals(inputCode.trim());
        if (matched) {
            codeStore.remove(key);
        }
        return matched;
    }
}