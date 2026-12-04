package com.usc.boardgames.gousc.service;

import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionalEventListener;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class GameEvents {
    public record Changed(Long gameId) {}

    private final ConcurrentHashMap<Long, ConcurrentHashMap.KeySetView<SseEmitter, Boolean>> subscribers =
            new ConcurrentHashMap<>();

    public SseEmitter subscribe(Long gameId) {
        var stream = new SseEmitter(25_000L);
        subscribers.compute(gameId, (id, current) -> {
            var set = current == null ? ConcurrentHashMap.<SseEmitter>newKeySet() : current;
            set.add(stream);
            return set;
        });
        Runnable remove = () -> subscribers.computeIfPresent(gameId, (id, streams) -> {
            streams.remove(stream);
            return streams.isEmpty() ? null : streams;
        });
        stream.onCompletion(remove);
        stream.onTimeout(() -> {
            remove.run();
            stream.complete();
        });
        stream.onError(error -> remove.run());
        send(stream);
        return stream;
    }

    @TransactionalEventListener
    public void changed(Changed change) {
        var streams = subscribers.get(change.gameId());
        if (streams != null) streams.forEach(this::send);
    }

    private void send(SseEmitter stream) {
        try {
            // El evento solo avisa de un cambio. REST sigue siendo la fuente del estado.
            stream.send(SseEmitter.event().data("refresh"));
        } catch (IOException | IllegalStateException e) {
            stream.complete();
        }
    }
}
