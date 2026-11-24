package com.example.chat.utils;

import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

public final class Responses {

    private Responses() {
    }

    public static Mono<ServerResponse> ok(Object data) {
        return ServerResponse.ok().bodyValue(GlobalResponse.success(data));
    }

    public static Mono<ServerResponse> created(Object data) {
        return ServerResponse.status(HttpStatus.CREATED).bodyValue(GlobalResponse.success(data));
    }
}
