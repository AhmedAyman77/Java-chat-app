package com.example.chat.services;

import com.example.chat.dtos.PublicUserResponse;
import com.example.chat.dtos.UpdateUserRequest;
import com.example.chat.dtos.UserResponse;
import com.example.chat.models.Users;
import com.example.chat.repositories.UserRepository;
import com.example.chat.utils.CustomException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

@Service
@RequiredArgsConstructor
public class UserService {
    private static final int SEARCH_LIMIT = 20;

    private final UserRepository userRepository;

    public Mono<Users> requireActiveUser(String userId) {
        return userRepository.findById(userId)
                .switchIfEmpty(Mono.error(CustomException.resourceNotFound("User not found")))
                .flatMap(user -> {
                    if (!user.isEmailVerified()) {
                        return Mono.error(CustomException.forbidden("Please verify your email first"));
                    }

                    return Mono.just(user);
                });
    }

    public Mono<UserResponse> getUser(String userId) {
        return userRepository.findById(userId)
                .switchIfEmpty(Mono.error(CustomException.resourceNotFound("User not found")))
                .map(UserResponse::from);
    }

    public Mono<UserResponse> updateUser(String requesterId, String userId, UpdateUserRequest request) {
        if (!requesterId.equals(userId)) {
            return Mono.error(CustomException.forbidden("You can only update your own profile"));
        }

        return userRepository.findById(userId)
                .switchIfEmpty(Mono.error(CustomException.resourceNotFound("User not found")))
                .flatMap(user -> changeUsername(user, request.username())
                        .then(Mono.fromSupplier(() -> applyProfilePicture(user, request.profilePicture()))))
                .flatMap(userRepository::save)
                .onErrorMap(DuplicateKeyException.class,
                        error -> CustomException.conflict("Username already exists"))
                .map(UserResponse::from);
    }

    public Flux<PublicUserResponse> search(String requesterId, String term) {
        if (term == null || term.isBlank()) {
            return Flux.empty();
        }

        return userRepository
                .findByUsernameContainingIgnoreCaseAndEmailVerifiedTrue(term.trim(), PageRequest.of(0, SEARCH_LIMIT))
                .filter(user -> !user.getId().equals(requesterId))
                .map(PublicUserResponse::from);
    }

    public Mono<Void> setStatus(String userId, Users.UserStatus status) {
        return userRepository.findById(userId)
                .flatMap(user -> {
                    user.setStatus(status);
                    return userRepository.save(user);
                })
                .then();
    }

    private Mono<Void> changeUsername(Users user, String requested) {
        if (requested == null || requested.trim().equals(user.getUsername())) {
            return Mono.empty();
        }

        String username = requested.trim();

        return userRepository.existsByUsername(username)
                .filter(Boolean::booleanValue)
                .flatMap(exists -> Mono.<Void>error(CustomException.conflict("Username already exists")))
                .then(Mono.fromRunnable(() -> user.setUsername(username)));
    }

    private Users applyProfilePicture(Users user, String profilePicture) {
        if (profilePicture != null) {
            user.setProfilePicture(profilePicture.isBlank() ? null : profilePicture.trim());
        }

        return user;
    }
}
