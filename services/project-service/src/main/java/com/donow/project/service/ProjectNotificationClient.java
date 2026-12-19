package com.donow.project.service;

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
 * Best-effort HTTP client for sending project notifications to {@code notification-service}.
 */
@Component
public class ProjectNotificationClient {

    private static final Logger log = LoggerFactory.getLogger(ProjectNotificationClient.class);

    private final RestClient restClient;
    private final String internalServiceKey;

    public ProjectNotificationClient(
            RestClient.Builder builder,
            @Value("${notification.service-url:http://localhost:1442}") String baseUrl,
            @Value("${app.internal.service-key:}") String internalServiceKey) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(1_500);
        requestFactory.setReadTimeout(2_000);
        this.restClient = builder.baseUrl(baseUrl).requestFactory(requestFactory).build();
        this.internalServiceKey = internalServiceKey;
    }

    public void notifyMemberAdded(UUID recipientId, UUID actorId, UUID projectId, String projectName) {
        if (recipientId == null || recipientId.equals(actorId)) {
            return;
        }
        String safeName = projectName == null ? "a project" : projectName;
        NotificationPayload payload = new NotificationPayload(
                recipientId,
                actorId,
                "PROJECT_MEMBER_ADDED",
                "Added to project",
                "You were added to \"" + safeName + "\"",
                projectId);
        try {
            restClient.post()
                    .uri("/internal/notifications")
                    .header("X-Internal-Service-Key", internalServiceKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(payload)
                    .retrieve()
                    .toBodilessEntity();
        } catch (Exception ex) {
            log.warn("Best-effort project notification failed (projectId={}, recipientId={}): {}",
                    projectId, recipientId, ex.getMessage());
        }
    }

    @JsonInclude(JsonInclude.Include.NON_NULL)
    record NotificationPayload(
            UUID recipientId,
            UUID actorId,
            String type,
            String title,
            String message,
            UUID projectId) {
    }
}
