package com.example.chat.dtos;

import com.example.chat.models.Conversations;

import java.time.Instant;
import java.util.List;

public record ConversationResponse(
        String id,
        List<String> participants,
        String lastMessage,
        String lastSenderId,
        Instant lastUpdated
) {
    public static ConversationResponse from(Conversations conversation) {
        return new ConversationResponse(
                conversation.getId(),
                conversation.getParticipants(),
                conversation.getLastMessage(),
                conversation.getLastSenderId(),
                conversation.getLastUpdated()
        );
    }
}
