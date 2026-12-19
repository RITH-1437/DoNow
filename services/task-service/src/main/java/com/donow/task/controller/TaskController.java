package com.donow.task.controller;

import com.donow.task.dto.CreateTaskRequest;
import com.donow.task.dto.TaskView;
import com.donow.task.dto.UpdateTaskRequest;
import com.donow.task.dto.UpdateTaskStatusRequest;
import com.donow.task.security.RequestAccessFilter;
import com.donow.task.service.TaskService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/tasks")
public class TaskController {

    private final TaskService service;

    public TaskController(TaskService service) {
        this.service = service;
    }

    @GetMapping
    public List<TaskView> list(@RequestAttribute(RequestAccessFilter.USER_ID_ATTRIBUTE) UUID userId,
                               @RequestParam(required = false) UUID projectId) {
        return service.listForUser(userId, projectId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public TaskView create(@RequestAttribute(RequestAccessFilter.USER_ID_ATTRIBUTE) UUID userId,
                           @Valid @RequestBody CreateTaskRequest request) {
        return service.create(userId, request);
    }

    @GetMapping("/{taskId}")
    public TaskView get(@RequestAttribute(RequestAccessFilter.USER_ID_ATTRIBUTE) UUID userId,
                        @PathVariable UUID taskId) {
        return service.getForUser(userId, taskId);
    }

    @PutMapping("/{taskId}")
    public TaskView update(@RequestAttribute(RequestAccessFilter.USER_ID_ATTRIBUTE) UUID userId,
                           @PathVariable UUID taskId,
                           @Valid @RequestBody UpdateTaskRequest request) {
        return service.update(userId, taskId, request);
    }

    @PatchMapping("/{taskId}/status")
    public TaskView updateStatus(@RequestAttribute(RequestAccessFilter.USER_ID_ATTRIBUTE) UUID userId,
                                 @PathVariable UUID taskId,
                                 @Valid @RequestBody UpdateTaskStatusRequest request) {
        return service.updateStatus(userId, taskId, request.status());
    }

    @DeleteMapping("/{taskId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@RequestAttribute(RequestAccessFilter.USER_ID_ATTRIBUTE) UUID userId,
                       @PathVariable UUID taskId) {
        service.delete(userId, taskId);
    }
}
