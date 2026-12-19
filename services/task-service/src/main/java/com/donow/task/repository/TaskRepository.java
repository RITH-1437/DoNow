package com.donow.task.repository;

import com.donow.task.entity.Task;
import com.donow.task.entity.TaskStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface TaskRepository extends JpaRepository<Task, UUID> {

    List<Task> findByOwnerIdOrderByUpdatedAtDesc(UUID ownerId);

    List<Task> findByOwnerIdAndProjectIdOrderByUpdatedAtDesc(UUID ownerId, UUID projectId);

    Optional<Task> findByIdAndOwnerId(UUID id, UUID ownerId);

    List<Task> findByStatusNotAndDueDateBetween(TaskStatus status, Instant start, Instant end);
}
