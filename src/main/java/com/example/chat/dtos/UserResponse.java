package com.example.chat.dtos;

import com.example.chat.models.Users;

public record UserResponse(
        String id,
        String username,
        String email,
        String profilePicture,
        Users.UserStatus status,
        boolean emailVerified
) {
    public static UserResponse from(Users user) {
        return new UserResponse(
                user.getId(),
                user.getUsername(),
                user.getEmail(),
                user.getProfilePicture(),
                user.getStatus(),
                user.isEmailVerified()
        );
    }
}
