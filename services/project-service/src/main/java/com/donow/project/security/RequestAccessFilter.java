package com.donow.project.security;

import com.donow.project.exception.ApiErrorResponse;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.UUID;

@Component
public class RequestAccessFilter extends OncePerRequestFilter {

    public static final String HEADER_USER_ID = "X-User-Id";
    public static final String HEADER_INTERNAL_SERVICE_KEY = "X-Internal-Service-Key";
    public static final String USER_ID_ATTRIBUTE = "donow.userId";

    private final ObjectMapper objectMapper;
    private final byte[] internalServiceKey;

    public RequestAccessFilter(ObjectMapper objectMapper,
                               @Value("${app.internal.service-key:}") String internalServiceKey) {
        this.objectMapper = objectMapper;
        this.internalServiceKey = internalServiceKey == null
                ? new byte[0]
                : internalServiceKey.getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !(path.startsWith("/api/projects") || path.startsWith("/internal"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                    FilterChain filterChain) throws ServletException, IOException {
        String path = request.getRequestURI();

        if (path.equals("/internal") || path.startsWith("/internal/")) {
            String provided = request.getHeader(HEADER_INTERNAL_SERVICE_KEY);
            byte[] providedBytes = provided == null
                    ? new byte[0]
                    : provided.getBytes(StandardCharsets.UTF_8);
            if (internalServiceKey.length == 0 || !MessageDigest.isEqual(internalServiceKey, providedBytes)) {
                writeError(request, response, HttpStatus.FORBIDDEN,
                        "A valid X-Internal-Service-Key is required");
                return;
            }
            filterChain.doFilter(request, response);
            return;
        }

        if (HttpMethod.OPTIONS.matches(request.getMethod())) {
            filterChain.doFilter(request, response);
            return;
        }

        String rawUserId = request.getHeader(HEADER_USER_ID);
        if (!StringUtils.hasText(rawUserId)) {
            writeError(request, response, HttpStatus.UNAUTHORIZED, "Authentication required");
            return;
        }
        try {
            UUID userId = UUID.fromString(rawUserId.trim());
            request.setAttribute(USER_ID_ATTRIBUTE, userId);
        } catch (IllegalArgumentException ex) {
            writeError(request, response, HttpStatus.UNAUTHORIZED, "Authentication required");
            return;
        }
        filterChain.doFilter(request, response);
    }

    private void writeError(HttpServletRequest request, HttpServletResponse response,
                            HttpStatus status, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        ApiErrorResponse body = ApiErrorResponse.of(status.value(), status.getReasonPhrase(),
                message, request.getRequestURI());
        objectMapper.writeValue(response.getOutputStream(), body);
    }
}
