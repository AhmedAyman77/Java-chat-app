package com.example.chat.services;

import com.example.chat.dtos.LoginRequest;
import com.example.chat.dtos.LoginResponse;
import com.example.chat.dtos.RegisterRequest;
import com.example.chat.dtos.UserResponse;
import com.example.chat.models.Users;
import com.example.chat.repositories.UserRepository;
import com.example.chat.security.JwtService;
import com.example.chat.utils.CustomException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;
import reactor.core.scheduler.Schedulers;

import java.time.Duration;
import java.time.Instant;
import java.util.Locale;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class AuthService {
    private static final Duration VERIFICATION_TTL = Duration.ofHours(24);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;
    private final EmailService emailService;

    public Mono<UserResponse> register(RegisterRequest request) {
        String email = normalizeEmail(request.email());
        String username = request.username().trim();

        return ensureUnique(email, username)
                .then(Mono.defer(() -> hash(request.password())))
                .map(hash -> newUser(username, email, hash))
                .flatMap(userRepository::save)
                .onErrorMap(DuplicateKeyException.class,
                        error -> CustomException.conflict("Username or email already exists"))
                .flatMap(saved -> emailService
                        .sendVerificationEmail(saved.getEmail(), saved.getVerificationToken())
                        .thenReturn(UserResponse.from(saved)));
    }

    public Mono<LoginResponse> login(LoginRequest request) {
        return userRepository.findByEmail(normalizeEmail(request.email()))
                .switchIfEmpty(Mono.error(CustomException.badCredentials()))
                .flatMap(user -> matches(request.password(), user.getPassword())
                        .filter(Boolean::booleanValue)
                        .switchIfEmpty(Mono.error(CustomException.badCredentials()))
                        .thenReturn(user))
                .flatMap(user -> {
                    if (!user.isEmailVerified()) {
                        return Mono.error(CustomException.forbidden("Please verify your email first"));
                    }

                    return Mono.just(new LoginResponse(
                            jwtService.generateToken(user.getId()),
                            UserResponse.from(user)));
                });
    }

    public Mono<UserResponse> verifyEmail(String token) {
        if (token == null || token.isBlank()) {
            return Mono.error(CustomException.badRequest("Verification token is required"));
        }

        return userRepository.findByVerificationToken(token)
                .switchIfEmpty(Mono.error(CustomException.badRequest("Invalid verification token")))
                .flatMap(user -> {
                    Instant expiresAt = user.getVerificationTokenExpiresAt();

                    if (expiresAt == null || expiresAt.isBefore(Instant.now())) {
                        return Mono.error(CustomException.badRequest("Verification token has expired"));
                    }

                    user.setEmailVerified(true);
                    user.setVerificationToken(null);
                    user.setVerificationTokenExpiresAt(null);

                    return userRepository.save(user).map(UserResponse::from);
                });
    }

    public Mono<Void> resendVerification(String email) {
        return userRepository.findByEmail(normalizeEmail(email))
                .filter(user -> !user.isEmailVerified())
                .flatMap(user -> {
                    user.setVerificationToken(UUID.randomUUID().toString());
                    user.setVerificationTokenExpiresAt(Instant.now().plus(VERIFICATION_TTL));
                    return userRepository.save(user);
                })
                .flatMap(saved -> emailService
                        .sendVerificationEmail(saved.getEmail(), saved.getVerificationToken()));
    }

    private Mono<Void> ensureUnique(String email, String username) {
        return userRepository.existsByEmail(email)
                .filter(Boolean::booleanValue)
                .flatMap(exists -> Mono.<Void>error(CustomException.conflict("Email already exists")))
                .then(Mono.defer(() -> userRepository.existsByUsername(username)
                        .filter(Boolean::booleanValue)
                        .flatMap(exists -> Mono.<Void>error(CustomException.conflict("Username already exists")))));
    }

    private Users newUser(String username, String email, String passwordHash) {
        return Users.builder()
                .username(username)
                .email(email)
                .password(passwordHash)
                .status(Users.UserStatus.offline)
                .emailVerified(false)
                .verificationToken(UUID.randomUUID().toString())
                .verificationTokenExpiresAt(Instant.now().plus(VERIFICATION_TTL))
                .build();
    }

    private Mono<String> hash(String rawPassword) {
        return Mono.fromCallable(() -> passwordEncoder.encode(rawPassword))
                .subscribeOn(Schedulers.boundedElastic());
    }

    private Mono<Boolean> matches(String rawPassword, String hash) {
        return Mono.fromCallable(() -> passwordEncoder.matches(rawPassword, hash))
                .subscribeOn(Schedulers.boundedElastic());
    }

    private String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }
}
