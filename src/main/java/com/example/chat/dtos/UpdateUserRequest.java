package com.example.chat.dtos;

import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record UpdateUserRequest(
        @Pattern(regexp = "^[A-Za-z0-9_.-]{3,30}$",
                message = "username must be 3-30 characters using letters, digits, '.', '_' or '-'")
        String username,

        @Size(max = 2048, message = "profilePicture is too long")
        String profilePicture
) {}
