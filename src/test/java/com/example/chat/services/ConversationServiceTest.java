package com.example.chat.services;

import com.example.chat.models.Conversations;
import com.example.chat.repositories.ConversationRepository;
import com.example.chat.repositories.MessageRepository;
import com.example.chat.utils.CustomException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class ConversationServiceTest {
    @Mock
    private ConversationRepository conversationRepository;

    @Mock
    private MessageRepository messageRepository;

    private ConversationService conversationService;

    @BeforeEach
    void setUp() {
        conversationService = new ConversationService(conversationRepository, messageRepository);
    }

    @Test
    void keyDoesNotDependOnParticipantOrder() {
        assertThat(ConversationService.keyOf("a", "b")).isEqualTo(ConversationService.keyOf("b", "a"));
    }

    @Test
    void findOrCreateReturnsExistingConversation() {
        Conversations existing = Conversations.builder().id("c1").participantKey("a:b").build();
        when(conversationRepository.findByParticipantKey("a:b")).thenReturn(Mono.just(existing));

        StepVerifier.create(conversationService.findOrCreate("b", "a"))
                .expectNext(existing)
                .verifyComplete();

        verify(conversationRepository, never()).save(any(Conversations.class));
    }

    @Test
    void findOrCreateCreatesMissingConversation() {
        when(conversationRepository.findByParticipantKey("a:b")).thenReturn(Mono.empty());
        when(conversationRepository.save(any(Conversations.class)))
                .thenAnswer(invocation -> Mono.just(invocation.getArgument(0)));

        StepVerifier.create(conversationService.findOrCreate("a", "b"))
                .assertNext(created -> {
                    assertThat(created.getParticipants()).containsExactly("a", "b");
                    assertThat(created.getParticipantKey()).isEqualTo("a:b");
                })
                .verifyComplete();
    }

    @Test
    void deleteRemovesMessagesAndConversation() {
        Conversations existing = Conversations.builder().id("c1").participantKey("a:b").build();
        when(conversationRepository.findByParticipantKey("a:b")).thenReturn(Mono.just(existing));
        when(messageRepository.deleteByConversationId("c1")).thenReturn(Mono.empty());
        when(conversationRepository.delete(existing)).thenReturn(Mono.empty());

        StepVerifier.create(conversationService.deleteConversation("a", "b"))
                .verifyComplete();

        verify(messageRepository).deleteByConversationId("c1");
        verify(conversationRepository).delete(existing);
    }

    @Test
    void deleteFailsWhenConversationDoesNotExist() {
        when(conversationRepository.findByParticipantKey("a:b")).thenReturn(Mono.empty());

        StepVerifier.create(conversationService.deleteConversation("a", "b"))
                .expectErrorSatisfies(error -> {
                    assertThat(error).isInstanceOf(CustomException.class);
                    assertThat(((CustomException) error).getStatusCode()).isEqualTo(404);
                })
                .verify();
    }
}
