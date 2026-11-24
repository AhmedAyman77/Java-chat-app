package com.example.chat.repositories;

import com.example.chat.models.Conversations;
import org.springframework.data.mongodb.repository.Query;
import org.springframework.data.mongodb.repository.ReactiveMongoRepository;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;

public interface ConversationRepository extends ReactiveMongoRepository<Conversations, String> {
    Mono<Conversations> findByParticipantKey(String participantKey);

    @Query(value = "{ 'participants': ?0 }", sort = "{ 'lastUpdated': -1 }")
    Flux<Conversations> findAllForUser(String userId);
}
