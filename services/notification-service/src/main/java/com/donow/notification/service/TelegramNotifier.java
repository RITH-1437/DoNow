package com.donow.notification.service;

import com.donow.notification.dto.NotificationResponse;
import com.donow.notification.entity.NotificationType;
import jakarta.annotation.PreDestroy;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpRequestFactory;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.time.Instant;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.function.LongConsumer;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Alerts the configured Telegram group about every notification ({@code sendMessage}).
 *
 * <p>Disabled automatically when {@code TELEGRAM_BOT_TOKEN} or {@code TELEGRAM_CHAT_ID} is blank.
 * Never logs the bot token and never throws on delivery errors. Failed sends are retried, but
 * the queue lives in memory: alerts still waiting when the service stops can be lost.
 *
 * <p>Notifications are sent from a single background thread: a Telegram round trip
 * (often 0.3–1.5 s) must not hold up the internal request from task-service, which
 * gives up after 2 s, and with it the user's own API call.
 */
@Service
public class TelegramNotifier {

    private static final Logger log = LoggerFactory.getLogger(TelegramNotifier.class);
    private static final String TELEGRAM_API_BASE = "https://api.telegram.org";
    private static final int QUEUE_CAPACITY = 1_000;
    private static final int MAX_ATTEMPTS = 5;
    /** Telegram allows about one message per second in a chat (20 a minute in groups). */
    private static final long MIN_GAP_NANOS = TimeUnit.MILLISECONDS.toNanos(1_100);
    private static final int MAX_RETRY_AFTER_SECONDS = 60;
    private static final Pattern RETRY_AFTER = Pattern.compile("\"retry_after\"\\s*:\\s*(\\d+)");
    private static final Pattern DESCRIPTION = Pattern.compile("\"description\"\\s*:\\s*\"([^\"]{0,200})");
    private static final DateTimeFormatter TIME_FORMAT =
            DateTimeFormatter.ofPattern("d MMM yyyy, HH:mm 'UTC'", Locale.ENGLISH).withZone(ZoneOffset.UTC);

    /** How each notification type is labelled; the hashtag makes them filterable in the chat. */
    enum Category {
        TASK_ASSIGNED("📌", "Task", "#assigned"),
        TASK_UPDATED("🔄", "Task", "#updated"),
        TASK_DUE_SOON("⏰", "Reminder", "#due_soon"),
        PROJECT_MEMBER_ADDED("📁", "Project", "#project");

        final String icon;
        final String group;
        final String hashtag;

        Category(String icon, String group, String hashtag) {
            this.icon = icon;
            this.group = group;
            this.hashtag = hashtag;
        }

        static Category of(NotificationType type) {
            return switch (type) {
                case TASK_ASSIGNED -> TASK_ASSIGNED;
                case TASK_UPDATED -> TASK_UPDATED;
                case TASK_DUE_SOON -> TASK_DUE_SOON;
                case PROJECT_MEMBER_ADDED -> PROJECT_MEMBER_ADDED;
            };
        }
    }

    private final RestClient restClient;
    private final String botToken;
    private final String chatId;
    private final ThreadPoolExecutor executor;
    private final LongConsumer sleeper;
    private long lastQueuedSendNanos; // only touched by the executor thread

    @Autowired
    public TelegramNotifier(
            RestClient.Builder builder,
            @Value("${telegram.bot-token:}") String botToken,
            @Value("${telegram.chat-id:}") String chatId) {
        this(builder.baseUrl(TELEGRAM_API_BASE).requestFactory(requestFactory()).build(),
                botToken, chatId, TelegramNotifier::sleep);
    }

    /** For tests: takes a ready client and a stand-in for sleeping (milliseconds). */
    TelegramNotifier(RestClient restClient, String botToken, String chatId, LongConsumer sleeper) {
        this.restClient = restClient;
        this.sleeper = sleeper;
        this.botToken = botToken == null ? "" : botToken.trim();
        this.chatId = chatId == null ? "" : chatId.trim();
        // One sender thread keeps messages in order; a full queue drops new ones.
        this.executor = new ThreadPoolExecutor(1, 1, 0L, TimeUnit.MILLISECONDS,
                new ArrayBlockingQueue<>(QUEUE_CAPACITY), runnable -> {
                    Thread thread = new Thread(runnable, "telegram-notifier");
                    thread.setDaemon(true);
                    return thread;
                });

        if (!isConfigured()) {
            log.info("Telegram notifications disabled (TELEGRAM_BOT_TOKEN or TELEGRAM_CHAT_ID not set)");
        } else {
            log.info("Telegram notifications enabled for configured chat");
        }
    }

    private static ClientHttpRequestFactory requestFactory() {
        SimpleClientHttpRequestFactory factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(2_000);
        factory.setReadTimeout(5_000);
        return factory;
    }

    public boolean isConfigured() {
        return !botToken.isEmpty() && !chatId.isEmpty();
    }

    /** Queues the alert and returns at once; the background thread delivers it, with retries. */
    public void sendNotification(NotificationResponse notification) {
        if (!isConfigured() || notification == null) {
            return;
        }
        String text = formatNotification(notification);
        try {
            executor.execute(() -> sendQueued(notification.id(), text));
        } catch (RejectedExecutionException ex) {
            log.error("Telegram queue full or shut down, notification {} not sent", notification.id());
        }
    }

