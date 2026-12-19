package com.donow.task.service;

import com.donow.task.dto.CreateTaskRequest;
import com.donow.task.dto.TaskView;
import com.donow.task.dto.UpdateTaskRequest;
import com.donow.task.entity.Task;
import com.donow.task.entity.TaskPriority;
import com.donow.task.entity.TaskStatus;
import com.donow.task.exception.BadRequestException;
import com.donow.task.exception.ResourceNotFoundException;
import com.donow.task.repository.TaskRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

import java.util.List;
import java.util.Objects;
import java.util.UUID;

@Service
public class TaskService {

    private static final Logger log = LoggerFactory.getLogger(TaskService.class);

    private final TaskRepository repository;
    private final TaskEventPublisher eventPublisher;

    public TaskService(TaskRepository repository, TaskEventPublisher eventPublisher) {
        this.repository = repository;
        this.eventPublisher = eventPublisher;
    }

    @Transactional(readOnly = true)
    public List<TaskView> listForUser(UUID userId, UUID projectId) {
        List<Task> tasks = projectId != null
                ? repository.findByOwnerIdAndProjectIdOrderByUpdatedAtDesc(userId, projectId)
                : repository.findByOwnerIdOrderByUpdatedAtDesc(userId);
        return tasks.stream().map(TaskView::from).toList();
    }

    @Transactional(readOnly = true)
    public TaskView getForUser(UUID userId, UUID taskId) {
        Task task = repository.findByIdAndOwnerId(taskId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found"));
        return TaskView.from(task);
    }

    @Transactional
    public TaskView create(UUID userId, CreateTaskRequest request) {
        String title = request.title().trim();
        if (title.isEmpty()) {
            throw new BadRequestException("Task title is required");
        }
        Task task = new Task(
                UUID.randomUUID(),
                userId,
                request.projectId(),
                title,
                normalizeOptional(request.description()),
                request.status() == null ? TaskStatus.TODO : request.status(),
                request.priority() == null ? TaskPriority.MEDIUM : request.priority(),
                request.dueDate());
        task.setAssigneeId(request.assigneeId());

        Task saved = repository.save(task);
        if (saved.getAssigneeId() != null && !saved.getAssigneeId().equals(userId)) {
            afterCommit(() -> eventPublisher.publishTaskAssigned(
                    saved.getAssigneeId(), userId, saved.getId(), saved.getProjectId(), saved.getTitle()));
        } else {
            afterCommit(() -> eventPublisher.publishTaskAssigned(
                    userId, null, saved.getId(), saved.getProjectId(), saved.getTitle()));
        }
        return TaskView.from(saved);
    }

    @Transactional
    public TaskView update(UUID userId, UUID taskId, UpdateTaskRequest request) {
        Task task = repository.findByIdAndOwnerId(taskId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found"));

        UUID previousAssignee = task.getAssigneeId();
        boolean detailsChanged = false;

        if (request.title() != null) {
            String trimmed = request.title().trim();
            if (trimmed.isEmpty()) {
                throw new BadRequestException("Task title must not be blank");
            }
            if (!trimmed.equals(task.getTitle())) {
                task.setTitle(trimmed);
                detailsChanged = true;
            }
        }
        if (request.description() != null) {
            String nextDesc = normalizeOptional(request.description());
            if (!Objects.equals(nextDesc, task.getDescription())) {
                task.setDescription(nextDesc);
                detailsChanged = true;
            }
        }
        if (Boolean.TRUE.equals(request.clearProject())) {
            if (task.getProjectId() != null) {
                task.setProjectId(null);
                detailsChanged = true;
            }
        } else if (request.projectId() != null && !request.projectId().equals(task.getProjectId())) {
            task.setProjectId(request.projectId());
            detailsChanged = true;
        }
        if (request.assigneeId() != null) {
            task.setAssigneeId(request.assigneeId());
        }
        if (request.status() != null && request.status() != task.getStatus()) {
            task.setStatus(request.status());
            detailsChanged = true;
        }
        if (request.priority() != null && request.priority() != task.getPriority()) {
            task.setPriority(request.priority());
            detailsChanged = true;
        }
        if (request.dueDate() != null && !request.dueDate().equals(task.getDueDate())) {
            task.setDueDate(request.dueDate());
            detailsChanged = true;
        }

        Task saved = repository.save(task);
        UUID newAssignee = saved.getAssigneeId();
        boolean reassigned = newAssignee != null && !Objects.equals(previousAssignee, newAssignee);

        if (reassigned && !newAssignee.equals(userId)) {
            afterCommit(() -> eventPublisher.publishTaskAssigned(
                    newAssignee, userId, saved.getId(), saved.getProjectId(), saved.getTitle()));
        } else if (detailsChanged) {
            UUID recipient = newAssignee != null ? newAssignee : userId;
            UUID actor = recipient.equals(userId) ? null : userId;
            afterCommit(() -> eventPublisher.publishTaskUpdated(
                    recipient, actor, saved.getId(), saved.getProjectId(), saved.getTitle(), "was updated"));
        }

        return TaskView.from(saved);
    }

    @Transactional
    public TaskView updateStatus(UUID userId, UUID taskId, TaskStatus status) {
        Task task = repository.findByIdAndOwnerId(taskId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found"));
        boolean changed = task.getStatus() != status;
        task.setStatus(status);
        Task saved = repository.save(task);

        if (changed) {
            UUID recipient = saved.getAssigneeId() != null ? saved.getAssigneeId() : userId;
            UUID actor = recipient.equals(userId) ? null : userId;
            afterCommit(() -> eventPublisher.publishTaskUpdated(
                    recipient, actor, saved.getId(), saved.getProjectId(), saved.getTitle(),
                    "moved to " + status.name()));
        }
        return TaskView.from(saved);
    }

    @Transactional
    public void delete(UUID userId, UUID taskId) {
        Task task = repository.findByIdAndOwnerId(taskId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found"));
        repository.delete(task);
    }

    private void afterCommit(Runnable action) {
        Runnable safeAction = () -> {
            try {
                action.run();
            } catch (Exception ex) {
                log.warn("Best-effort task notification callback failed: {}", ex.getMessage());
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

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
