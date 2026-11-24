package com.example.chat.websocket;

import com.example.chat.dtos.ChatEvent;
import com.example.chat.dtos.ChatRequest;
import com.example.chat.dtos.SendMessageRequest;
import com.example.chat.models.Users;
import com.example.chat.services.MessageService;
import com.example.chat.services.UserService;
import com.example.chat.utils.CustomException;
import com.example.chat.utils.RequestValidator;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.socket.CloseStatus;
import org.springframework.web.reactive.socket.WebSocketHandler;
import org.springframework.web.reactive.socket.WebSocketMessage;
import org.springframework.web.reactive.socket.WebSocketSession;
import reactor.core.publisher.Mono;
import reactor.core.publisher.Sinks;
import tools.jackson.databind.ObjectMapper;

import java.security.Principal;
import java.util.Map;

@Slf4j
@Component
@RequiredArgsConstructor
public class ChatWebSocketHandler implements WebSocketHandler {
    private final ConnectionRegistry registry;
    private final MessageService messageService;
    private final UserService userService;
    private final RequestValidator validator;
    private final ObjectMapper objectMapper;

    @Override
    public Mono<Void> handle(WebSocketSession session) {
        return session.getHandshakeInfo().getPrincipal()
                .map(Principal::getName)
                .flatMap(userId -> userService.requireActiveUser(userId).thenReturn(userId))
                .flatMap(userId -> serve(session, userId))
                .onErrorResume(CustomException.class, error -> session.close(CloseStatus.POLICY_VIOLATION));
    }

    private Mono<Void> serve(WebSocketSession session, String userId) {
        Sinks.Many<ChatEvent> outbound = Sinks.many().unicast().onBackpressureBuffer();

        Mono<Void> inbound = session.receive()
                .map(WebSocketMessage::getPayloadAsText)
                .concatMap(payload -> Mono.defer(() -> process(userId, payload))
                        .onErrorResume(error -> reportError(outbound, error)))
                .then();

        Mono<Void> sending = session.send(outbound.asFlux()
                .map(event -> session.textMessage(toJson(event))));

        return Mono.defer(() -> connect(userId, outbound))
                .then(Mono.zip(inbound, sending).then())
                .doFinally(signal -> disconnect(userId, outbound));
    }

    private Mono<Void> connect(String userId, Sinks.Many<ChatEvent> outbound) {
        if (registry.register(userId, outbound)) {
            return userService.setStatus(userId, Users.UserStatus.online);
        }

        return Mono.empty();
    }

    private void disconnect(String userId, Sinks.Many<ChatEvent> outbound) {
        outbound.tryEmitComplete();

        if (registry.unregister(userId, outbound)) {
            userService.setStatus(userId, Users.UserStatus.offline)
                    .subscribe(null, error -> log.warn("Could not mark {} offline", userId, error));
        }
    }

    private Mono<Void> process(String userId, String payload) {
        ChatRequest request = parse(payload);
        String type = request.type() == null ? "" : request.type();

        return switch (type) {
            case "send" -> send(userId, request);
            case "typing" -> typing(userId, request);
            case "status" -> status(userId, request);
            default -> Mono.error(CustomException.badRequest("Unknown event type"));
        };
    }

    private Mono<Void> send(String userId, ChatRequest request) {
        SendMessageRequest body = new SendMessageRequest(request.receiverId(), request.content());

        return validator.validate(body)
                .flatMap(valid -> messageService.send(userId, valid))
                .doOnNext(message -> {
                    registry.publish(message.receiverId(), ChatEvent.receive(message));
                    registry.publish(userId, ChatEvent.sent(message));
                })
                .then();
    }

    private Mono<Void> typing(String userId, ChatRequest request) {
        if (request.receiverId() == null || request.receiverId().isBlank()) {
            return Mono.error(CustomException.badRequest("receiverId is required"));
        }

        registry.publish(request.receiverId(),
                ChatEvent.typing(userId, request.receiverId(), request.typing()));

        return Mono.empty();
    }

    private Mono<Void> status(String readerId, ChatRequest request) {
        if (request.messageId() != null && !request.messageId().isBlank()) {
            return messageService.markRead(readerId, request.messageId())
                    .doOnNext(message -> registry.publish(message.senderId(),
                            ChatEvent.status(readerId, message.senderId(), message)))
                    .then();
        }

        if (request.userId() != null && !request.userId().isBlank()) {
            String authorId = request.userId();

            return messageService.markConversationRead(readerId, authorId)
                    .filter(count -> count > 0)
                    .doOnNext(count -> registry.publish(authorId,
                            ChatEvent.status(readerId, authorId, Map.of("read", count))))
                    .then();
        }

        return Mono.error(CustomException.badRequest("messageId or userId is required"));
    }

    private Mono<Void> reportError(Sinks.Many<ChatEvent> outbound, Throwable error) {
        String message = "Something went wrong";

        if (error instanceof CustomException custom) {
            message = custom.getMessage();
        } else {
            log.error("Unexpected websocket error", error);
        }

        outbound.emitNext(ChatEvent.error(message), ConnectionRegistry.RETRY_ON_CONTENTION);
        return Mono.empty();
    }

    private ChatRequest parse(String payload) {
        try {
            return objectMapper.readValue(payload, ChatRequest.class);
        } catch (RuntimeException e) {
            throw CustomException.badRequest("Malformed event");
        }
    }

    private String toJson(ChatEvent event) {
        try {
            return objectMapper.writeValueAsString(event);
        } catch (RuntimeException e) {
            return "{\"type\":\"error\",\"data\":{\"message\":\"Could not serialize event\"}}";
        }
    }
}