    /** Sends synchronously, so the caller learns whether delivery worked. */
    public boolean sendTestMessage() {
        if (!isConfigured()) {
            return false;
        }
        return sendMessage("✅ <b>DoNow is connected</b>\n"
                + "Task notifications will arrive in this chat.\n\n"
                + "#system · <i>" + TIME_FORMAT.format(Instant.now()) + "</i>");
    }

    @PreDestroy
    void shutdown() {
        executor.shutdown();
        try {
            if (!executor.awaitTermination(5, TimeUnit.SECONDS)) {
                executor.shutdownNow();
            }
        } catch (InterruptedException ex) {
            executor.shutdownNow();
            Thread.currentThread().interrupt();
        }
    }

    /** Sends now, on the calling thread, with no retry. */
    public boolean sendMessage(String htmlText) {
        return deliver(htmlText).outcome() == Outcome.SENT;
    }

    /**
     * Background path: spaces messages out to stay under Telegram's per-chat limit and
     * retries until the alert is delivered, Telegram refuses it for good, or
     * {@link #MAX_ATTEMPTS} is reached. A retry after a read timeout can post a duplicate,
     * which is preferred over losing the alert.
     */
    private void sendQueued(UUID notificationId, String htmlText) {
        long wait = lastQueuedSendNanos + MIN_GAP_NANOS - System.nanoTime();
        if (lastQueuedSendNanos != 0 && wait > 0) {
            sleeper.accept(TimeUnit.NANOSECONDS.toMillis(wait));
        }
        Delivery delivery = deliver(htmlText);
        for (int attempt = 1; delivery.outcome() == Outcome.RETRY && attempt < MAX_ATTEMPTS; attempt++) {
            long seconds = delivery.retryAfterSeconds() > 0
                    ? Math.min(delivery.retryAfterSeconds(), MAX_RETRY_AFTER_SECONDS)
                    : 1L << attempt; // 2, 4, 8, 16 s
            log.info("Telegram alert {} not sent yet, retrying in {}s", notificationId, seconds);
            sleeper.accept(TimeUnit.SECONDS.toMillis(seconds));
            if (Thread.currentThread().isInterrupted()) {
                break; // shutting down
            }
            delivery = deliver(htmlText);
        }
        if (delivery.outcome() != Outcome.SENT) {
            log.error("Telegram alert for notification {} was not delivered", notificationId);
        }
        lastQueuedSendNanos = System.nanoTime();
    }

    private enum Outcome { SENT, RETRY, REJECTED }

    /** {@code retryAfterSeconds} is 0 unless Telegram asked for a specific wait. */
    private record Delivery(Outcome outcome, long retryAfterSeconds) {
        static final Delivery SENT = new Delivery(Outcome.SENT, 0);
        static final Delivery RETRY = new Delivery(Outcome.RETRY, 0);
        static final Delivery REJECTED = new Delivery(Outcome.REJECTED, 0);
    }

    private Delivery deliver(String htmlText) {
        if (!isConfigured() || htmlText == null || htmlText.isBlank()) {
            return Delivery.REJECTED;
        }
        Map<String, Object> body = Map.of(
                "chat_id", chatId,
                "text", htmlText,
                "parse_mode", "HTML",
                "link_preview_options", Map.of("is_disabled", true));
        try {
            restClient.post()
                    .uri("/bot{token}/sendMessage", botToken)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(body)
                    .retrieve()
                    .toBodilessEntity();
            return Delivery.SENT;
        } catch (RestClientResponseException ex) {
            // Telegram's error body never contains the token; the URI does, so it is never logged.
            String response = ex.getResponseBodyAsString();
            if (ex.getStatusCode().value() == 429) {
                return new Delivery(Outcome.RETRY, retryAfterSeconds(response));
            }
            Matcher description = DESCRIPTION.matcher(response);
            log.warn("Telegram rejected the message: HTTP {} {}", ex.getStatusCode().value(),
                    description.find() ? description.group(1) : "");
            return ex.getStatusCode().is5xxServerError() ? Delivery.RETRY : Delivery.REJECTED;
        } catch (Exception ex) {
            log.warn("Telegram delivery attempt failed: {}", ex.getClass().getSimpleName());
            return Delivery.RETRY;
        }
    }

    static long retryAfterSeconds(String telegramErrorBody) {
        Matcher retry = RETRY_AFTER.matcher(telegramErrorBody == null ? "" : telegramErrorBody);
        return retry.find() ? Math.max(1, Long.parseLong(retry.group(1))) : 1;
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
        }
    }

    /**
     * Layout:
     * <pre>
     * 📌 <b>Task assigned to you</b>
     * You were assigned to "Fix login"
     *
     * #assigned · Task · <i>21 Dec 2026, 14:05 UTC</i>
     * </pre>
     */
    static String formatNotification(NotificationResponse n) {
        Category category = Category.of(n.type());
        StringBuilder text = new StringBuilder()
                .append(category.icon).append(" <b>").append(escapeHtml(clean(n.title()))).append("</b>");
        String message = clean(n.message());
        if (!message.isEmpty()) {
            text.append('\n').append(escapeHtml(message));
        }
        text.append("\n\n").append(category.hashtag).append(" · ").append(category.group);
        Instant createdAt = n.createdAt() != null ? n.createdAt() : Instant.now();
        text.append(" · <i>").append(TIME_FORMAT.format(createdAt)).append("</i>");
        return text.toString();
    }

    /** Collapses runs of whitespace so stray newlines in titles don't break the layout. */
    private static String clean(String value) {
        return value == null ? "" : value.trim().replaceAll("\\s+", " ");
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
