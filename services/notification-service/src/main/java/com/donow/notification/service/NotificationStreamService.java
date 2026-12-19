package com.donow.notification.service;

import com.donow.notification.dto.NotificationResponse;
import com.donow.notification.dto.UnreadCountResponse;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.io.IOException;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

/**
 * Single-instance in-memory SSE registry keyed by {@code userId}.
 *
 * <p>Multiple open browser tabs per user are supported via {@link CopyOnWriteArrayList}.
 * Note: horizontal scaling beyond 1 replica requires Redis Pub/Sub or a shared broker.
 */
@Service
public class NotificationStreamService {

    private static final Logger log = LoggerFactory.getLogger(NotificationStreamService.class);
    static final long DEFAULT_TIMEOUT_MS = 300_000L;
    private static final long HEARTBEAT_INTERVAL_SECONDS = 25L;

    private final ConcurrentHashMap<String, CopyOnWriteArrayList<SseEmitter>> emitters = new ConcurrentHashMap<>();
    private final ScheduledExecutorService heartbeatExecutor;

    public record NotificationEventPayload(NotificationResponse notification, long unreadCount) {
    }

    public NotificationStreamService() {
        this.heartbeatExecutor = Executors.newSingleThreadScheduledExecutor(runnable -> {
            Thread thread = new Thread(runnable, "notification-sse-heartbeat");
            thread.setDaemon(true);
            return thread;
        });
        this.heartbeatExecutor.scheduleAtFixedRate(
                this::sendHeartbeats,
                HEARTBEAT_INTERVAL_SECONDS,
                HEARTBEAT_INTERVAL_SECONDS,
                TimeUnit.SECONDS);
    }

    public SseEmitter subscribe(UUID userId, long initialUnreadCount) {
        String key = userId.toString();
        SseEmitter emitter = new SseEmitter(DEFAULT_TIMEOUT_MS);
        emitters.computeIfAbsent(key, ignored -> new CopyOnWriteArrayList<>()).add(emitter);

        emitter.onCompletion(() -> remove(key, emitter));
        emitter.onTimeout(() -> {
            remove(key, emitter);
            emitter.complete();
        });
        emitter.onError(ex -> remove(key, emitter));

        sendToEmitter(key, emitter, "connected", new UnreadCountResponse(initialUnreadCount));
        return emitter;
    }

    public void pushNotification(UUID userId, NotificationResponse notification, long unreadCount) {
        sendToUser(userId.toString(), "notification", new NotificationEventPayload(notification, unreadCount));
    }

    public void pushUnreadCount(UUID userId, long unreadCount) {
        sendToUser(userId.toString(), "unread-count", new UnreadCountResponse(unreadCount));
    }

    public int activeConnectionCount(UUID userId) {
        CopyOnWriteArrayList<SseEmitter> list = emitters.get(userId.toString());
        return list == null ? 0 : list.size();
    }

    private void sendToUser(String key, String eventName, Object data) {
        CopyOnWriteArrayList<SseEmitter> userEmitters = emitters.get(key);
        if (userEmitters == null || userEmitters.isEmpty()) {
            return;
        }
        for (SseEmitter emitter : userEmitters) {
            sendToEmitter(key, emitter, eventName, data);
        }
    }

    private void sendToEmitter(String key, SseEmitter emitter, String eventName, Object data) {
        try {
            emitter.send(SseEmitter.event().name(eventName).data(data));
        } catch (IOException | IllegalStateException ex) {
            remove(key, emitter);
            try {
                emitter.complete();
            } catch (Exception ignored) {
                // Already closed
            }
        }
    }

    private void sendHeartbeats() {
        for (Map.Entry<String, CopyOnWriteArrayList<SseEmitter>> entry : emitters.entrySet()) {
            String key = entry.getKey();
            for (SseEmitter emitter : entry.getValue()) {
                try {
                    emitter.send(SseEmitter.event().comment("ping"));
                } catch (IOException | IllegalStateException ex) {
                    remove(key, emitter);
                    try {
                        emitter.complete();
                    } catch (Exception ignored) {
                        // Already closed
                    }
                }
            }
        }
    }

    void remove(String key, SseEmitter emitter) {
        emitters.computeIfPresent(key, (k, list) -> {
            list.remove(emitter);
            return list.isEmpty() ? null : list;
        });
    }

    @PreDestroy
    public void shutdown() {
        heartbeatExecutor.shutdownNow();
        for (Map.Entry<String, CopyOnWriteArrayList<SseEmitter>> entry : emitters.entrySet()) {
            for (SseEmitter emitter : entry.getValue()) {
                try {
                    emitter.complete();
                } catch (Exception ex) {
                    log.debug("Ignoring emitter completion error during shutdown: {}", ex.getMessage());
                }
            }
        }
        emitters.clear();
    }
}
