package com.donow.user.controller;

import com.donow.user.dto.PageResponse;
import com.donow.user.dto.UpdateProfileRequest;
import com.donow.user.dto.UserProfileView;
import com.donow.user.dto.UserSummaryView;
import com.donow.user.security.RequestAccessFilter;
import com.donow.user.service.UserProfileService;
import jakarta.validation.Valid;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Locale;
import java.util.UUID;

@RestController
@RequestMapping("/api/users")
public class UserController {

    private final UserProfileService service;

    public UserController(UserProfileService service) {
        this.service = service;
    }

    @GetMapping("/me")
    public UserProfileView me(@RequestAttribute(RequestAccessFilter.USER_ID_ATTRIBUTE) UUID userId,
                              @RequestHeader(value = RequestAccessFilter.HEADER_USER_EMAIL, required = false) String email,
                              @RequestHeader(value = RequestAccessFilter.HEADER_USER_ROLE, required = false) String role) {
        return service.getOrCreate(userId, email, normalizeRole(role));
    }

    @PutMapping("/me")
    public UserProfileView updateMe(@RequestAttribute(RequestAccessFilter.USER_ID_ATTRIBUTE) UUID userId,
                                    @RequestHeader(value = RequestAccessFilter.HEADER_USER_ROLE, required = false) String role,
                                    @Valid @RequestBody UpdateProfileRequest request) {
        return service.update(userId, request, normalizeRole(role));
    }

    @GetMapping("/search")
    public PageResponse<UserSummaryView> search(@RequestParam String q,
                                                @RequestParam(defaultValue = "0") int page,
                                                @RequestParam(defaultValue = "20") int size) {
        return service.search(q, page, size);
    }

    @GetMapping("/{userId}")
    public UserSummaryView getById(@PathVariable UUID userId) {
        return service.getSummary(userId);
    }

    private String normalizeRole(String role) {
        return role == null || role.isBlank() ? "USER" : role.trim().toUpperCase(Locale.ROOT);
    }
}
