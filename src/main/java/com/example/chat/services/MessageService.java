package com.example.chat.services;

import com.example.chat.dtos.MessageResponse;
import com.example.chat.dtos.SendMessageRequest;
import com.example.chat.models.Messages;
import com.example.chat.models.Users;
import com.example.chat.repositories.MessageRepository;
import com.example.chat.repositories.UserRepository;
import com.example.chat.utils.CustomException;
import com.mongodb.client.result.UpdateResult;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.mongodb.core.ReactiveMongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Mono;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

@Service
@RequiredArgsConstructor
public class MessageService {
    private final MessageRepository messageRepository;
    private final UserRepository userRepository;
    private final ConversationService conversationService;
    private final ReactiveMongoTemplate mongoTemplate;

    public Mono<MessageResponse> send(String senderId, SendMessageRequest request) {
        if (senderId.equals(request.receiverId())) {
            return Mono.error(CustomException.badRequest("You cannot send a message to yourself"));
        }

        return userRepository.findById(request.receiverId())
                .filter(Users::isEmailVerified)
                .switchIfEmpty(Mono.error(CustomException.resourceNotFound("Receiver not found")))
                .flatMap(receiver -> conversationService.findOrCreate(senderId, receiver.getId()))
                .flatMap(conversation -> {
                    Messages message = Messages.builder()
                            .conversationId(conversation.getId())
                            .senderId(senderId)
                            .receiverId(request.receiverId())
                            .content(request.content().trim())
                            .status(Messages.MessageStatus.SENT)
                            .timestamp(Instant.now())
                            .build();

                    return messageRepository.save(message)
                            .flatMap(saved -> conversationService.updateLastMessage(conversation, saved)
                                    .thenReturn(MessageResponse.from(saved)));
                });
    }

    public Mono<List<MessageResponse>> getHistory(String userId, String otherUserId, int page, int size) {
        return userRepository.existsById(otherUserId)
                .filter(Boolean::booleanValue)
                .switchIfEmpty(Mono.error(CustomException.resourceNotFound("User not found")))
                .then(Mono.defer(() -> conversationService.find(userId, otherUserId)))
                .flatMapMany(conversation -> messageRepository
                        .findByConversationIdOrderByTimestampDesc(conversation.getId(), PageRequest.of(page, size)))
                .map(MessageResponse::from)
                .collectList()
                .map(newestFirst -> {
                    List<MessageResponse> oldestFirst = new ArrayList<>(newestFirst);
                    Collections.reverse(oldestFirst);
                    return oldestFirst;
                });
    }

    public Mono<MessageResponse> markRead(String userId, String messageId) {
        return messageRepository.findById(messageId)
                .switchIfEmpty(Mono.error(CustomException.resourceNotFound("Message not found")))
                .flatMap(message -> {
                    if (!message.getReceiverId().equals(userId)) {
                        return Mono.error(CustomException.forbidden("You cannot update this message"));
                    }

                    if (message.getStatus() == Messages.MessageStatus.READ) {
                        return Mono.just(message);
                    }

                    message.setStatus(Messages.MessageStatus.READ);
                    message.setReadAt(Instant.now());

                    return messageRepository.save(message);
                })
                .map(MessageResponse::from);
    }

    public Mono<Long> markConversationRead(String userId, String otherUserId) {
        return conversationService.find(userId, otherUserId)
                .flatMap(conversation -> {
                    Query query = Query.query(Criteria.where("conversationId").is(conversation.getId())
                            .and("receiverId").is(userId)
                            .and("status").is(Messages.MessageStatus.SENT));

                    Update update = new Update()
                            .set("status", Messages.MessageStatus.READ)
                            .set("readAt", Instant.now());

                    return mongoTemplate.updateMulti(query, update, Messages.class)
                            .map(UpdateResult::getModifiedCount);
                })
                .defaultIfEmpty(0L);
    }
}
