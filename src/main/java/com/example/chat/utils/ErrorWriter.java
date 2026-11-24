package com.example.chat.utils;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.MediaType;
import org.springframework.http.server.reactive.ServerHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ServerWebExchange;
import reactor.core.publisher.Mono;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class ErrorWriter {
    private final ObjectMapper objectMapper;

    public Mono<Void> write(ServerWebExchange exchange, int statusCode, String message) {
        ServerHttpResponse response = exchange.getResponse();

        if (response.isCommitted()) {
            return Mono.empty();
        }

        byte[] body = objectMapper.writeValueAsBytes(GlobalResponse.error(message));

        response.setStatusCode(HttpStatusCode.valueOf(statusCode));
        response.getHeaders().setContentType(MediaType.APPLICATION_JSON);

        return response.writeWith(Mono.just(response.bufferFactory().wrap(body)));
    }
}
