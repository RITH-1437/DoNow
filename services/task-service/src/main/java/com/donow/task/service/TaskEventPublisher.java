package com.donow.task.service;

import java.util.UUID;

public interface TaskEventPublisher {

    void publishTaskAssigned(UUID recipientId, UUID actorId, UUID taskId, UUID projectId, String taskTitle);

    void publishTaskUpdated(UUID recipientId, UUID actorId, UUID taskId, UUID projectId, String taskTitle, String summary);

    void publishTaskDueSoon(UUID recipientId, UUID taskId, UUID projectId, String taskTitle, String dedupeKey);
}
