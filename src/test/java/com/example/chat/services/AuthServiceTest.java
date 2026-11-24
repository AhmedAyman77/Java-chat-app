package com.example.chat.services;

import com.example.chat.dtos.LoginRequest;
import com.example.chat.dtos.RegisterRequest;
import com.example.chat.models.Users;
import com.example.chat.repositories.UserRepository;
import com.example.chat.security.JwtService;
import com.example.chat.utils.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.security.crypto.password.PasswordEncoder;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {
    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    @Mock
    private EmailService emailService;

    private final JwtService jwtService = new JwtService("unit-test-secret-unit-test-secret-1234", 3600);

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(userRepository, passwordEncoder, jwtService, emailService);
    }

    @Test
    void registerStoresUnverifiedUserAndSendsEmail() {
        when(userRepository.existsByEmail("alice@example.com")).thenReturn(Mono.just(false));
        when(userRepository.existsByUsername("alice")).thenReturn(Mono.just(false));
        when(passwordEncoder.encode("password123")).thenReturn("hashed");
        when(userRepository.save(any(Users.class))).thenAnswer(invocation -> {
            Users user = invocation.getArgument(0);
            user.setId("u1");
            return Mono.just(user);
        });
        when(emailService.sendVerificationEmail(eq("alice@example.com"), anyString())).thenReturn(Mono.empty());

        StepVerifier.create(authService.register(new RegisterRequest("alice", " Alice@Example.com ", "password123")))
                .assertNext(response -> {
                    assertThat(response.id()).isEqualTo("u1");
                    assertThat(response.email()).isEqualTo("alice@example.com");
                    assertThat(response.emailVerified()).isFalse();
                })
                .verifyComplete();

        verify(emailService).sendVerificationEmail(eq("alice@example.com"), anyString());
    }

    @Test
    void registerRejectsExistingEmail() {
        when(userRepository.existsByEmail("alice@example.com")).thenReturn(Mono.just(true));

        StepVerifier.create(authService.register(new RegisterRequest("alice", "alice@example.com", "password123")))
                .expectErrorSatisfies(error -> assertStatus(error, 409))
                .verify();

        verify(userRepository, never()).save(any(Users.class));
    }

    @Test
    void registerRejectsExistingUsername() {
        when(userRepository.existsByEmail("alice@example.com")).thenReturn(Mono.just(false));
        when(userRepository.existsByUsername("alice")).thenReturn(Mono.just(true));

        StepVerifier.create(authService.register(new RegisterRequest("alice", "alice@example.com", "password123")))
                .expectErrorSatisfies(error -> assertStatus(error, 409))
                .verify();
    }

    @Test
    void loginRejectsUnknownEmail() {
        when(userRepository.findByEmail("ghost@example.com")).thenReturn(Mono.empty());

        StepVerifier.create(authService.login(new LoginRequest("ghost@example.com", "password123")))
                .expectErrorSatisfies(error -> assertStatus(error, 401))
                .verify();
    }

    @Test
    void loginRejectsWrongPassword() {
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Mono.just(verifiedUser()));
        when(passwordEncoder.matches("wrong-password", "hashed")).thenReturn(false);

        StepVerifier.create(authService.login(new LoginRequest("alice@example.com", "wrong-password")))
                .expectErrorSatisfies(error -> assertStatus(error, 401))
                .verify();
    }

    @Test
    void loginRejectsUnverifiedEmail() {
        Users user = verifiedUser();
        user.setEmailVerified(false);

        when(userRepository.findByEmail("alice@example.com")).thenReturn(Mono.just(user));
        when(passwordEncoder.matches("password123", "hashed")).thenReturn(true);

        StepVerifier.create(authService.login(new LoginRequest("alice@example.com", "password123")))
                .expectErrorSatisfies(error -> assertStatus(error, 403))
                .verify();
    }

    @Test
    void loginReturnsTokenForVerifiedUser() {
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Mono.just(verifiedUser()));
        when(passwordEncoder.matches("password123", "hashed")).thenReturn(true);

        StepVerifier.create(authService.login(new LoginRequest("alice@example.com", "password123")))
                .assertNext(response -> {
                    assertThat(jwtService.parseUserId(response.token())).contains("u1");
                    assertThat(response.user().username()).isEqualTo("alice");
                })
                .verifyComplete();
    }

    @Test
    void verifyEmailActivatesAccount() {
        Users user = verifiedUser();
        user.setEmailVerified(false);
        user.setVerificationToken("token-1");
        user.setVerificationTokenExpiresAt(Instant.now().plus(1, ChronoUnit.HOURS));

        when(userRepository.findByVerificationToken("token-1")).thenReturn(Mono.just(user));
        when(userRepository.save(any(Users.class))).thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));

        StepVerifier.create(authService.verifyEmail("token-1"))
                .assertNext(response -> assertThat(response.emailVerified()).isTrue())
                .verifyComplete();

        assertThat(user.getVerificationToken()).isNull();
    }

    @Test
    void verifyEmailRejectsExpiredToken() {
        Users user = verifiedUser();
        user.setEmailVerified(false);
        user.setVerificationToken("token-1");
        user.setVerificationTokenExpiresAt(Instant.now().minus(1, ChronoUnit.HOURS));

        when(userRepository.findByVerificationToken("token-1")).thenReturn(Mono.just(user));

        StepVerifier.create(authService.verifyEmail("token-1"))
                .expectErrorSatisfies(error -> assertStatus(error, 400))
                .verify();
    }

    @Test
    void verifyEmailRejectsUnknownToken() {
        when(userRepository.findByVerificationToken("nope")).thenReturn(Mono.empty());

        StepVerifier.create(authService.verifyEmail("nope"))
                .expectErrorSatisfies(error -> assertStatus(error, 400))
                .verify();
    }

    @Test
    void verifyEmailRejectsBlankToken() {
        StepVerifier.create(authService.verifyEmail(" "))
                .expectErrorSatisfies(error -> assertStatus(error, 400))
                .verify();
    }

    @Test
    void resendIgnoresAlreadyVerifiedAccounts() {
        when(userRepository.findByEmail("alice@example.com")).thenReturn(Mono.just(verifiedUser()));

        StepVerifier.create(authService.resendVerification("alice@example.com"))
                .verifyComplete();

        verify(emailService, never()).sendVerificationEmail(anyString(), anyString());
    }

    private Users verifiedUser() {
        return Users.builder()
                .id("u1")
                .username("alice")
                .email("alice@example.com")
                .password("hashed")
                .emailVerified(true)
                .build();
    }

    private void assertStatus(Throwable error, int status) {
        assertThat(error).isInstanceOf(CustomException.class);
        assertThat(((CustomException) error).getStatusCode()).isEqualTo(status);
    }
}
