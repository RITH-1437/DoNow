package com.donow.auth.service;

import com.donow.auth.dto.CreateUserProfileRequest;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.UUID;

/**
 * Best-effort profile sync to user-service. A failure is logged and never blocks registration.
 */
@Component
public class UserProfileClient {

    private static final Logger log = LoggerFactory.getLogger(UserProfileClient.class);

    private final RestClient restClient;
    private final String internalServiceKey;

    public UserProfileClient(RestClient.Builder builder,
                             @Value("${app.user-service.url:http://localhost:1439}") String baseUrl,
                             @Value("${app.internal.service-key:}") String internalServiceKey) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(1_000);
        requestFactory.setReadTimeout(2_000);
        this.restClient = builder.baseUrl(baseUrl).requestFactory(requestFactory).build();
        this.internalServiceKey = internalServiceKey;
    }

    public void createProfile(UUID userId, String email, String displayName) {
        createProfile(userId, email, displayName, null);
    }

    public void createProfile(UUID userId, String email, String displayName, String avatarUrl) {
        try {
            restClient.post()
                    .uri("/internal/users")
                    .header("X-Internal-Service-Key", internalServiceKey)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(new CreateUserProfileRequest(userId, email, displayName, "USER", avatarUrl))
                    .retrieve()
                    .toBodilessEntity();
        } catch (RestClientException ex) {
            log.warn("User profile sync failed for userId={} ({}); registration continues without profile",
                    userId, ex.getMessage());
        }
    }
}
