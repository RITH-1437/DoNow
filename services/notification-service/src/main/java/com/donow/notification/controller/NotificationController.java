package com.donow.notification.controller;

import com.donow.notification.dto.NotificationResponse;
import com.donow.notification.dto.PageResponse;
import com.donow.notification.dto.ReadAllResponse;
import com.donow.notification.dto.UnreadCountResponse;
import com.donow.notification.entity.NotificationType;
import com.donow.notification.security.RequestAccessFilter;
import com.donow.notification.service.NotificationService;
import com.donow.notification.service.NotificationStreamService;
import com.donow.notification.service.TelegramNotifier;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import java.util.Map;
import java.util.UUID;

@RestController
@RequestMapping("/api/notifications")
public class NotificationController {

    private final NotificationService service;
    private final NotificationStreamService streamService;
    private final TelegramNotifier telegramNotifier;

    public NotificationController(NotificationService service,
                                  NotificationStreamService streamService,
                                  TelegramNotifier telegramNotifier) {
        this.service = service;
        this.streamService = streamService;
        this.telegramNotifier = telegramNotifier;
    }

    @GetMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter stream(
            @RequestAttribute(RequestAccessFilter.USER_ID_ATTRIBUTE) UUID userId,
            HttpServletResponse response) {
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-cache");
        response.setHeader("Connection", "keep-alive");
        response.setHeader("X-Accel-Buffering", "no");
        long unread = service.unreadCount(userId).unreadCount();
        return streamService.subscribe(userId, unread);
    }

    @GetMapping
    public PageResponse<NotificationResponse> list(
            @RequestAttribute(RequestAccessFilter.USER_ID_ATTRIBUTE) UUID userId,
            @RequestParam(defaultValue = "false") boolean unreadOnly,
            @RequestParam(required = false) NotificationType type,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size) {
        return service.list(userId, unreadOnly, type, page, size);
    }

    @GetMapping("/unread-count")
    public UnreadCountResponse unreadCount(
            @RequestAttribute(RequestAccessFilter.USER_ID_ATTRIBUTE) UUID userId) {
        return service.unreadCount(userId);
    }

    @PatchMapping("/{notificationId}/read")
    public NotificationResponse markRead(
            @RequestAttribute(RequestAccessFilter.USER_ID_ATTRIBUTE) UUID userId,
            @PathVariable UUID notificationId) {
        return service.markRead(userId, notificationId);
    }

    @PatchMapping("/read-all")
    public ReadAllResponse markAllRead(
            @RequestAttribute(RequestAccessFilter.USER_ID_ATTRIBUTE) UUID userId) {
        return service.markAllRead(userId);
    }

    @DeleteMapping("/{notificationId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(
            @RequestAttribute(RequestAccessFilter.USER_ID_ATTRIBUTE) UUID userId,
            @PathVariable UUID notificationId) {
        service.delete(userId, notificationId);
    }

    @PostMapping("/telegram/test")
    public ResponseEntity<Map<String, Object>> testTelegram(
            @RequestAttribute(RequestAccessFilter.USER_ID_ATTRIBUTE) UUID userId) {
        if (!telegramNotifier.isConfigured()) {
            return ResponseEntity.status(HttpStatus.SERVICE_UNAVAILABLE)
                    .body(Map.of("sent", false, "message", "Telegram bot is not configured on the server"));
        }
        boolean sent = telegramNotifier.sendTestMessage();
        HttpStatus status = sent ? HttpStatus.OK : HttpStatus.BAD_GATEWAY;
        return ResponseEntity.status(status)
                .body(Map.of("sent", sent, "message",
                        sent ? "Test message sent to Telegram" : "Failed to deliver message to Telegram"));
    }
}
