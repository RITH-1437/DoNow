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
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class NotificationServiceTest {

    private final NotificationRepository repository = mock(NotificationRepository.class);
    private final NotificationStreamService streamService = mock(NotificationStreamService.class);
    private final TelegramNotifier telegramNotifier = mock(TelegramNotifier.class);
    private NotificationService service;

    @BeforeEach
    void setUp() {
        service = new NotificationService(repository, streamService, telegramNotifier);
        when(repository.save(any(Notification.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void skipsSelfNotificationExceptTaskDueSoon() {
        UUID userId = UUID.randomUUID();
        CreateNotificationRequest selfAssigned = new CreateNotificationRequest(
                userId, userId, NotificationType.TASK_ASSIGNED, "Assigned", "You assigned yourself",
                null, UUID.randomUUID(), null);

        NotificationService.CreateResult skipped = service.createInternal(selfAssigned);

        assertThat(skipped.skipped()).isTrue();
        assertThat(skipped.created()).isFalse();
        verify(repository, never()).save(any());

        CreateNotificationRequest selfDueSoon = new CreateNotificationRequest(
                userId, userId, NotificationType.TASK_DUE_SOON, "Due soon", "Task is due soon",
                null, UUID.randomUUID(), "due-soon:1:2026-12-20");

        when(repository.findByDedupeKey("due-soon:1:2026-12-20")).thenReturn(Optional.empty());
        NotificationService.CreateResult created = service.createInternal(selfDueSoon);

        assertThat(created.skipped()).isFalse();
        assertThat(created.created()).isTrue();
        assertThat(created.notification().type()).isEqualTo(NotificationType.TASK_DUE_SOON);
    }

    @Test
    void everyNotificationTypeAlertsTheGroupEvenWhenBrowserPushFails() {
        doThrow(new IllegalStateException("stream closed"))
                .when(streamService).pushNotification(any(), any(), anyLong());

        for (NotificationType type : NotificationType.values()) {
            NotificationResponse created = service.createInternal(new CreateNotificationRequest(
                    UUID.randomUUID(), UUID.randomUUID(), type, "Title", "Message",
                    null, null, null)).notification();

            verify(telegramNotifier).sendNotification(created);
        }
    }

    @Test
    void duplicateDedupeKeyReturnsExistingIdempotently() {
        UUID recipient = UUID.randomUUID();
        Notification existing = new Notification(
                UUID.randomUUID(), recipient, null, NotificationType.TASK_DUE_SOON,
                "Due soon", "Task is due", null, UUID.randomUUID(), "due-soon:abc:2026-12-20");
        when(repository.findByDedupeKey("due-soon:abc:2026-12-20")).thenReturn(Optional.of(existing));

        CreateNotificationRequest request = new CreateNotificationRequest(
                recipient, null, NotificationType.TASK_DUE_SOON, "Due soon", "Task is due",
                null, existing.getTaskId(), "due-soon:abc:2026-12-20");

        NotificationService.CreateResult result = service.createInternal(request);

        assertThat(result.created()).isFalse();
        assertThat(result.skipped()).isFalse();
        assertThat(result.notification().id()).isEqualTo(existing.getId());
        verify(repository, never()).save(any());
    }

    @Test
    void scopesListUnreadOnlyAndUnreadCountToRecipient() {
        UUID userId = UUID.randomUUID();
        Notification n = new Notification(
                UUID.randomUUID(), userId, UUID.randomUUID(), NotificationType.TASK_UPDATED,
                "Updated", "Status changed", null, UUID.randomUUID(), null);
        when(repository.findByRecipientIdAndReadFalseOrderByCreatedAtDesc(eq(userId), any(Pageable.class)))
                .thenReturn(new PageImpl<>(List.of(n)));
        when(repository.countByRecipientIdAndReadFalse(userId)).thenReturn(3L);

        PageResponse<NotificationResponse> page = service.list(userId, true, null, 0, 20);
        UnreadCountResponse count = service.unreadCount(userId);

        assertThat(page.content()).hasSize(1);
        assertThat(page.content().get(0).recipientId()).isEqualTo(userId);
        assertThat(count.unreadCount()).isEqualTo(3L);
    }

    @Test
    void markReadIsIdempotentAndEnforcesOwnership() {
        UUID owner = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        Notification n = new Notification(
                UUID.randomUUID(), owner, null, NotificationType.TASK_ASSIGNED,
                "Assigned", "Msg", null, null, null);
        when(repository.findByIdAndRecipientId(n.getId(), owner)).thenReturn(Optional.of(n));
        when(repository.findByIdAndRecipientId(n.getId(), other)).thenReturn(Optional.empty());

        NotificationResponse first = service.markRead(owner, n.getId());
        Instant firstReadAt = first.readAt();
        NotificationResponse second = service.markRead(owner, n.getId());

        assertThat(first.read()).isTrue();
        assertThat(firstReadAt).isNotNull();
        assertThat(second.readAt()).isEqualTo(firstReadAt);

        assertThatThrownBy(() -> service.markRead(other, n.getId()))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void markAllReadAndDeleteEnforceOwnership() {
        UUID owner = UUID.randomUUID();
        UUID other = UUID.randomUUID();
        UUID id = UUID.randomUUID();
        Notification n = new Notification(id, owner, null, NotificationType.TASK_UPDATED,
                "T", "M", null, null, null);

        when(repository.markAllRead(eq(owner), any(Instant.class))).thenReturn(4);
        when(repository.findByIdAndRecipientId(id, owner)).thenReturn(Optional.of(n));
        when(repository.findByIdAndRecipientId(id, other)).thenReturn(Optional.empty());

        ReadAllResponse res = service.markAllRead(owner);
        assertThat(res.updatedCount()).isEqualTo(4);

        service.delete(owner, id);
        verify(repository).delete(n);

        assertThatThrownBy(() -> service.delete(other, id))
                .isInstanceOf(ResourceNotFoundException.class);
    }
}
