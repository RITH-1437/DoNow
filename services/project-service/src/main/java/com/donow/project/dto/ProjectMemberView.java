package com.donow.project.dto;

import com.donow.project.entity.ProjectMember;

import java.time.Instant;
import java.util.UUID;

public record ProjectMemberView(
        UUID id,
        UUID projectId,
        UUID userId,
        Instant addedAt) {

    public static ProjectMemberView from(ProjectMember member) {
        return new ProjectMemberView(member.getId(), member.getProjectId(), member.getUserId(), member.getAddedAt());
    }
}
