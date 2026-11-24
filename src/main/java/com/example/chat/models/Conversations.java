package com.example.chat.models;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "conversations")
public class Conversations {
    @Id
    private String id;

    @Indexed
    private List<String> participants;

    @Indexed(unique = true)
    private String participantKey;

    private String lastMessage;
    private String lastSenderId;
    private Instant lastUpdated;
}
