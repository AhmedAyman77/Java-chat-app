package com.example.chat.dtos;

import java.util.Map;

public record ChatEvent(
        String type,
        String senderId,
        String receiverId,
        Object data
) {
    public static ChatEvent receive(MessageResponse message) {
        return new ChatEvent("receive", message.senderId(), message.receiverId(), message);
    }

    public static ChatEvent sent(MessageResponse message) {
        return new ChatEvent("sent", message.senderId(), message.receiverId(), message);
    }

    public static ChatEvent typing(String senderId, String receiverId, boolean typing) {
        return new ChatEvent("typing", senderId, receiverId, Map.of("typing", typing));
    }

    public static ChatEvent status(String readerId, String authorId, Object data) {
        return new ChatEvent("status", readerId, authorId, data);
    }

    public static ChatEvent error(String message) {
        return new ChatEvent("error", null, null, Map.of("message", message));
    }
}
