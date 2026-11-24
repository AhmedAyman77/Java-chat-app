package com.example.chat.websocket;

import com.example.chat.dtos.ChatEvent;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Sinks;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ConcurrentMap;

@Component
public class ConnectionRegistry {
    public static final Sinks.EmitFailureHandler RETRY_ON_CONTENTION =
            (signal, result) -> result == Sinks.EmitResult.FAIL_NON_SERIALIZED;

    private final ConcurrentMap<String, Set<Sinks.Many<ChatEvent>>> connections = new ConcurrentHashMap<>();

    public boolean register(String userId, Sinks.Many<ChatEvent> sink) {
        boolean[] firstConnection = {false};

        connections.compute(userId, (id, existing) -> {
            Set<Sinks.Many<ChatEvent>> sinks = existing != null ? existing : ConcurrentHashMap.newKeySet();
            firstConnection[0] = sinks.isEmpty();
            sinks.add(sink);
            return sinks;
        });

        return firstConnection[0];
    }

    public boolean unregister(String userId, Sinks.Many<ChatEvent> sink) {
        boolean[] lastConnection = {false};

        connections.computeIfPresent(userId, (id, sinks) -> {
            if (sinks.remove(sink) && sinks.isEmpty()) {
                lastConnection[0] = true;
                return null;
            }
            return sinks;
        });

        return lastConnection[0];
    }

    public boolean isOnline(String userId) {
        Set<Sinks.Many<ChatEvent>> sinks = connections.get(userId);
        return sinks != null && !sinks.isEmpty();
    }

    public void publish(String userId, ChatEvent event) {
        Set<Sinks.Many<ChatEvent>> sinks = connections.get(userId);

        if (sinks == null) {
            return;
        }

        sinks.forEach(sink -> sink.emitNext(event, RETRY_ON_CONTENTION));
    }
}
