package com.example.chat.handlers;

import com.example.chat.dtos.PublicUserResponse;
import com.example.chat.dtos.UpdateUserRequest;
import com.example.chat.services.UserService;
import com.example.chat.utils.CurrentUser;
import com.example.chat.utils.RequestValidator;
import com.example.chat.utils.Responses;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.web.reactive.function.server.ServerRequest;
import org.springframework.web.reactive.function.server.ServerResponse;
import reactor.core.publisher.Mono;

@Component
@RequiredArgsConstructor
public class UserHandler {
    private static final String CURRENT_USER_ALIAS = "me";

    private final UserService userService;
    private final RequestValidator validator;

    public Mono<ServerResponse> me(ServerRequest request) {
        return CurrentUser.id(request)
                .flatMap(userService::getUser)
                .flatMap(Responses::ok);
    }

    public Mono<ServerResponse> getUser(ServerRequest request) {
        return CurrentUser.id(request)
                .flatMap(requesterId -> userService.getUser(resolve(request, requesterId))
                        .map(user -> requesterId.equals(user.id()) ? (Object) user : PublicUserResponse.from(user)))
                .flatMap(Responses::ok);
    }

    public Mono<ServerResponse> updateUser(ServerRequest request) {
        return validator.read(request, UpdateUserRequest.class)
                .flatMap(body -> CurrentUser.id(request)
                        .flatMap(requesterId -> userService.updateUser(
                                requesterId, resolve(request, requesterId), body)))
                .flatMap(Responses::ok);
    }

    public Mono<ServerResponse> search(ServerRequest request) {
        return CurrentUser.id(request)
                .flatMapMany(requesterId -> userService.search(requesterId, request.queryParam("search").orElse("")))
                .collectList()
                .flatMap(Responses::ok);
    }

    private String resolve(ServerRequest request, String requesterId) {
        String pathId = request.pathVariable("userId");
        return CURRENT_USER_ALIAS.equals(pathId) ? requesterId : pathId;
    }
}
