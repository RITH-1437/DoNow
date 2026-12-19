package com.donow.user.service;

import com.donow.user.dto.CreateUserProfileRequest;
import com.donow.user.dto.InternalCreateResult;
import com.donow.user.dto.InternalUserView;
import com.donow.user.dto.PageResponse;
import com.donow.user.dto.UpdateProfileRequest;
import com.donow.user.dto.UserProfileView;
import com.donow.user.dto.UserSummaryView;
import com.donow.user.entity.UserProfile;
import com.donow.user.exception.BadRequestException;
import com.donow.user.exception.ConflictException;
import com.donow.user.exception.FieldValidationException;
import com.donow.user.exception.ResourceNotFoundException;
import com.donow.user.repository.UserProfileRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.Arrays;
import java.util.Locale;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
public class UserProfileService {

    private static final int SEARCH_MIN_LENGTH = 2;
    private static final int SEARCH_MAX_LENGTH = 80;
    private static final int MAX_PAGE_SIZE = 100;

    private final UserProfileRepository repository;

    public UserProfileService(UserProfileRepository repository) {
        this.repository = repository;
    }

    /**
     * Returns the authenticated user's profile, lazily creating a default one for accounts that
     * predate the profile sync (e.g. created during Slice 1 testing).
     */
    public UserProfileView getOrCreate(UUID userId, String email, String role) {
        return repository.findById(userId)
                .map(profile -> UserProfileView.from(profile, role))
                .orElseGet(() -> UserProfileView.from(createLazyProfile(userId, email), role));
    }

    @Transactional
    public UserProfileView update(UUID userId, UpdateProfileRequest request, String role) {
        UserProfile profile = repository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User profile not found"));

        if (request.displayName() != null) {
            String displayName = request.displayName().trim();
            if (displayName.isEmpty()) {
                throw new FieldValidationException("displayName", "must not be blank");
            }
            profile.setDisplayName(displayName);
        }
        if (request.avatarUrl() != null) {
            String avatarUrl = request.avatarUrl().trim();
            profile.setAvatarUrl(avatarUrl.isEmpty() ? null : avatarUrl);
        }
        if (request.bio() != null) {
            String bio = request.bio().trim();
            profile.setBio(bio.isEmpty() ? null : bio);
        }
        if (request.timezone() != null) {
            String timezone = request.timezone().trim();
            if (timezone.isEmpty()) {
                throw new FieldValidationException("timezone", "must not be blank");
            }
            try {
                ZoneId.of(timezone);
            } catch (DateTimeException ex) {
                throw new FieldValidationException("timezone", "must be a valid IANA timezone");
            }
            profile.setTimezone(timezone);
        }

        return UserProfileView.from(repository.save(profile), role);
    }

    @Transactional(readOnly = true)
    public UserSummaryView getSummary(UUID userId) {
        return repository.findById(userId)
                .map(UserSummaryView::from)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    @Transactional(readOnly = true)
    public PageResponse<UserSummaryView> search(String query, int page, int size) {
        String normalizedQuery = query == null ? "" : query.trim();
        if (normalizedQuery.length() < SEARCH_MIN_LENGTH) {
            throw new BadRequestException("Search query must be at least 2 characters");
        }
        if (normalizedQuery.length() > SEARCH_MAX_LENGTH) {
            throw new BadRequestException("Search query must be at most 80 characters");
        }
        int boundedPage = Math.max(page, 0);
        int boundedSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);

        Page<UserProfile> result = repository.search(normalizedQuery,
                PageRequest.of(boundedPage, boundedSize, Sort.by(Sort.Direction.ASC, "displayName")));
        return PageResponse.from(result, UserSummaryView::from);
    }

    @Transactional
    public InternalCreateResult createInternal(CreateUserProfileRequest request) {
        UserProfile existingById = repository.findById(request.userId()).orElse(null);
        if (existingById != null) {
            return InternalCreateResult.of(existingById, "USER", false);
        }

        String email = normalizeEmail(request.email(), request.userId());
        repository.findByEmail(email).ifPresent(existing -> {
            throw new ConflictException("Email is already associated with another user");
        });

        String displayName = request.displayName() == null || request.displayName().isBlank()
                ? deriveDisplayName(email)
                : request.displayName().trim();
        UserProfile newProfile = new UserProfile(request.userId(), email, displayName);
        if (request.avatarUrl() != null && !request.avatarUrl().isBlank()) {
            newProfile.setAvatarUrl(request.avatarUrl().trim());
        }
        UserProfile profile = repository.save(newProfile);
        return InternalCreateResult.of(profile, "USER", true);
    }

    @Transactional(readOnly = true)
    public InternalUserView getInternal(UUID userId) {
        return repository.findById(userId)
                .map(InternalUserView::from)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));
    }

    private UserProfile createLazyProfile(UUID userId, String email) {
        String normalizedEmail = normalizeEmail(email, userId);
        repository.findByEmail(normalizedEmail).ifPresent(existing -> {
            if (!existing.getId().equals(userId)) {
                throw new ConflictException("Email is already associated with another user");
            }
        });

        UserProfile profile = new UserProfile(userId, normalizedEmail, deriveDisplayName(normalizedEmail));
        try {
            return repository.save(profile);
        } catch (DataIntegrityViolationException ex) {
            return repository.findById(userId)
                    .orElseThrow(() -> new ConflictException("User profile could not be created"));
        }
    }

    private String normalizeEmail(String email, UUID userId) {
        if (email == null || email.isBlank()) {
            return userId + "@donow.local";
        }
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private String deriveDisplayName(String email) {
        int at = email.indexOf('@');
        String localPart = at > 0 ? email.substring(0, at) : email;
        String cleaned = localPart.replaceAll("[._-]+", " ").trim();
        if (cleaned.isEmpty()) {
            return "DoNow User";
        }
        String displayName = Arrays.stream(cleaned.split("\\s+"))
                .map(word -> word.substring(0, 1).toUpperCase(Locale.ROOT) + word.substring(1))
                .collect(Collectors.joining(" "));
        return displayName.length() > 80 ? displayName.substring(0, 80) : displayName;
    }
}
