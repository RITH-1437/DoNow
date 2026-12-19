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
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class TaskService {

    private final TaskRepository repository;

    public TaskService(TaskRepository repository) {
        this.repository = repository;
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
        return TaskView.from(repository.save(task));
    }

    @Transactional
    public TaskView update(UUID userId, UUID taskId, UpdateTaskRequest request) {
        Task task = repository.findByIdAndOwnerId(taskId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found"));

        if (request.title() != null) {
            String trimmed = request.title().trim();
            if (trimmed.isEmpty()) {
                throw new BadRequestException("Task title must not be blank");
            }
            task.setTitle(trimmed);
        }
        if (request.description() != null) {
            task.setDescription(normalizeOptional(request.description()));
        }
        if (Boolean.TRUE.equals(request.clearProject())) {
            task.setProjectId(null);
        } else if (request.projectId() != null) {
            task.setProjectId(request.projectId());
        }
        if (request.status() != null) {
            task.setStatus(request.status());
        }
        if (request.priority() != null) {
            task.setPriority(request.priority());
        }
        if (request.dueDate() != null) {
            task.setDueDate(request.dueDate());
        }
        return TaskView.from(repository.save(task));
    }

    @Transactional
    public TaskView updateStatus(UUID userId, UUID taskId, TaskStatus status) {
        Task task = repository.findByIdAndOwnerId(taskId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found"));
        task.setStatus(status);
        return TaskView.from(repository.save(task));
    }

    @Transactional
    public void delete(UUID userId, UUID taskId) {
        Task task = repository.findByIdAndOwnerId(taskId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Task not found"));
        repository.delete(task);
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
