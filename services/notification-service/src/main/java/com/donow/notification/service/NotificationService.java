package com.donow.notification.service;

import com.donow.notification.dto.CreateNotificationRequest;
import com.donow.notification.dto.NotificationResponse;
import com.donow.notification.dto.PageResponse;
import com.donow.notification.dto.ReadAllResponse;
import com.donow.notification.dto.UnreadCountResponse;
import com.donow.notification.entity.Notification;
import com.donow.notification.entity.NotificationType;
import com.donow.notification.exception.ResourceNotFoundException;
import com.donow.notification.repository.NotificationRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);
    private static final int MAX_PAGE_SIZE = 100;

    private final NotificationRepository repository;
    private final NotificationStreamService streamService;
    private final TelegramNotifier telegramNotifier;

    public NotificationService(NotificationRepository repository,
                               NotificationStreamService streamService,
                               TelegramNotifier telegramNotifier) {
        this.repository = repository;
        this.streamService = streamService;
        this.telegramNotifier = telegramNotifier;
    }

    public record CreateResult(NotificationResponse notification, boolean created, boolean skipped) {
        public static CreateResult skippedSelf() {
            return new CreateResult(null, false, true);
        }
    }

    @Transactional(readOnly = true)
    public PageResponse<NotificationResponse> list(UUID userId,
                                                   boolean unreadOnly,
                                                   NotificationType type,
                                                   int page,
                                                   int size) {
        int safePage = Math.max(page, 0);
        int safeSize = Math.min(Math.max(size, 1), MAX_PAGE_SIZE);
        Pageable pageable = PageRequest.of(safePage, safeSize);

        Page<Notification> result;
        if (unreadOnly && type != null) {
            result = repository.findByRecipientIdAndReadFalseAndTypeOrderByCreatedAtDesc(userId, type, pageable);
        } else if (unreadOnly) {
            result = repository.findByRecipientIdAndReadFalseOrderByCreatedAtDesc(userId, pageable);
        } else if (type != null) {
            result = repository.findByRecipientIdAndTypeOrderByCreatedAtDesc(userId, type, pageable);
        } else {
            result = repository.findByRecipientIdOrderByCreatedAtDesc(userId, pageable);
        }
        return PageResponse.from(result, NotificationResponse::from);
    }

    @Transactional(readOnly = true)
    public UnreadCountResponse unreadCount(UUID userId) {
        return new UnreadCountResponse(repository.countByRecipientIdAndReadFalse(userId));
    }

    @Transactional
    public NotificationResponse markRead(UUID userId, UUID notificationId) {
        Notification notification = repository.findByIdAndRecipientId(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found"));
        boolean changed = !notification.isRead();
        if (changed) {
            notification.markRead(Instant.now());
            notification = repository.save(notification);
            long unread = repository.countByRecipientIdAndReadFalse(userId);
            afterCommit(() -> streamService.pushUnreadCount(userId, unread));
        }
        return NotificationResponse.from(notification);
    }

    @Transactional
    public ReadAllResponse markAllRead(UUID userId) {
        int updated = repository.markAllRead(userId, Instant.now());
        if (updated > 0) {
            afterCommit(() -> streamService.pushUnreadCount(userId, 0L));
        }
        return new ReadAllResponse(updated);
    }

    @Transactional
    public void delete(UUID userId, UUID notificationId) {
        Notification notification = repository.findByIdAndRecipientId(notificationId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Notification not found"));
        boolean wasUnread = !notification.isRead();
        repository.delete(notification);
        if (wasUnread) {
            long unread = repository.countByRecipientIdAndReadFalse(userId);
            afterCommit(() -> streamService.pushUnreadCount(userId, unread));
        }
    }

    @Transactional
    public CreateResult createInternal(CreateNotificationRequest request) {
        if (request.actorId() != null
                && request.actorId().equals(request.recipientId())
                && request.type() != NotificationType.TASK_DUE_SOON) {
            return CreateResult.skippedSelf();
        }

        String dedupeKey = normalizeDedupeKey(request.dedupeKey());
        if (dedupeKey != null) {
            Optional<Notification> existing = repository.findByDedupeKey(dedupeKey);
            if (existing.isPresent()) {
                return new CreateResult(NotificationResponse.from(existing.get()), false, false);
            }
        }

        Notification entity = new Notification(
                UUID.randomUUID(),
                request.recipientId(),
                request.actorId(),
                request.type(),
                request.title().trim(),
                request.message().trim(),
                request.projectId(),
                request.taskId(),
                dedupeKey);
        try {
            Notification saved = repository.save(entity);
            NotificationResponse dto = NotificationResponse.from(saved);
            long unread = repository.countByRecipientIdAndReadFalse(saved.getRecipientId());
            // Separate callbacks: a failed browser push must not cost the group its alert.
            afterCommit(() -> telegramNotifier.sendNotification(dto));
            afterCommit(() -> streamService.pushNotification(saved.getRecipientId(), dto, unread));
            return new CreateResult(dto, true, false);
        } catch (DataIntegrityViolationException ex) {
            if (dedupeKey != null) {
                Optional<Notification> existing = repository.findByDedupeKey(dedupeKey);
                if (existing.isPresent()) {
                    return new CreateResult(NotificationResponse.from(existing.get()), false, false);
                }
            }
            throw ex;
        }
    }

    private void afterCommit(Runnable action) {
        Runnable safeAction = () -> {
            try {
                action.run();
            } catch (Exception ex) {
                log.warn("Best-effort notification push failed: {}", ex.getMessage());
            }
        };
        if (TransactionSynchronizationManager.isActualTransactionActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    safeAction.run();
                }
            });
        } else {
            safeAction.run();
        }
    }

    private static String normalizeDedupeKey(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
