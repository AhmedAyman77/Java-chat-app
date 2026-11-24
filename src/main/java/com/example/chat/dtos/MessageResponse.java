package com.example.chat.dtos;

import com.example.chat.models.Messages;

import java.time.Instant;

public record MessageResponse(
        String id,
        String conversationId,
        String senderId,
        String receiverId,
        String content,
        Messages.MessageStatus status,
        Instant timestamp,
        Instant readAt
) {
    public static MessageResponse from(Messages message) {
        return new MessageResponse(
                message.getId(),
                message.getConversationId(),
                message.getSenderId(),
                message.getReceiverId(),
                message.getContent(),
                message.getStatus(),
                message.getTimestamp(),
                message.getReadAt()
        );
    }
}
