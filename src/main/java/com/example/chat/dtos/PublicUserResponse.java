package com.example.chat.dtos;

import com.example.chat.models.Users;

public record PublicUserResponse(
        String id,
        String username,
        String profilePicture,
        Users.UserStatus status
) {
    public static PublicUserResponse from(Users user) {
        return new PublicUserResponse(
                user.getId(),
                user.getUsername(),
                user.getProfilePicture(),
                user.getStatus()
        );
    }

    public static PublicUserResponse from(UserResponse user) {
        return new PublicUserResponse(
                user.id(),
                user.username(),
                user.profilePicture(),
                user.status()
        );
    }
}
