package com.donow.notification.service;

import com.donow.notification.dto.NotificationResponse;
import com.donow.notification.entity.NotificationType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;

import java.util.Map;

/**
 * Best-effort Telegram Bot API sender ({@code sendMessage}).
 *
 * <p>Disabled automatically when {@code TELEGRAM_BOT_TOKEN} or {@code TELEGRAM_CHAT_ID} is blank.
 * Never logs the bot token and never throws on delivery errors.
 */
@Service
public class TelegramNotifier {

    private static final Logger log = LoggerFactory.getLogger(TelegramNotifier.class);
    private static final String TELEGRAM_API_BASE = "https://api.telegram.org";

    private final RestClient restClient;
    private final String botToken;
    private final String chatId;

    public TelegramNotifier(
            RestClient.Builder builder,
            @Value("${telegram.bot-token:}") String botToken,
            @Value("${telegram.chat-id:}") String chatId) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(2_000);
        requestFactory.setReadTimeout(3_000);
        this.restClient = builder.baseUrl(TELEGRAM_API_BASE).requestFactory(requestFactory).build();
        this.botToken = botToken == null ? "" : botToken.trim();
        this.chatId = chatId == null ? "" : chatId.trim();

        if (!isConfigured()) {
            log.info("Telegram notifications disabled (TELEGRAM_BOT_TOKEN or TELEGRAM_CHAT_ID not set)");
        } else {
            log.info("Telegram notifications enabled for configured chat");
        }
    }

    public boolean isConfigured() {
        return !botToken.isEmpty() && !chatId.isEmpty();
    }

    public void sendNotification(NotificationResponse notification) {
        if (!isConfigured() || notification == null) {
            return;
        }
        String text = formatNotification(notification);
        sendMessage(text);
    }

    public boolean sendTestMessage() {
        if (!isConfigured()) {
            return false;
        }
        return sendMessage("<b>✅ DoNow</b>\nTelegram notifications are connected and working.");
    }

    public boolean sendMessage(String htmlText) {
        if (!isConfigured() || htmlText == null || htmlText.isBlank()) {
            return false;
        }
        Map<String, Object> body = Map.of(
                "chat_id", chatId,
                "text", htmlText,
                "parse_mode", "HTML",
                "disable_web_page_preview", true);
        try {
            restClient.post()
                    .uri("/bot{token}/sendMessage", botToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
            return true;
        } catch (Exception ex) {
            // Never log the botToken or full URI
            log.warn("Best-effort Telegram delivery failed: {}", ex.getClass().getSimpleName());
            return false;
        }
    }

    static String formatNotification(NotificationResponse n) {
        String icon = switch (n.type()) {
            case TASK_ASSIGNED -> "📌";
            case TASK_UPDATED -> "🔄";
            case TASK_DUE_SOON -> "⏰";
            case PROJECT_MEMBER_ADDED -> "📁";
        };
        return icon + " <b>" + escapeHtml(n.title()) + "</b>\n" + escapeHtml(n.message());
    }

    static String escapeHtml(String text) {
        if (text == null) {
            return "";
        }
        return text
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }
}
