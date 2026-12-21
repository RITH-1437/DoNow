package com.donow.notification.service;

import com.donow.notification.dto.NotificationResponse;
import com.donow.notification.entity.NotificationType;
import org.junit.jupiter.api.Test;
import org.springframework.web.client.RestClient;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

class TelegramNotifierTest {

    @Test
    void disabledWhenTokenOrChatIdBlank() {
        TelegramNotifier notifier = new TelegramNotifier(RestClient.builder(), "", "12345");
        assertThat(notifier.isConfigured()).isFalse();
        assertThat(notifier.sendTestMessage()).isFalse();
    }

    @Test
    void escapesHtmlCharactersInFormattedMessage() {
        NotificationResponse dto = new NotificationResponse(
                UUID.randomUUID(), UUID.randomUUID(), null, NotificationType.TASK_DUE_SOON,
                "Fix <script> & alert", "Due <today> & urgent", null, null, false, null, Instant.now());

        String formatted = TelegramNotifier.formatNotification(dto);

        assertThat(formatted).contains("⏰ <b>Fix &lt;script&gt; &amp; alert</b>");
        assertThat(formatted).contains("Due &lt;today&gt; &amp; urgent");
    }

    @Test
    void classifiesEachTypeWithIconHashtagAndTimestamp() {
        Instant createdAt = Instant.parse("2026-12-21T14:05:00Z");
        NotificationResponse dto = new NotificationResponse(
                UUID.randomUUID(), UUID.randomUUID(), UUID.randomUUID(), NotificationType.TASK_ASSIGNED,
                "Task assigned to you", "You were assigned to\n \"Fix login\"", null, UUID.randomUUID(),
                false, null, createdAt);

        String formatted = TelegramNotifier.formatNotification(dto);

        assertThat(formatted).isEqualTo("""
                📌 <b>Task assigned to you</b>
                You were assigned to "Fix login"

                #assigned · Task · <i>21 Dec 2026, 14:05 UTC</i>""");
        assertThat(TelegramNotifier.formatNotification(withType(dto, NotificationType.TASK_UPDATED)))
                .startsWith("🔄 ").contains("#updated · Task");
        assertThat(TelegramNotifier.formatNotification(withType(dto, NotificationType.TASK_DUE_SOON)))
                .startsWith("⏰ ").contains("#due_soon · Reminder");
        assertThat(TelegramNotifier.formatNotification(withType(dto, NotificationType.PROJECT_MEMBER_ADDED)))
                .startsWith("📁 ").contains("#project · Project");
    }

    @Test
    void sendNotificationIsNoOpWhenDisabled() {
        TelegramNotifier notifier = new TelegramNotifier(RestClient.builder(), "", "");
        notifier.sendNotification(new NotificationResponse(
                UUID.randomUUID(), UUID.randomUUID(), null, NotificationType.TASK_UPDATED,
                "Task updated", "Changed", null, null, false, null, Instant.now()));
        notifier.shutdown();
    }

    @Test
    void readsRetryAfterFromTelegramRateLimitResponse() {
        assertThat(TelegramNotifier.retryAfterSeconds(
                "{\"ok\":false,\"error_code\":429,\"description\":\"Too Many Requests: retry after 7\","
                        + "\"parameters\":{\"retry_after\": 7}}")).isEqualTo(7);
        assertThat(TelegramNotifier.retryAfterSeconds("not json")).isEqualTo(1);
        assertThat(TelegramNotifier.retryAfterSeconds(null)).isEqualTo(1);
    }

    private static NotificationResponse withType(NotificationResponse n, NotificationType type) {
        return new NotificationResponse(n.id(), n.recipientId(), n.actorId(), type, n.title(), n.message(),
                n.projectId(), n.taskId(), n.read(), n.readAt(), n.createdAt());
    }
}
