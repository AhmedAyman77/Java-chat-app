package com.example.chat.websocket;

import com.example.chat.dtos.ChatEvent;
import org.junit.jupiter.api.Test;
import reactor.core.publisher.Sinks;
import reactor.test.StepVerifier;

import static org.assertj.core.api.Assertions.assertThat;

class ConnectionRegistryTest {
    private final ConnectionRegistry registry = new ConnectionRegistry();

    @Test
    void onlyFirstConnectionMarksUserOnline() {
        Sinks.Many<ChatEvent> first = newSink();
        Sinks.Many<ChatEvent> second = newSink();

        assertThat(registry.register("u1", first)).isTrue();
        assertThat(registry.register("u1", second)).isFalse();
        assertThat(registry.isOnline("u1")).isTrue();
    }

    @Test
    void onlyLastDisconnectMarksUserOffline() {
        Sinks.Many<ChatEvent> first = newSink();
        Sinks.Many<ChatEvent> second = newSink();
        registry.register("u1", first);
        registry.register("u1", second);

        assertThat(registry.unregister("u1", first)).isFalse();
        assertThat(registry.isOnline("u1")).isTrue();
        assertThat(registry.unregister("u1", second)).isTrue();
        assertThat(registry.isOnline("u1")).isFalse();
    }

    @Test
    void publishReachesEveryConnectionOfTheUser() {
        Sinks.Many<ChatEvent> phone = newSink();
        Sinks.Many<ChatEvent> laptop = newSink();
        registry.register("u1", phone);
        registry.register("u1", laptop);

        ChatEvent event = ChatEvent.typing("u2", "u1", true);
        registry.publish("u1", event);

        StepVerifier.create(phone.asFlux()).expectNext(event).thenCancel().verify();
        StepVerifier.create(laptop.asFlux()).expectNext(event).thenCancel().verify();
    }

    @Test
    void publishToOfflineUserIsIgnored() {
        registry.publish("nobody", ChatEvent.typing("u2", "nobody", true));

        assertThat(registry.isOnline("nobody")).isFalse();
    }

    @Test
    void unregisterOfUnknownUserIsHarmless() {
        assertThat(registry.unregister("ghost", newSink())).isFalse();
    }

    private Sinks.Many<ChatEvent> newSink() {
        return Sinks.many().unicast().onBackpressureBuffer();
    }
}
