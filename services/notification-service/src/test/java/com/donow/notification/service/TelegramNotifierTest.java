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
}
