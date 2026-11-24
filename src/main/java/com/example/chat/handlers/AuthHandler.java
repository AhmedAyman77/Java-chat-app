package com.example.chat.handlers;

import com.example.chat.dtos.LoginRequest;
import com.example.chat.dtos.RegisterRequest;
import com.example.chat.dtos.ResendVerificationRequest;
import com.example.chat.services.AuthService;
import com.example.chat.utils.RequestValidator;
import com.example.chat.utils.Responses;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

import java.util.Map;

@Component
@RequiredArgsConstructor
public class AuthHandler {
    private final AuthService authService;
    private final RequestValidator validator;

    public Mono<ServerResponse> register(ServerRequest request) {
        return validator.read(request, RegisterRequest.class)
                .flatMap(authService::register)
                .flatMap(Responses::created);
    }

    public Mono<ServerResponse> login(ServerRequest request) {
        return validator.read(request, LoginRequest.class)
                .flatMap(authService::login)
                .flatMap(Responses::ok);
    }

    public Mono<ServerResponse> verify(ServerRequest request) {
        return Mono.defer(() -> authService.verifyEmail(request.queryParam("token").orElse(null)))
                .flatMap(Responses::ok);
    }

    public Mono<ServerResponse> resendVerification(ServerRequest request) {
        return validator.read(request, ResendVerificationRequest.class)
                .flatMap(body -> authService.resendVerification(body.email()))
                .then(Responses.ok(Map.of("message",
                        "If the account exists and is not verified, a new verification email was sent")));
    }
}
