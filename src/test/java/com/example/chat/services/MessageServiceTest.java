package com.example.chat.services;

import com.example.chat.dtos.MessageResponse;
import com.example.chat.dtos.SendMessageRequest;
import com.example.chat.models.Conversations;
import com.example.chat.models.Messages;
import com.example.chat.models.Users;
import com.example.chat.repositories.MessageRepository;
import com.example.chat.repositories.UserRepository;
import com.example.chat.utils.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.data.mongodb.core.ReactiveMongoTemplate;
import reactor.core.publisher.Flux;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import java.time.Instant;
import java.time.temporal.ChronoUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MessageServiceTest {
    @Mock
    private MessageRepository messageRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private ConversationService conversationService;

    @Mock
    private ReactiveMongoTemplate mongoTemplate;

    private MessageService messageService;

    @BeforeEach
    void setUp() {
        messageService = new MessageService(messageRepository, userRepository, conversationService, mongoTemplate);
    }

    @Test
    void sendRejectsMessagesToSelf() {
        StepVerifier.create(messageService.send("u1", new SendMessageRequest("u1", "hello")))
                .expectErrorSatisfies(error -> assertStatus(error, 400))
                .verify();

        verify(messageRepository, never()).save(any(Messages.class));
    }

    @Test
    void sendRejectsUnknownReceiver() {
        when(userRepository.findById("u2")).thenReturn(Mono.empty());

        StepVerifier.create(messageService.send("u1", new SendMessageRequest("u2", "hello")))
                .expectErrorSatisfies(error -> assertStatus(error, 404))
                .verify();
    }

    @Test
    void sendRejectsUnverifiedReceiver() {
        when(userRepository.findById("u2")).thenReturn(Mono.just(Users.builder().id("u2").emailVerified(false).build()));

        StepVerifier.create(messageService.send("u1", new SendMessageRequest("u2", "hello")))
                .expectErrorSatisfies(error -> assertStatus(error, 404))
                .verify();
    }

    @Test
    void sendPersistsMessageAndUpdatesConversation() {
        Conversations conversation = Conversations.builder().id("c1").build();

        when(userRepository.findById("u2")).thenReturn(Mono.just(Users.builder().id("u2").emailVerified(true).build()));
        when(conversationService.findOrCreate("u1", "u2")).thenReturn(Mono.just(conversation));
        when(messageRepository.save(any(Messages.class))).thenAnswer(invocation -> {
            Messages message = invocation.getArgument(0);
            message.setId("m1");
            return Mono.just(message);
        });
        when(conversationService.updateLastMessage(eq(conversation), any(Messages.class)))
                .thenReturn(Mono.just(conversation));

        StepVerifier.create(messageService.send("u1", new SendMessageRequest("u2", "  hello  ")))
                .assertNext(response -> {
                    assertThat(response.id()).isEqualTo("m1");
                    assertThat(response.conversationId()).isEqualTo("c1");
                    assertThat(response.content()).isEqualTo("hello");
                    assertThat(response.status()).isEqualTo(Messages.MessageStatus.SENT);
                })
                .verifyComplete();
    }

    @Test
    void historyFailsForUnknownUser() {
        when(userRepository.existsById("ghost")).thenReturn(Mono.just(false));

        StepVerifier.create(messageService.getHistory("u1", "ghost", 0, 50))
                .expectErrorSatisfies(error -> assertStatus(error, 404))
                .verify();
    }

    @Test
    void historyIsEmptyWithoutConversation() {
        when(userRepository.existsById("u2")).thenReturn(Mono.just(true));
        when(conversationService.find("u1", "u2")).thenReturn(Mono.empty());

        StepVerifier.create(messageService.getHistory("u1", "u2", 0, 50))
                .assertNext(history -> assertThat(history).isEmpty())
                .verifyComplete();
    }

    @Test
    void historyIsReturnedOldestFirst() {
        Instant now = Instant.now();
        Messages newer = Messages.builder().id("m2").timestamp(now).build();
        Messages older = Messages.builder().id("m1").timestamp(now.minus(5, ChronoUnit.MINUTES)).build();

        when(userRepository.existsById("u2")).thenReturn(Mono.just(true));
        when(conversationService.find("u1", "u2")).thenReturn(Mono.just(Conversations.builder().id("c1").build()));
        when(messageRepository.findByConversationIdOrderByTimestampDesc(eq("c1"), any(Pageable.class)))
                .thenReturn(Flux.just(newer, older));

        StepVerifier.create(messageService.getHistory("u1", "u2", 0, 50))
                .assertNext(history -> assertThat(history).extracting(MessageResponse::id).containsExactly("m1", "m2"))
                .verifyComplete();
    }

    @Test
    void markReadRejectsNonReceiver() {
        Messages message = Messages.builder().id("m1").senderId("u1").receiverId("u2").build();
        when(messageRepository.findById("m1")).thenReturn(Mono.just(message));

        StepVerifier.create(messageService.markRead("u1", "m1"))
                .expectErrorSatisfies(error -> assertStatus(error, 403))
                .verify();

        verify(messageRepository, never()).save(any(Messages.class));
    }

    @Test
    void markReadUpdatesStatus() {
        Messages message = Messages.builder()
                .id("m1").senderId("u1").receiverId("u2").status(Messages.MessageStatus.SENT).build();

        when(messageRepository.findById("m1")).thenReturn(Mono.just(message));
        when(messageRepository.save(any(Messages.class))).thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));

        StepVerifier.create(messageService.markRead("u2", "m1"))
                .assertNext(response -> {
                    assertThat(response.status()).isEqualTo(Messages.MessageStatus.READ);
                    assertThat(response.readAt()).isNotNull();
                })
                .verifyComplete();
    }

    @Test
    void markReadFailsForUnknownMessage() {
        when(messageRepository.findById("missing")).thenReturn(Mono.empty());

        StepVerifier.create(messageService.markRead("u2", "missing"))
                .expectErrorSatisfies(error -> assertStatus(error, 404))
                .verify();
    }

    @Test
    void markConversationReadReturnsZeroWithoutConversation() {
        when(conversationService.find("u2", "u1")).thenReturn(Mono.empty());

        StepVerifier.create(messageService.markConversationRead("u2", "u1"))
                .expectNext(0L)
                .verifyComplete();
    }

    private void assertStatus(Throwable error, int status) {
        assertThat(error).isInstanceOf(CustomException.class);
        assertThat(((CustomException) error).getStatusCode()).isEqualTo(status);
    }
}
