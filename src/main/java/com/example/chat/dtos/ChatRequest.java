package com.example.chat.dtos;

public record ChatRequest(
        String type,
        String receiverId,
        String content,
        boolean typing,
        String messageId,
        String userId
) {}
