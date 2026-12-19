package com.donow.project.service;

import com.donow.project.dto.CreateProjectRequest;
import com.donow.project.dto.ProjectView;
import com.donow.project.dto.UpdateProjectRequest;
import com.donow.project.entity.Project;
import com.donow.project.exception.BadRequestException;
import com.donow.project.exception.ResourceNotFoundException;
import com.donow.project.repository.ProjectRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.UUID;

@Service
public class ProjectService {

    private final ProjectRepository repository;

    public ProjectService(ProjectRepository repository) {
        this.repository = repository;
    }

    @Transactional(readOnly = true)
    public List<ProjectView> listForUser(UUID userId) {
        return repository.findByOwnerIdOrderByUpdatedAtDesc(userId).stream()
                .map(ProjectView::from)
                .toList();
    }

    @Transactional(readOnly = true)
    public ProjectView getForUser(UUID userId, UUID projectId) {
        Project project = repository.findByIdAndOwnerId(projectId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        return ProjectView.from(project);
    }

    @Transactional
    public ProjectView create(UUID userId, CreateProjectRequest request) {
        String name = request.name().trim();
        if (name.isEmpty()) {
            throw new BadRequestException("Project name is required");
        }
        String description = normalizeOptional(request.description());
        String color = request.color() == null || request.color().isBlank() ? "#84CC16" : request.color().trim();
        Project saved = repository.save(new Project(UUID.randomUUID(), userId, name, description, color));
        return ProjectView.from(saved);
    }

    @Transactional
    public ProjectView update(UUID userId, UUID projectId, UpdateProjectRequest request) {
        Project project = repository.findByIdAndOwnerId(projectId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));

        if (request.name() != null) {
            String trimmed = request.name().trim();
            if (trimmed.isEmpty()) {
                throw new BadRequestException("Project name must not be blank");
            }
            project.setName(trimmed);
        }
        if (request.description() != null) {
            project.setDescription(normalizeOptional(request.description()));
        }
        if (request.color() != null && !request.color().isBlank()) {
            project.setColor(request.color().trim());
        }
        return ProjectView.from(repository.save(project));
    }

    @Transactional
    public void delete(UUID userId, UUID projectId) {
        Project project = repository.findByIdAndOwnerId(projectId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Project not found"));
        repository.delete(project);
    }

    private static String normalizeOptional(String value) {
        if (value == null) {
            return null;
        }
        String trimmed = value.trim();
        return trimmed.isEmpty() ? null : trimmed;
    }
}
