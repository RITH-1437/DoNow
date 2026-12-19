package com.donow.task.service;

import com.donow.task.entity.Task;
import com.donow.task.entity.TaskStatus;
import com.donow.task.repository.TaskRepository;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

@Configuration
@EnableScheduling
@ConditionalOnProperty(name = "notifications.due-soon.enabled", havingValue = "true")
public class TaskDueSoonScheduler {

    private final TaskRepository repository;
    private final TaskEventPublisher publisher;

    public TaskDueSoonScheduler(TaskRepository repository, TaskEventPublisher publisher) {
        this.repository = repository;
        this.publisher = publisher;
    }

    @Scheduled(fixedDelayString = "${notifications.due-soon.interval-ms:900000}")
    public void notifyDueSoonTasks() {
        Instant now = Instant.now();
        Instant cutoff = now.plus(24, ChronoUnit.HOURS);
        String today = LocalDate.now(ZoneOffset.UTC).toString();

        List<Task> dueSoon = repository.findByStatusNotAndDueDateBetween(TaskStatus.DONE, now, cutoff);
        for (Task task : dueSoon) {
            UUID recipientId = task.getAssigneeId() != null ? task.getAssigneeId() : task.getOwnerId();
            String dedupeKey = "due-soon:" + task.getId() + ":" + today;
            publisher.publishTaskDueSoon(recipientId, task.getId(), task.getProjectId(), task.getTitle(), dedupeKey);
        }
    }
}
