package com.example.chat.services;

import com.example.chat.dtos.ConversationResponse;
import com.example.chat.models.Conversations;
import com.example.chat.models.Messages;
import com.example.chat.repositories.ConversationRepository;
import com.example.chat.repositories.MessageRepository;
import com.example.chat.utils.CustomException;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.List;

@Service
@RequiredArgsConstructor
public class ConversationService {
    private final ConversationRepository conversationRepository;
    private final MessageRepository messageRepository;

    public static String keyOf(String userId, String otherUserId) {
        return userId.compareTo(otherUserId) < 0
                ? userId + ":" + otherUserId
                : otherUserId + ":" + userId;
    }

    public Flux<ConversationResponse> getUserConversations(String userId) {
        return conversationRepository.findAllForUser(userId)
                .map(ConversationResponse::from);
    }

    public Mono<Conversations> find(String userId, String otherUserId) {
        return conversationRepository.findByParticipantKey(keyOf(userId, otherUserId));
    }

    public Mono<Conversations> findOrCreate(String userId, String otherUserId) {
        String key = keyOf(userId, otherUserId);

        return conversationRepository.findByParticipantKey(key)
                .switchIfEmpty(Mono.defer(() -> conversationRepository
                        .save(Conversations.builder()
                                .participants(List.of(userId, otherUserId))
                                .participantKey(key)
                                .lastMessage("")
                                .lastUpdated(Instant.now())
                                .build())
                        .onErrorResume(DuplicateKeyException.class,
                                error -> conversationRepository.findByParticipantKey(key))));
    }

    public Mono<Conversations> updateLastMessage(Conversations conversation, Messages message) {
        conversation.setLastMessage(message.getContent());
        conversation.setLastSenderId(message.getSenderId());
        conversation.setLastUpdated(message.getTimestamp());
        return conversationRepository.save(conversation);
    }

    public Mono<Void> deleteConversation(String userId, String otherUserId) {
        return find(userId, otherUserId)
                .switchIfEmpty(Mono.error(CustomException.resourceNotFound("Conversation not found")))
                .flatMap(conversation -> messageRepository.deleteByConversationId(conversation.getId())
                        .then(conversationRepository.delete(conversation)));
    }
}
