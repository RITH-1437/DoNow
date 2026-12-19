package com.donow.notification.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.datatype.jsr310.JavaTimeModule;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class RequestAccessFilterTest {

    private static final String KEY = "test-internal-service-key-32-chars-minimum";

    private final ObjectMapper mapper = new ObjectMapper().registerModule(new JavaTimeModule());
    private final RequestAccessFilter filter = new RequestAccessFilter(mapper, KEY);

    @Test
    void rejectsInternalRequestWithoutValidKeyWith403() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/internal/notifications");
        req.addHeader(RequestAccessFilter.HEADER_INTERNAL_SERVICE_KEY, "wrong-key");
        MockHttpServletResponse res = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(req, res, chain);

        assertThat(res.getStatus()).isEqualTo(403);
        verify(chain, never()).doFilter(req, res);
    }

    @Test
    void allowsInternalRequestWithValidKey() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("POST", "/internal/notifications");
        req.addHeader(RequestAccessFilter.HEADER_INTERNAL_SERVICE_KEY, KEY);
        MockHttpServletResponse res = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(req, res, chain);

        assertThat(res.getStatus()).isEqualTo(200);
        verify(chain).doFilter(req, res);
    }

    @Test
    void rejectsPublicNotificationRequestWithoutUserIdWith401() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/notifications");
        MockHttpServletResponse res = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(req, res, chain);

        assertThat(res.getStatus()).isEqualTo(401);
        verify(chain, never()).doFilter(req, res);
    }

    @Test
    void attachesUserIdAttributeWhenPresent() throws Exception {
        UUID userId = UUID.randomUUID();
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/notifications");
        req.addHeader(RequestAccessFilter.HEADER_USER_ID, userId.toString());
        MockHttpServletResponse res = new MockHttpServletResponse();
        FilterChain chain = mock(FilterChain.class);

        filter.doFilter(req, res, chain);

        assertThat(req.getAttribute(RequestAccessFilter.USER_ID_ATTRIBUTE)).isEqualTo(userId);
        verify(chain).doFilter(req, res);
    }
}
