package com.donow.project.controller;

import com.donow.project.dto.AddProjectMemberRequest;
import com.donow.project.dto.CreateProjectRequest;
import com.donow.project.dto.ProjectMemberView;
import com.donow.project.dto.ProjectView;
import com.donow.project.dto.UpdateProjectRequest;
import com.donow.project.security.RequestAccessFilter;
import com.donow.project.service.ProjectService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestAttribute;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/projects")
public class ProjectController {

    private final ProjectService service;

    public ProjectController(ProjectService service) {
        this.service = service;
    }

    @GetMapping
    public List<ProjectView> list(@RequestAttribute(RequestAccessFilter.USER_ID_ATTRIBUTE) UUID userId) {
        return service.listForUser(userId);
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectView create(@RequestAttribute(RequestAccessFilter.USER_ID_ATTRIBUTE) UUID userId,
                              @Valid @RequestBody CreateProjectRequest request) {
        return service.create(userId, request);
    }

    @GetMapping("/{projectId}")
    public ProjectView get(@RequestAttribute(RequestAccessFilter.USER_ID_ATTRIBUTE) UUID userId,
                           @PathVariable UUID projectId) {
        return service.getForUser(userId, projectId);
    }

    @PutMapping("/{projectId}")
    public ProjectView update(@RequestAttribute(RequestAccessFilter.USER_ID_ATTRIBUTE) UUID userId,
                              @PathVariable UUID projectId,
                              @Valid @RequestBody UpdateProjectRequest request) {
        return service.update(userId, projectId, request);
    }

    @DeleteMapping("/{projectId}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void delete(@RequestAttribute(RequestAccessFilter.USER_ID_ATTRIBUTE) UUID userId,
                       @PathVariable UUID projectId) {
        service.delete(userId, projectId);
    }

    @PostMapping("/{projectId}/members")
    @ResponseStatus(HttpStatus.CREATED)
    public ProjectMemberView addMember(@RequestAttribute(RequestAccessFilter.USER_ID_ATTRIBUTE) UUID userId,
                                       @PathVariable UUID projectId,
                                       @Valid @RequestBody AddProjectMemberRequest request) {
        return service.addMember(userId, projectId, request.userId());
    }
}
