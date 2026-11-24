package com.example.chat.repositories;

import com.example.chat.models.Messages;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.repository.ReactiveMongoRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface MessageRepository extends ReactiveMongoRepository<Messages, String> {
    Flux<Messages> findByConversationIdOrderByTimestampDesc(String conversationId, Pageable pageable);

    Mono<Void> deleteByConversationId(String conversationId);
}
