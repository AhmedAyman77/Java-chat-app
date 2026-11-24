package com.example.chat.models;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "messages")
@CompoundIndex(name = "conversation_timestamp_idx", def = "{'conversationId': 1, 'timestamp': -1}")
public class Messages {
    @Id
    private String id;

    private String conversationId;
    private String senderId;
    private String receiverId;
    private String content;

    @Builder.Default
    private MessageStatus status = MessageStatus.SENT;

    @Builder.Default
    private Instant timestamp = Instant.now();

    private Instant readAt;

    public enum MessageStatus {
        SENT, READ
    }
}
