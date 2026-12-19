package com.donow.user.controller;

import com.donow.user.dto.CreateUserProfileRequest;
import com.donow.user.dto.InternalCreateResult;
import com.donow.user.dto.InternalUserView;
import com.donow.user.dto.UserProfileView;
import com.donow.user.service.UserProfileService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.UUID;

@RestController
@RequestMapping("/internal/users")
public class InternalUserController {

    private final UserProfileService service;

    public InternalUserController(UserProfileService service) {
        this.service = service;
    }

    @PostMapping
    public ResponseEntity<UserProfileView> create(@Valid @RequestBody CreateUserProfileRequest request) {
        InternalCreateResult result = service.createInternal(request);
        HttpStatus status = result.created() ? HttpStatus.CREATED : HttpStatus.OK;
        return ResponseEntity.status(status).body(result.profile());
    }

    @GetMapping("/{userId}")
    public InternalUserView get(@PathVariable UUID userId) {
        return service.getInternal(userId);
    }
}
