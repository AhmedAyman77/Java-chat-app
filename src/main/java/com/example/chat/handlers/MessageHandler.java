package com.example.chat.handlers;

import com.example.chat.dtos.SendMessageRequest;
import com.example.chat.services.MessageService;
import com.example.chat.utils.CurrentUser;
import com.example.chat.utils.QueryParams;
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
public class MessageHandler {
    private static final int DEFAULT_PAGE_SIZE = 50;
    private static final int MAX_PAGE_SIZE = 100;

    private final MessageService messageService;
    private final RequestValidator validator;

    public Mono<ServerResponse> getHistory(ServerRequest request) {
        return CurrentUser.id(request)
                .flatMap(userId -> messageService.getHistory(
                        userId,
                        request.pathVariable("userId"),
                        QueryParams.integer(request, "page", 0, 0, 100_000),
                        QueryParams.integer(request, "size", DEFAULT_PAGE_SIZE, 1, MAX_PAGE_SIZE)))
                .flatMap(Responses::ok);
    }

    public Mono<ServerResponse> sendMessage(ServerRequest request) {
        return validator.read(request, SendMessageRequest.class)
                .flatMap(body -> CurrentUser.id(request)
                        .flatMap(userId -> messageService.send(userId, body)))
                .flatMap(Responses::created);
    }

    public Mono<ServerResponse> markRead(ServerRequest request) {
        return CurrentUser.id(request)
                .flatMap(userId -> messageService.markConversationRead(userId, request.pathVariable("userId")))
                .flatMap(count -> Responses.ok(Map.of("read", count)));
    }
}
