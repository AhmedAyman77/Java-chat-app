package com.example.chat.utils;

import org.springframework.web.reactive.function.server.ServerRequest;
import reactor.core.publisher.Mono;

import java.security.Principal;

public final class CurrentUser {

    private CurrentUser() {
    }

    public static Mono<String> id(ServerRequest request) {
        return request.principal()
                .map(Principal::getName)
                .switchIfEmpty(Mono.error(CustomException.unauthorized("Authentication required")));
    }
}
