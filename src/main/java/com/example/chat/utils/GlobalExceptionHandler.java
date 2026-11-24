package com.example.chat.utils;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Component;
import org.springframework.web.server.ResponseStatusException;
import org.springframework.web.server.ServerWebExchange;
import org.springframework.web.server.ServerWebInputException;
import org.springframework.web.server.WebExceptionHandler;
import reactor.core.publisher.Mono;

@Slf4j
@Component
@Order(-2)
@RequiredArgsConstructor
public class GlobalExceptionHandler implements WebExceptionHandler {
    private final ErrorWriter errorWriter;

    @Override
    public Mono<Void> handle(ServerWebExchange exchange, Throwable ex) {
        if (exchange.getResponse().isCommitted()) {
            return Mono.error(ex);
        }

        if (ex instanceof CustomException custom) {
            return errorWriter.write(exchange, custom.getStatusCode(), custom.getMessage());
        }

        if (ex instanceof DuplicateKeyException) {
            return errorWriter.write(exchange, 409, "Resource already exists");
        }

        if (ex instanceof ServerWebInputException) {
            return errorWriter.write(exchange, 400, "Malformed request body");
        }

        if (ex instanceof ResponseStatusException status) {
            String reason = status.getReason() != null ? status.getReason() : "Request failed";
            return errorWriter.write(exchange, status.getStatusCode().value(), reason);
        }

        log.error("Unhandled error on {} {}", exchange.getRequest().getMethod(),
                exchange.getRequest().getPath().value(), ex);

        return errorWriter.write(exchange, 500, "Internal Server Error");
    }
}
