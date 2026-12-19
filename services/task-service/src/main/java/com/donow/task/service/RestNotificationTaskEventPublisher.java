package com.donow.task.service;

import com.fasterxml.jackson.annotation.JsonInclude;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.UUID;

/**
 * Best-effort HTTP publisher to {@code notification-service}. Never throws back to callers.
 */
@Component
public class RestNotificationTaskEventPublisher implements TaskEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(RestNotificationTaskEventPublisher.class);

    private final RestClient restClient;
    private final String internalServiceKey;

    public RestNotificationTaskEventPublisher(
            RestClient.Builder builder,
            @Value("${notification.service-url:http://localhost:1442}") String baseUrl,
            @Value("${app.internal.service-key:}") String internalServiceKey) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(1_500);
        requestFactory.setReadTimeout(2_000);
        this.restClient = builder.baseUrl(baseUrl).requestFactory(requestFactory).build();
        this.internalServiceKey = internalServiceKey;
    }

    @Override
    public void publishTaskAssigned(UUID recipientId, UUID actorId, UUID taskId, UUID projectId, String taskTitle) {
        boolean isPersonal = actorId == null;
        send(new NotificationPayload(
                recipientId,
                actorId,
                "TASK_ASSIGNED",
                isPersonal ? "New task created" : "Task assigned to you",
                (isPersonal ? "Created \"" : "You were assigned to \"") + truncate(taskTitle, 120) + "\"",
                projectId,
                taskId,
                null));
    }

    @Override
    public void publishTaskUpdated(UUID recipientId, UUID actorId, UUID taskId, UUID projectId,
                                   String taskTitle, String summary) {
        send(new NotificationPayload(
                recipientId,
                actorId,
                "TASK_UPDATED",
                "Task updated",
                "\"" + truncate(taskTitle, 120) + "\" " + summary,
                projectId,
                taskId,
                null));
    }

    @Override
    public void publishTaskDueSoon(UUID recipientId, UUID taskId, UUID projectId, String taskTitle, String dedupeKey) {
        send(new NotificationPayload(
                recipientId,
                null,
                "TASK_DUE_SOON",
                "Task due soon",
                "\"" + truncate(taskTitle, 120) + "\" is due within 24 hours",
                projectId,
                taskId,
                dedupeKey));
    }

    private void send(NotificationPayload payload) {
        try {
            restClient.post()
                    .uri("/internal/notifications")
                    .header("X-Internal-Service-Key", internalServiceKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            log.warn("Best-effort notification delivery failed (type={}, taskId={}): {}",
                    payload.type(), payload.taskId(), ex.getMessage());
        }
    }

    private static String truncate(String value, int max) {
        if (value == null) {
            return "";
        }
        return value.length() <= max ? value : value.substring(0, max - 1) + "…";
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record NotificationPayload(
            UUID recipientId,
            UUID actorId,
            String type,
            String title,
            String message,
            UUID projectId,
            UUID taskId,
            String dedupeKey) {
    }
}
