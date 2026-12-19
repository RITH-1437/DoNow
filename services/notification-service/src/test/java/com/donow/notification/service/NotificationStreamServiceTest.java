package com.donow.notification.service;

import com.donow.notification.dto.NotificationResponse;
import com.donow.notification.entity.NotificationType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class NotificationStreamServiceTest {

    private final NotificationStreamService service = new NotificationStreamService();

    @AfterEach
    void tearDown() {
        service.shutdown();
    }

    @Test
    void registersMultipleTabsAndPushesEventsWithoutError() {
        UUID userId = UUID.randomUUID();

        SseEmitter tab1 = service.subscribe(userId, 2L);
        SseEmitter tab2 = service.subscribe(userId, 2L);

        assertThat(tab1).isNotNull();
        assertThat(tab2).isNotNull();
        assertThat(service.activeConnectionCount(userId)).isEqualTo(2);

        NotificationResponse dto = new NotificationResponse(
                UUID.randomUUID(), userId, UUID.randomUUID(), NotificationType.TASK_ASSIGNED,
                "Assigned", "Task assigned", null, UUID.randomUUID(), false, null, Instant.now());

        service.pushNotification(userId, dto, 3L);
        service.pushUnreadCount(userId, 1L);
        assertThat(service.activeConnectionCount(userId)).isEqualTo(2);

        service.remove(userId.toString(), tab1);
        assertThat(service.activeConnectionCount(userId)).isEqualTo(1);

        service.remove(userId.toString(), tab2);
        assertThat(service.activeConnectionCount(userId)).isEqualTo(0);
    }

    @Test
    void shutdownClearsAllActiveEmitters() {
        UUID userId = UUID.randomUUID();
        service.subscribe(userId, 0L);
        assertThat(service.activeConnectionCount(userId)).isEqualTo(1);

        service.shutdown();
        assertThat(service.activeConnectionCount(userId)).isEqualTo(0);
    }
}
