package com.example.chat.services;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

@Slf4j
@Service
public class EmailService {
    private final ObjectProvider<JavaMailSender> mailSender;
    private final String host;
    private final String from;
    private final String verificationUrl;

    public EmailService(
            ObjectProvider<JavaMailSender> mailSender,
            @Value("${spring.mail.host:}") String host,
            @Value("${spring.mail.username:}") String from,
            @Value("${app.verification-url:http://localhost:8080/users/verify}") String verificationUrl) {
        this.mailSender = mailSender;
        this.host = host;
        this.from = from;
        this.verificationUrl = verificationUrl;
    }

    public Mono<Void> sendVerificationEmail(String email, String token) {
        String link = verificationUrl + "?token=" + token;
        JavaMailSender sender = mailSender.getIfAvailable();

        if (sender == null || host.isBlank() || from.isBlank()) {
            log.warn("Mail is not configured. Verification link for {}: {}", email, link);
            return Mono.empty();
        }

        return Mono.fromRunnable(() -> {
                    SimpleMailMessage message = new SimpleMailMessage();
                    message.setFrom(from);
                    message.setTo(email);
                    message.setSubject("Verify your chat account");
                    message.setText("Welcome!\n\nConfirm your email address by opening this link:\n"
                            + link + "\n\nThe link expires in 24 hours.");
                    sender.send(message);
                })
                .subscribeOn(Schedulers.boundedElastic())
                .then()
                .onErrorResume(error -> {
                    log.error("Could not send verification email to {}", email, error);
                    return Mono.empty();
                });
    }
}
