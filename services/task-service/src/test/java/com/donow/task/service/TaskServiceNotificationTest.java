package com.donow.task.service;

import com.donow.task.dto.CreateTaskRequest;
import com.donow.task.dto.TaskView;
import com.donow.task.dto.UpdateTaskRequest;
import com.donow.task.entity.Task;
import com.donow.task.entity.TaskPriority;
import com.donow.task.entity.TaskStatus;
import com.donow.task.repository.TaskRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class TaskServiceNotificationTest {

    private final TaskRepository repository = mock(TaskRepository.class);
    private final TaskEventPublisher publisher = mock(TaskEventPublisher.class);
    private TaskService service;

    @BeforeEach
    void setUp() {
        service = new TaskService(repository, publisher);
        when(repository.save(any(Task.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void reassignmentEmitsTaskAssignedOnlyNotTaskUpdated() {
        UUID actor = UUID.randomUUID();
        UUID newAssignee = UUID.randomUUID();
        Task existing = new Task(UUID.randomUUID(), actor, null, "Old title", null,
                TaskStatus.TODO, TaskPriority.MEDIUM, null);
        when(repository.findByIdAndOwnerId(existing.getId(), actor)).thenReturn(Optional.of(existing));

        UpdateTaskRequest req = new UpdateTaskRequest("New title", null, null, null,
                newAssignee, TaskStatus.IN_PROGRESS, null, null);
        TaskView updated = service.update(actor, existing.getId(), req);

        assertThat(updated.assigneeId()).isEqualTo(newAssignee);
        verify(publisher).publishTaskAssigned(eq(newAssignee), eq(actor), eq(existing.getId()), eq(null), eq("New title"));
        verify(publisher, never()).publishTaskUpdated(any(), any(), any(), any(), anyString(), anyString());
    }

    @Test
    void statusChangeEmitsTaskUpdatedForOtherAssignee() {
        UUID actor = UUID.randomUUID();
        UUID assignee = UUID.randomUUID();
        Task existing = new Task(UUID.randomUUID(), actor, null, "Ship release", null,
                TaskStatus.TODO, TaskPriority.HIGH, null);
        existing.setAssigneeId(assignee);
        when(repository.findByIdAndOwnerId(existing.getId(), actor)).thenReturn(Optional.of(existing));

        TaskView updated = service.updateStatus(actor, existing.getId(), TaskStatus.DONE);

        assertThat(updated.status()).isEqualTo(TaskStatus.DONE);
        verify(publisher).publishTaskUpdated(eq(assignee), eq(actor), eq(existing.getId()),
                eq(null), eq("Ship release"), eq("moved to DONE"));
    }

    @Test
    void notificationFailureDoesNotFailTaskCreation() {
        UUID actor = UUID.randomUUID();
        UUID assignee = UUID.randomUUID();
        doThrow(new RuntimeException("notification-service down"))
                .when(publisher).publishTaskAssigned(any(), any(), any(), any(), anyString());

        CreateTaskRequest req = new CreateTaskRequest("Write docs", null, null, assignee,
                TaskStatus.TODO, TaskPriority.LOW, null);
        TaskView created = service.create(actor, req);

        assertThat(created.title()).isEqualTo("Write docs");
        verify(repository).save(any(Task.class));
    }

    @Test
    void personalTaskCreateAndStatusMoveEmitNotificationsToOwner() {
        UUID owner = UUID.randomUUID();
        CreateTaskRequest req = new CreateTaskRequest("Buy groceries", null, null, null,
                TaskStatus.TODO, TaskPriority.MEDIUM, null);

        TaskView created = service.create(owner, req);
        verify(publisher).publishTaskAssigned(eq(owner), eq(null), eq(created.id()), eq(null), eq("Buy groceries"));

        Task stored = new Task(created.id(), owner, null, "Buy groceries", null,
                TaskStatus.TODO, TaskPriority.MEDIUM, null);
        when(repository.findByIdAndOwnerId(created.id(), owner)).thenReturn(Optional.of(stored));

        service.updateStatus(owner, created.id(), TaskStatus.DONE);
        verify(publisher).publishTaskUpdated(eq(owner), eq(null), eq(created.id()), eq(null),
                eq("Buy groceries"), eq("moved to DONE"));
    }
}
