package com.donow.user;

import com.donow.user.repository.UserProfileRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:donow_users;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.datasource.driver-class-name=org.h2.Driver",
        "spring.datasource.username=sa",
        "spring.datasource.password=",
        "spring.jpa.hibernate.ddl-auto=create-drop",
        "spring.jpa.properties.hibernate.dialect=org.hibernate.dialect.H2Dialect",
        "app.internal.service-key=test-internal-key"
})
@AutoConfigureMockMvc
class UserApiIntegrationTest {

    private static final String USER_ID = "9f1b2c3d-4e5f-4a6b-8c7d-0e1f2a3b4c5d";
    private static final String INTERNAL_KEY = "test-internal-key";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserProfileRepository repository;

    @BeforeEach
    void cleanDatabase() {
        repository.deleteAll();
    }

    @Test
    void getMeLazilyCreatesProfile() throws Exception {
        mockMvc.perform(get("/api/users/me")
                        .header("X-User-Id", USER_ID)
                        .header("X-User-Email", "ada@example.com")
                        .header("X-User-Role", "USER"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(USER_ID))
                .andExpect(jsonPath("$.email").value("ada@example.com"))
                .andExpect(jsonPath("$.displayName").value("Ada"))
                .andExpect(jsonPath("$.timezone").value("UTC"))
                .andExpect(jsonPath("$.role").value("USER"));

        assertThat(repository.findById(UUID.fromString(USER_ID))).isPresent();
    }

    @Test
    void getMeWithoutIdentityReturnsJson401() throws Exception {
        mockMvc.perform(get("/api/users/me"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.status").value(401))
                .andExpect(jsonPath("$.message").value("Authentication required"))
                .andExpect(jsonPath("$.path").value("/api/users/me"));
    }

    @Test
    void updateMeRejectsNonHttpAvatarUrl() throws Exception {
        createProfile(USER_ID, "ada@example.com");

        mockMvc.perform(put("/api/users/me")
                        .header("X-User-Id", USER_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"avatarUrl\":\"ftp://example.com/avatar.png\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("avatarUrl"));
    }

    @Test
    void updateMeRejectsInvalidTimezone() throws Exception {
        createProfile(USER_ID, "ada@example.com");

        mockMvc.perform(put("/api/users/me")
                        .header("X-User-Id", USER_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"timezone\":\"Mars/Olympus\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.fieldErrors[0].field").value("timezone"));
    }

    @Test
    void updateMePersistsValidChangesAndClearsOptionalFields() throws Exception {
        createProfile(USER_ID, "ada@example.com");

        mockMvc.perform(put("/api/users/me")
                        .header("X-User-Id", USER_ID)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "displayName": "Ada L.",
                                  "avatarUrl": "https://cdn.example.com/ada.png",
                                  "bio": "",
                                  "timezone": "Europe/London"
                                }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Ada L."))
                .andExpect(jsonPath("$.avatarUrl").value("https://cdn.example.com/ada.png"))
                .andExpect(jsonPath("$.bio", nullValue()))
                .andExpect(jsonPath("$.timezone").value("Europe/London"));
    }

    @Test
    void publicSummaryNeverExposesEmail() throws Exception {
        createProfile(USER_ID, "ada@example.com");

        mockMvc.perform(get("/api/users/" + USER_ID)
                        .header("X-User-Id", UUID.randomUUID().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.id").value(USER_ID))
                .andExpect(jsonPath("$.displayName").value("Ada"))
                .andExpect(jsonPath("$.email").doesNotExist());
    }

    @Test
    void searchRequiresAtLeastTwoCharacters() throws Exception {
        mockMvc.perform(get("/api/users/search")
                        .param("q", "a")
                        .header("X-User-Id", USER_ID))
                .andExpect(status().isBadRequest());
    }

    @Test
    void searchReturnsPaginatedPublicSummaries() throws Exception {
        createProfile(USER_ID, "ada@example.com");

        mockMvc.perform(get("/api/users/search")
                        .param("q", "ad")
                        .header("X-User-Id", UUID.randomUUID().toString()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.totalElements").value(1))
                .andExpect(jsonPath("$.content[0].displayName").value("Ada"))
                .andExpect(jsonPath("$.content[0].email").doesNotExist());
    }

    @Test
    void internalEndpointRejectsMissingKey() throws Exception {
        mockMvc.perform(post("/internal/users")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(internalPayload(USER_ID, "ada@example.com")))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.status").value(403));
    }

    @Test
    void internalCreateIsIdempotent() throws Exception {
        mockMvc.perform(post("/internal/users")
                        .header("X-Internal-Service-Key", INTERNAL_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(internalPayload(USER_ID, "ada@example.com")))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(USER_ID));

        mockMvc.perform(post("/internal/users")
                        .header("X-Internal-Service-Key", INTERNAL_KEY)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(internalPayload(USER_ID, "ada@example.com")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").value("Ada Lovelace"));

        assertThat(repository.count()).isEqualTo(1);
    }

    @Test
    void internalGetRequiresKeyAndReturnsProfile() throws Exception {
        createProfile(USER_ID, "ada@example.com");

        mockMvc.perform(get("/internal/users/" + USER_ID))
                .andExpect(status().isForbidden());

        mockMvc.perform(get("/internal/users/" + USER_ID)
                        .header("X-Internal-Service-Key", INTERNAL_KEY))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.email").value("ada@example.com"))
                .andExpect(jsonPath("$.role").value("USER"));
    }

    private void createProfile(String userId, String email) throws Exception {
        mockMvc.perform(get("/api/users/me")
                        .header("X-User-Id", userId)
                        .header("X-User-Email", email))
                .andExpect(status().isOk());
    }

    private String internalPayload(String userId, String email) {
        return """
                {
                  "userId": "%s",
                  "email": "%s",
                  "displayName": "Ada Lovelace",
                  "role": "USER"
                }
                """.formatted(userId, email);
    }
}
