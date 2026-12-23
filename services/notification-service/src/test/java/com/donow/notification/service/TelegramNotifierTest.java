package com.donow.notification.service;

import com.donow.notification.dto.NotificationResponse;
import com.donow.notification.entity.NotificationType;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.test.web.client.ResponseCreator;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withException;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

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

    @Test
    void retriesNetworkErrorsServerErrorsAndRateLimitsUntilTheGroupIsAlerted() {
        List<Long> sleeps = sendWithResponses(
                withException(new IOException("connection reset")),
                withServerError(),
                rateLimited(7),
                rateLimited(3),
                withSuccess());

        assertThat(sleeps).containsExactly(2_000L, 4_000L, 7_000L, 3_000L);
    }

    @Test
    void givesUpAfterFiveAttempts() {
        List<Long> sleeps = sendWithResponses(withServerError(), withServerError(), withServerError(),
                withServerError(), withServerError());

        assertThat(sleeps).containsExactly(2_000L, 4_000L, 8_000L, 16_000L);
    }

    @Test
    void doesNotRetryWhenTelegramRefusesTheMessage() {
        assertThat(sendWithResponses(withStatus(HttpStatus.FORBIDDEN))).isEmpty();
    }

    /** Queues one notification, checks each response was used by one request, returns the waits in ms. */
    private static List<Long> sendWithResponses(ResponseCreator... responses) {
        RestClient.Builder builder = RestClient.builder().baseUrl("https://telegram.test");
        MockRestServiceServer server = MockRestServiceServer.bindTo(builder).build();
        for (ResponseCreator response : responses) {
            server.expect(requestTo("https://telegram.test/botTOKEN/sendMessage"))
                    .andExpect(jsonPath("$.chat_id").value("-100123"))
                    .andRespond(response);
        }
        List<Long> sleeps = new CopyOnWriteArrayList<>();
        TelegramNotifier notifier = new TelegramNotifier(builder.build(), "TOKEN", "-100123", sleeps::add);

        notifier.sendNotification(new NotificationResponse(
                UUID.randomUUID(), UUID.randomUUID(), null, NotificationType.TASK_UPDATED,
                "Task updated", "Changed", null, null, false, null, Instant.now()));
        notifier.shutdown(); // waits for the queue to drain

        server.verify();
        return sleeps;
    }

    private static ResponseCreator rateLimited(int seconds) {
        return withStatus(HttpStatus.TOO_MANY_REQUESTS).contentType(MediaType.APPLICATION_JSON)
                .body("{\"ok\":false,\"parameters\":{\"retry_after\":" + seconds + "}}");
    }

    private static NotificationResponse withType(NotificationResponse n, NotificationType type) {
        return new NotificationResponse(n.id(), n.recipientId(), n.actorId(), type, n.title(), n.message(),
                n.projectId(), n.taskId(), n.read(), n.readAt(), n.createdAt());
    }
}
